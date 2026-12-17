/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.mdmesh.digipartsrustdesk;

import com.hmdm.persistence.AgentCommandDAO;
import com.hmdm.persistence.DeviceDAO;
import com.hmdm.persistence.UnsecureDAO;
import com.hmdm.persistence.domain.Device;
import com.hmdm.plugin.service.PluginStatusCache;
import com.hmdm.rest.json.Response;
import com.hmdm.security.SecurityContext;
import com.hmdm.util.CryptoUtil;
import com.mdmesh.digipartsrustdesk.domain.Operation;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.ws.rs.*;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.MediaType;
import javax.servlet.http.HttpServletResponse;
import java.util.*;

@Singleton
@Path("/plugins/digiparts-rustdesk")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class RemoteSupportResource {
    static final String PERMISSION = "plugin_digiparts_rustdesk_manage";
    private final DeviceDAO devices;
    private final UnsecureDAO unsecure;
    private final AgentCommandDAO commands;
    private final PluginStatusCache plugins;
    private final RemoteSupportService service;
    private final com.hmdm.notification.AgentCheckInWake wake;
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();
    @Inject public RemoteSupportResource(DeviceDAO devices, UnsecureDAO unsecure, AgentCommandDAO commands,
                                         PluginStatusCache plugins, RemoteSupportService service,
                                         com.hmdm.notification.AgentCheckInWake wake) {
        this.devices = devices; this.unsecure = unsecure; this.commands = commands; this.plugins = plugins; this.service = service;
        this.wake = wake;
    }
    public static class PasswordRequest {
        public List<Integer> deviceIds;
        public String password;
        public boolean clear;
    }
    private Device accessible(int id) {
        if (!SecurityContext.get().hasPermission(PERMISSION)) throw new ForbiddenException();
        Device device = devices.getDeviceById(id);
        if (!devices.isAccessibleToUser(device) || device.getWipedAt() != null
                || commands.getDeviceSecretHash(device.getNumber()) == null) throw new NotFoundException();
        return device;
    }
    @POST @Path("/private/password")
    public Response password(PasswordRequest request) {
        if (!SecurityContext.get().hasPermission(PERMISSION)) return Response.PERMISSION_DENIED();
        try {
            if (request == null || request.deviceIds == null || request.deviceIds.isEmpty() || request.deviceIds.size() > 500
                    || request.deviceIds.contains(null)
                    || (request.clear && request.password != null)) return Response.ERROR("Invalid password operation");
            List<Device> selected = new ArrayList<>();
            for (Integer id : new TreeSet<>(request.deviceIds)) {
                if (id == null) return Response.ERROR("Invalid device selection");
                selected.add(accessible(id));
            }
            service.password(selected, request.password, request.clear, System.currentTimeMillis());
            for (Device device : selected) wake(device);
            return Response.OK();
        } catch (IllegalArgumentException | IllegalStateException e) {
            // Never include exception text, request body or password in errors or logs.
            return Response.ERROR("Remote support operation unavailable; check selection, password length and key configuration");
        } finally { if (request != null) request.password = null; }
    }
    @POST @Path("/private/device/{id}/support")
    public Response support(@PathParam("id") int id) {
        Device device = accessible(id);
        try { service.support(device, System.currentTimeMillis()); wake(device); return Response.OK(); }
        catch (IllegalArgumentException e) { return Response.ERROR("Support request unavailable or already pending"); }
    }
    private void wake(Device device) {
        try { wake.wake(device.getNumber()); }
        catch (RuntimeException ignored) { /* Desired state is committed; normal check-in is the fallback. */ }
    }
    @GET @Path("/private/device/{id}/status")
    public Response status(@PathParam("id") int id, @Context HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return Response.OK(service.status(accessible(id), System.currentTimeMillis()));
    }

    /** Paginated view of every accessible enrolled device; RustDesk fields are read from stored telemetry. */
    @GET @Path("/private/fleet")
    public Response fleet(@QueryParam("search") String search, @QueryParam("installed") String installed,
                          @QueryParam("passwordState") String passwordState, @QueryParam("online") String online,
                          @QueryParam("commandState") String commandState, @QueryParam("sortBy") String sortBy,
                          @QueryParam("sortDir") String sortDir, @QueryParam("page") Integer page,
                          @QueryParam("pageSize") Integer pageSize, @Context HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        if (!SecurityContext.get().hasPermission(PERMISSION)) return Response.PERMISSION_DENIED();
        try {
            com.hmdm.persistence.domain.DeviceSearchRequest request = new com.hmdm.persistence.domain.DeviceSearchRequest();
            request.setPageSize(200); request.setPageNum(1);
            List<Device> authorized = new ArrayList<>();
            long totalAuthorized;
            do {
                com.hmdm.rest.json.PaginatedData<Device> pageResult = devices.getAllDevices(request);
                List<Device> batch = pageResult.getItems();
                if (batch == null || batch.isEmpty()) break;
                authorized.addAll(batch);
                totalAuthorized = pageResult.getTotalItemsCount();
                request.setPageNum(request.getPageNum() + 1);
            } while (authorized.size() < totalAuthorized);
            Map<Integer, Operation> operations = new HashMap<>();
            for (Operation op : service.passwordStatuses()) operations.put(op.deviceId, op);
            long now = System.currentTimeMillis();
            List<Map<String,Object>> rows = new ArrayList<>();
            for (Device device : authorized) {
                if (device.getWipedAt() != null) continue;
                boolean manageable = commands.getDeviceSecretHash(device.getNumber()) != null;
                com.hmdm.persistence.domain.DeviceState state = commands.getState(device.getNumber());
                Map<String,Object> row = fleetRow(device, state, operations.get(device.getId()), manageable, now);
                rows.add(row);
            }
            Map<String,Long> counts = new LinkedHashMap<>();
            counts.put("total", (long) rows.size());
            counts.put("installed", count(rows, "installed", Boolean.TRUE));
            counts.put("withoutRustDesk", count(rows, "installed", Boolean.FALSE));
            counts.put("passwordSet", count(rows, "permanentPasswordState", "set"));
            counts.put("passwordNotSet", count(rows, "permanentPasswordState", "not_set"));
            counts.put("passwordUnknown", rows.stream().filter(r -> !Boolean.FALSE.equals(r.get("installed"))
                    && "unknown".equals(r.get("permanentPasswordState"))).count());
            counts.put("pendingCommands", rows.stream().filter(r -> Boolean.TRUE.equals(r.get("commandPending"))).count());

            String q = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
            List<Map<String,Object>> filtered = new ArrayList<>();
            for (Map<String,Object> row : rows) {
                if (!q.isEmpty() && !(String.valueOf(row.get("number")).toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(row.get("name")).toLowerCase(Locale.ROOT).contains(q)
                        || String.valueOf(row.get("rustDeskId")).toLowerCase(Locale.ROOT).contains(q))) continue;
                if ("installed".equals(installed) && !Boolean.TRUE.equals(row.get("installed"))) continue;
                if ("missing".equals(installed) && !Boolean.FALSE.equals(row.get("installed"))) continue;
                if (Arrays.asList("set", "not_set", "unknown").contains(passwordState)
                        && !passwordState.equals(row.get("permanentPasswordState"))) continue;
                if ("online".equals(online) && !Boolean.TRUE.equals(row.get("online"))) continue;
                if ("offline".equals(online) && !Boolean.TRUE.equals(row.get("offline"))) continue;
                if ("pending".equals(commandState) && !Boolean.TRUE.equals(row.get("commandPending"))) continue;
                if (commandState != null && !commandState.isEmpty() && !"pending".equals(commandState)
                        && !commandState.equals(row.get("commandState"))) continue;
                filtered.add(row);
            }
            Comparator<Map<String,Object>> comparator = Comparator.comparing(r -> String.valueOf(r.get("number")), String.CASE_INSENSITIVE_ORDER);
            if ("versionName".equals(sortBy)) comparator = Comparator.comparing(r -> String.valueOf(r.get("versionName")), String.CASE_INSENSITIVE_ORDER);
            if ("passwordState".equals(sortBy)) comparator = Comparator.comparing(r -> String.valueOf(r.get("permanentPasswordState")));
            if ("checkedAt".equals(sortBy)) comparator = Comparator.comparingLong(r -> ((Number)r.get("checkedAt")).longValue());
            if ("DESC".equalsIgnoreCase(sortDir)) comparator = comparator.reversed();
            filtered.sort(comparator);
            int safePageSize = Math.max(1, Math.min(pageSize == null ? 50 : pageSize, 200));
            int safePage = Math.max(1, page == null ? 1 : page);
            int from = (int)Math.min(filtered.size(), (safePage - 1L) * safePageSize);
            int to = Math.min(filtered.size(), from + safePageSize);
            Map<String,Object> result = new LinkedHashMap<>();
            result.put("items", filtered.subList(from, to)); result.put("totalItemsCount", filtered.size());
            result.put("page", safePage); result.put("pageSize", safePageSize); result.put("counts", counts);
            return Response.OK(result);
        } catch (RuntimeException e) {
            return Response.ERROR("RustDesk fleet unavailable");
        }
    }

    private static long count(List<Map<String,Object>> rows, String key, Object value) {
        return rows.stream().filter(r -> Objects.equals(r.get(key), value)).count();
    }
    private Map<String,Object> fleetRow(Device d, com.hmdm.persistence.domain.DeviceState state, Operation op,
                                         boolean manageable, long now) {
        Map<String,Object> rust = new HashMap<>(); long checkedAt = state == null || state.getTelemetryAt() == null ? 0 : state.getTelemetryAt();
        try {
            com.fasterxml.jackson.databind.JsonNode n = state == null || state.getTelemetry() == null ? null : JSON.readTree(state.getTelemetry()).path("rustDesk");
            if (n != null && !n.isMissingNode()) {
                rust.put("installed", n.has("installed") && !n.get("installed").isNull() ? n.get("installed").asBoolean() : null);
                rust.put("rustDeskId", safeText(n, "id")); rust.put("versionName", safeText(n, "versionName"));
                rust.put("versionCode", n.path("versionCode").isNumber() ? n.path("versionCode").asLong() : null);
                String p = safeText(n, "permanentPasswordState");
                rust.put("permanentPasswordState", Arrays.asList("set", "not_set").contains(p) ? p : "unknown");
                if (n.path("capturedAt").isNumber()) checkedAt = n.path("capturedAt").asLong();
            }
        } catch (Exception ignored) { rust.put("permanentPasswordState", "unknown"); }
        if (!rust.containsKey("installed")) rust.put("installed", null);
        if (!rust.containsKey("permanentPasswordState")) rust.put("permanentPasswordState", "unknown");
        Map<String,Object> r = new LinkedHashMap<>();
        r.put("id", d.getId()); r.put("number", d.getNumber()); r.put("name", d.getDescription());
        r.put("online", d.getLastUpdate() != null && now - d.getLastUpdate() < 120_000L);
        r.put("offline", d.getLastUpdate() == null || now - d.getLastUpdate() >= 120_000L);
        r.put("installed", rust.get("installed")); r.put("rustDeskId", rust.get("rustDeskId"));
        r.put("versionName", rust.get("versionName")); r.put("versionCode", rust.get("versionCode"));
        r.put("permanentPasswordState", Boolean.FALSE.equals(rust.get("installed")) ? null : rust.get("permanentPasswordState"));
        r.put("checkedAt", checkedAt); r.put("statusStale", checkedAt == 0 || now - checkedAt >= 120_000L);
        r.put("lastUpdate", d.getLastUpdate());
        boolean pending = op != null && Arrays.asList("pending", "retry", "applying", "waiting_compatible").contains(op.state);
        r.put("commandPending", pending); r.put("commandState", op == null ? "none" : op.state);
        r.put("passwordManageable", manageable);
        r.put("commandAction", op == null ? null : op.action); r.put("commandUpdatedAt", op == null ? null : op.updatedAt);
        return r;
    }
    private static String safeText(com.fasterxml.jackson.databind.JsonNode n, String key) {
        return n.path(key).isTextual() ? n.path(key).asText() : null;
    }
    @POST @Path("/public/sync")
    public Response sync(@HeaderParam("Authorization") String authorization, RemoteSupportService.Sync request,
                         @Context HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Pragma", "no-cache");
        if (request == null || request.deviceNumber == null || authorization == null || !authorization.startsWith("Bearer ")
                || authorization.length() > 1024) return Response.ERROR("Unauthorized");
        String hash = commands.getDeviceSecretHash(request.deviceNumber);
        if (hash == null || !CryptoUtil.constantTimeEquals(hash, CryptoUtil.getSHA256String(authorization.substring(7))))
            return Response.ERROR("Unauthorized");
        Device device = unsecure.getDeviceByNumber(request.deviceNumber);
        if (device == null) return Response.ERROR("Unauthorized");
        if (plugins.isPluginDisabled("digiparts-rustdesk", device.getCustomerId())) return Response.PLUGIN_DISABLED();
        try { return Response.OK(service.sync(device, request, System.currentTimeMillis())); }
        catch (IllegalStateException e) { return Response.ERROR("Remote support key unavailable"); }
    }
}
