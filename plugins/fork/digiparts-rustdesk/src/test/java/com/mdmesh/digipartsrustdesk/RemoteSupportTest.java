/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.mdmesh.digipartsrustdesk;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdm.persistence.domain.Device;
import com.hmdm.persistence.domain.User;
import com.hmdm.security.SecurityContext;
import com.mdmesh.digipartsrustdesk.domain.Operation;
import com.mdmesh.digipartsrustdesk.mapper.OperationMapper;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class RemoteSupportTest {
    private static final String PASSWORD = "test-only-password";
    private static final long NOW = 1000000;
    private final Map<String, Operation> rows = new HashMap<>();
    private final OperationMapper mapper = new OperationMapper() {
        public void save(Operation op) { rows.put(op.deviceId + ":" + op.kind, op); }
        public List<Operation> lock(int id) {
            List<Operation> result = new ArrayList<>();
            for (Operation op : rows.values()) if (op.deviceId == id) result.add(op);
            return result;
        }
        public List<Operation> status(int id) { return lock(id); }
        public List<Operation> allPasswordStatuses() {
            List<Operation> result = new ArrayList<>();
            for (Operation op : rows.values()) if ("password".equals(op.kind)) result.add(op);
            return result;
        }
        public Integer lockDevice(int id) { return id; }
    };
    private final SecretBox box = new SecretBox() {
        private final byte[] key = new byte[32]; // Test key only.
        public String seal(String password, String context) {
            try { return seal(password, context, key); } catch (Exception e) { throw new AssertionError(e); }
        }
        public String open(String encrypted, String context) {
            try { return open(encrypted, context, key); } catch (Exception e) { throw new AssertionError(e); }
        }
    };
    private final RemoteSupportService service = new RemoteSupportService(mapper, box);
    private Device device(int id) {
        Device d = new Device(); d.setId(id); d.setNumber("test-" + id); d.setCustomerId(1); return d;
    }
    private RemoteSupportService.Sync request() {
        RemoteSupportService.Sync r = new RemoteSupportService.Sync(); r.supported = true; return r;
    }
    private RemoteSupportService.Ack ack(RemoteSupportService.Delivery delivery, String state) {
        RemoteSupportService.Ack ack = new RemoteSupportService.Ack();
        ack.revision = delivery.revision; ack.lease = delivery.lease; ack.state = state; return ack;
    }
    @Test public void encryptionIsRandomAndBoundToCustomerDeviceRevision() throws Exception {
        String a = box.seal(PASSWORD, "1:10:revision");
        String b = box.seal(PASSWORD, "1:10:revision");
        assertNotEquals(a, b); assertFalse(a.contains(PASSWORD));
        assertEquals(PASSWORD, box.open(a, "1:10:revision"));
        try { new SecretBox().open(a, "2:10:revision", new byte[32]); fail(); } catch (Exception expected) { /* AAD */ }
        byte[] blob = Base64.getDecoder().decode(a); blob[14] ^= 1;
        try { new SecretBox().open(Base64.getEncoder().encodeToString(blob), "1:10:revision", new byte[32]); fail(); }
        catch (Exception expected) { /* Authentication tag */ }
    }
    @Test public void applyRotateRevokeAndStatusNeverExposeSecret() throws Exception {
        Device d = device(1);
        service.password(new ArrayList<>(Arrays.asList(d)), PASSWORD, false, NOW);
        assertTrue(service.sync(device(2), request(), NOW).isEmpty());
        RemoteSupportService.Delivery first = service.sync(d, request(), NOW).get("password");
        assertEquals("set", first.action); assertEquals(PASSWORD, first.password);
        String status = new ObjectMapper().writeValueAsString(service.status(d, NOW));
        assertFalse(status.contains(PASSWORD)); assertFalse(status.contains("ciphertext")); assertFalse(status.contains("lease"));
        RemoteSupportService.Sync ack = request(); ack.passwordAck = ack(first, "applied");
        assertTrue(service.sync(d, ack, NOW + 1).isEmpty());
        assertEquals("applied", rows.get("1:password").state);
        assertNull(rows.get("1:password").ciphertext);
        service.password(new ArrayList<>(Arrays.asList(d)), "new-test-password", false, NOW + 2);
        RemoteSupportService.Delivery rotated = service.sync(d, ack, NOW + 3).get("password");
        assertEquals("new-test-password", rotated.password); assertNotEquals(first.revision, rotated.revision);
        service.password(new ArrayList<>(Arrays.asList(d)), null, true, NOW + 4);
        RemoteSupportService.Delivery clear = service.sync(d, request(), NOW + 5).get("password");
        assertEquals("clear", clear.action); assertNull(clear.password);
        ack.passwordAck = ack(clear, "applied"); service.sync(d, ack, NOW + 6);
        assertEquals("applied", rows.get("1:password").state);
    }
    @Test public void falseApplicationRetriesWithBackoffAndStopsAtFive() {
        Device d = device(1); service.password(new ArrayList<>(Arrays.asList(d)), PASSWORD, false, NOW);
        long time = NOW;
        RemoteSupportService.Sync r = request();
        for (int i = 1; i <= 5; i++) {
            RemoteSupportService.Delivery delivery = service.sync(d, r, time).get("password");
            assertNotNull(delivery);
            r.passwordAck = ack(delivery, "retry");
            assertTrue(service.sync(d, r, time + 1).isEmpty());
            assertEquals(i, rows.get("1:password").attempts);
            time = rows.get("1:password").nextAt;
        }
        assertEquals("failed", rows.get("1:password").state);
        assertTrue(service.sync(d, r, time + 10000000).isEmpty());
    }
    @Test public void missingAckRedeliversAndStaleLeaseCannotAcknowledge() {
        Device d = device(1); service.password(new ArrayList<>(Arrays.asList(d)), PASSWORD, false, NOW);
        RemoteSupportService.Delivery first = service.sync(d, request(), NOW).get("password");
        RemoteSupportService.Delivery second = service.sync(d, request(), NOW + 60000).get("password");
        assertNotEquals(first.lease, second.lease);
        RemoteSupportService.Sync r = request(); r.passwordAck = ack(first, "applied");
        service.sync(d, r, NOW + 60001); assertEquals("applying", rows.get("1:password").state);
    }
    @Test public void oldRustDeskDoesNotReceiveSecretsOrSpendAttempts() {
        Device d = device(1); service.password(new ArrayList<>(Arrays.asList(d)), PASSWORD, false, NOW);
        RemoteSupportService.Sync r = request(); r.supported = false;
        assertTrue(service.sync(d, r, NOW).isEmpty()); assertEquals(0, rows.get("1:password").attempts);
    }
    @Test public void supportAcceptDeclineAndExpiryAreBoundToRequest() {
        Device d = device(1); service.support(d, NOW);
        RemoteSupportService.Delivery first = service.sync(d, request(), NOW).get("support");
        assertEquals(180000, first.validForMs); assertNull(first.password);
        RemoteSupportService.Sync r = request(); r.supportAck = ack(first, "declined");
        assertTrue(service.sync(d, r, NOW + 1).isEmpty());
        r.supportAck = ack(first, "accepted"); service.sync(d, r, NOW + 2);
        assertEquals("declined", rows.get("1:support").state);
        service.support(d, NOW + 3);
        RemoteSupportService.Delivery second = service.sync(d, r, NOW + 4).get("support");
        assertNotEquals(first.revision, second.revision);
        r.supportAck = ack(second, "accepted"); service.sync(d, r, NOW + 5);
        assertEquals("accepted", rows.get("1:support").state);
        service.sync(d, request(), NOW + 180003);
        assertEquals("expired", rows.get("1:support").state);
        assertTrue(service.sync(d, r, NOW + 180004).isEmpty());
    }
    @Test public void unauthorizedAdminAndDeviceFailBeforeAnyWrite() {
        RemoteSupportResource resource = new RemoteSupportResource(null, null, null, null, service, number -> fail());
        User user = new User(); user.setId(9); user.setCustomerId(1);
        user.setUserRole(new com.hmdm.persistence.domain.UserRole());
        user.getUserRole().setPermissions(Collections.emptyList());
        SecurityContext.init(user);
        try {
            RemoteSupportResource.PasswordRequest r = new RemoteSupportResource.PasswordRequest();
            r.deviceIds = Arrays.asList(1); r.password = PASSWORD;
            assertNotEquals("OK", resource.password(r).getStatus().toString()); assertTrue(rows.isEmpty());
            assertNotEquals("OK", resource.sync(null, request(), response()).getStatus().toString());
        } finally { SecurityContext.release(); }
    }
    private javax.servlet.http.HttpServletResponse response() {
        return (javax.servlet.http.HttpServletResponse) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[]{javax.servlet.http.HttpServletResponse.class}, (p, method, args) -> null);
    }
    @Test public void passwordLengthUsesUtf16Units() {
        RemoteSupportService.validatePassword("😀😀😀😀");
        for (String invalid : Arrays.asList("short", String.join("", Collections.nCopies(257, "x")))) {
            try { RemoteSupportService.validatePassword(invalid); fail(); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void adminScopeIsCheckedForEverySelectedDeviceBeforeAnyWrite() {
        com.hmdm.persistence.DeviceDAO devices = new com.hmdm.persistence.DeviceDAO(
                null, null, com.google.inject.Guice.createInjector(), null, 0) {
            public Device getDeviceById(Integer id) { return device(id); }
            public boolean isAccessibleToUser(Device d) { return d.getId() == 1; }
        };
        com.hmdm.persistence.AgentCommandDAO commands = new com.hmdm.persistence.AgentCommandDAO(null, null, null, null) {
            public String getDeviceSecretHash(String number) { return "hash"; }
        };
        List<String> woken = new ArrayList<>();
        RemoteSupportResource resource = new RemoteSupportResource(devices, null, commands, null, service, woken::add);
        User user = new User(); user.setId(9); user.setCustomerId(1);
        com.hmdm.persistence.domain.UserRole role = new com.hmdm.persistence.domain.UserRole();
        com.hmdm.persistence.domain.UserRolePermission permission = new com.hmdm.persistence.domain.UserRolePermission();
        permission.setName(RemoteSupportResource.PERMISSION); role.setPermissions(Arrays.asList(permission)); user.setUserRole(role);
        SecurityContext.init(user);
        try {
            RemoteSupportResource.PasswordRequest r = new RemoteSupportResource.PasswordRequest();
            r.deviceIds = Arrays.asList(1, 2); r.password = PASSWORD;
            try { resource.password(r); fail(); } catch (javax.ws.rs.NotFoundException expected) { }
            assertTrue(rows.isEmpty()); assertNull(r.password); assertTrue(woken.isEmpty());
            try { resource.support(2); fail(); } catch (javax.ws.rs.NotFoundException expected) { }
            assertTrue(rows.isEmpty());
            r.deviceIds = Arrays.asList(1); r.password = PASSWORD;
            assertEquals("OK", resource.password(r).getStatus().toString());
            assertEquals(Arrays.asList("test-1"), woken);
            woken.clear();
            assertEquals("OK", resource.support(1).getStatus().toString());
            assertEquals(Arrays.asList("test-1"), woken);
        } finally { SecurityContext.release(); }
    }
    @Test public void fleetUsesLastTelemetrySeparatesUnknownAndCountsOutsideThePage() throws Exception {
        Device installed = device(1); installed.setDescription("Desk"); installed.setLastUpdate(NOW);
        Device missing = device(2); missing.setLastUpdate(NOW - 300000);
        com.hmdm.persistence.DeviceDAO devices = new com.hmdm.persistence.DeviceDAO(
                null, null, com.google.inject.Guice.createInjector(), null, 0) {
            public com.hmdm.rest.json.PaginatedData<Device> getAllDevices(com.hmdm.persistence.domain.DeviceSearchRequest r) {
                assertEquals(200, r.getPageSize());
                return new com.hmdm.rest.json.PaginatedData<>(Arrays.asList(installed, missing), 2);
            }
        };
        com.hmdm.persistence.domain.DeviceState state = new com.hmdm.persistence.domain.DeviceState();
        state.setTelemetry("{\"rustDesk\":{\"capturedAt\":999999,\"installed\":true,\"id\":\"rd-1\",\"versionName\":\"1.5.5-digiparts.6\",\"permanentPasswordState\":\"unknown\"}}");
        state.setTelemetryAt(NOW);
        com.hmdm.persistence.domain.DeviceState absent = new com.hmdm.persistence.domain.DeviceState();
        absent.setTelemetry("{\"rustDesk\":{\"capturedAt\":999999,\"installed\":false}}"); absent.setTelemetryAt(NOW);
        com.hmdm.persistence.AgentCommandDAO commands = new com.hmdm.persistence.AgentCommandDAO(null, null, null, null) {
            public String getDeviceSecretHash(String number) { return "hash"; }
            public com.hmdm.persistence.domain.DeviceState getState(String number) { return "test-1".equals(number) ? state : absent; }
        };
        Operation pending = new Operation(); pending.deviceId = 1; pending.kind = "password"; pending.action = "set"; pending.state = "applying"; pending.updatedAt = NOW;
        mapper.save(pending);
        RemoteSupportResource resource = new RemoteSupportResource(devices, null, commands, null, service, number -> {});
        User user = new User(); user.setId(9); user.setCustomerId(1);
        com.hmdm.persistence.domain.UserRole role = new com.hmdm.persistence.domain.UserRole();
        com.hmdm.persistence.domain.UserRolePermission permission = new com.hmdm.persistence.domain.UserRolePermission(); permission.setName(RemoteSupportResource.PERMISSION);
        role.setPermissions(Arrays.asList(permission)); user.setUserRole(role); SecurityContext.init(user);
        try {
            javax.servlet.http.HttpServletResponse response = response();
            com.hmdm.rest.json.Response result = resource.fleet(null, null, null, null, null, null, null, 1, 1, response);
            assertEquals("OK", result.getStatus().toString());
            Map<?,?> payload = (Map<?,?>) result.getData();
            Map<?,?> counts = (Map<?,?>) payload.get("counts");
            assertEquals(2L, counts.get("total")); assertEquals(1L, counts.get("passwordUnknown"));
            assertEquals(1L, counts.get("withoutRustDesk")); assertEquals(1L, counts.get("pendingCommands"));
            List<?> items = (List<?>) payload.get("items"); assertEquals(1, items.size());
            Map<?,?> row = (Map<?,?>) items.get(0);
            assertEquals("unknown", row.get("permanentPasswordState")); assertEquals("applying", row.get("commandState"));
            assertEquals("rd-1", row.get("rustDeskId")); assertTrue(Boolean.TRUE.equals(row.get("statusStale")));
            String json = new ObjectMapper().writeValueAsString(result);
            assertFalse(json.contains(PASSWORD)); assertFalse(json.contains("ciphertext"));
        } finally { SecurityContext.release(); }
    }
    @Test public void forgedDeviceCredentialCannotReadOrAcknowledgeAnything() {
        com.hmdm.persistence.AgentCommandDAO commands = new com.hmdm.persistence.AgentCommandDAO(null, null, null, null) {
            public String getDeviceSecretHash(String number) { return com.hmdm.util.CryptoUtil.getSHA256String("right-secret"); }
        };
        service.password(new ArrayList<>(Arrays.asList(device(1))), PASSWORD, false, NOW);
        RemoteSupportResource resource = new RemoteSupportResource(null, null, commands, null, service, number -> fail());
        RemoteSupportService.Sync r = request(); r.deviceNumber = "test-1";
        assertNotEquals("OK", resource.sync("Bearer wrong-secret", r, response()).getStatus().toString());
        assertEquals(0, rows.get("1:password").attempts);
    }
    @Test public void unavailableKeyDoesNotSpendAttemptsAndDoesNotPreventClear() {
        Device d = device(1); service.password(new ArrayList<>(Arrays.asList(d)), PASSWORD, false, NOW);
        RemoteSupportService unavailable = new RemoteSupportService(mapper, new SecretBox() {
            public String open(String encrypted, String context) { throw new IllegalStateException("Key unavailable"); }
        });
        try { unavailable.sync(d, request(), NOW); fail(); } catch (IllegalStateException expected) { }
        assertEquals(0, rows.get("1:password").attempts);
        unavailable.password(new ArrayList<>(Arrays.asList(d)), null, true, NOW + 1);
        assertEquals("clear", unavailable.sync(d, request(), NOW + 2).get("password").action);
    }
}
