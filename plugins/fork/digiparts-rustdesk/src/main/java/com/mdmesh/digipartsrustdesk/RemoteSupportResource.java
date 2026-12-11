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
