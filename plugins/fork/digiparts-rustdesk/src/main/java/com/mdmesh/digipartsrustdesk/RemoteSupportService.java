/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.mdmesh.digipartsrustdesk;

import com.mdmesh.digipartsrustdesk.domain.Operation;
import com.mdmesh.digipartsrustdesk.mapper.OperationMapper;
import com.hmdm.persistence.domain.Device;
import org.mybatis.guice.transactional.Transactional;
import javax.inject.Inject;
import javax.inject.Singleton;
import java.util.*;

@Singleton
public class RemoteSupportService {
    static final int MAX_ATTEMPTS = 5;
    static final long LEASE_MS = 60_000;
    static final long SUPPORT_TTL_MS = 180_000;
    private final OperationMapper mapper;
    private final SecretBox box;
    @Inject public RemoteSupportService(OperationMapper mapper, SecretBox box) { this.mapper = mapper; this.box = box; }

    public List<Operation> passwordStatuses() { return mapper.allPasswordStatuses(); }

    static void validatePassword(String password) {
        if (password == null || password.length() < 8 || password.length() > 256)
            throw new IllegalArgumentException("Password must contain 8–256 UTF-16 units");
        // Avoid lossy UTF-8 conversion of an ill-formed JSON string.
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (++i == password.length() || !Character.isLowSurrogate(password.charAt(i)))
                    throw new IllegalArgumentException("Invalid password encoding");
            } else if (Character.isLowSurrogate(c)) throw new IllegalArgumentException("Invalid password encoding");
        }
    }
    private static String context(Device d, Operation op) {
        return d.getCustomerId() + ":" + d.getId() + ":" + op.revision;
    }
    @Transactional
    public void password(List<Device> devices, String password, boolean clear, long now) {
        if (!clear) validatePassword(password);
        // Consistent lock order for overlapping fleet selections. All writes roll back together.
        devices.sort(Comparator.comparing(Device::getId));
        for (Device device : devices) {
            if (mapper.lockDevice(device.getId()) == null) throw new IllegalArgumentException("Device unavailable");
            Operation op = fresh(device, "password", now);
            op.action = clear ? "clear" : "set";
            op.ciphertext = clear ? null : box.seal(password, context(device, op));
            mapper.save(op);
        }
    }
    @Transactional
    public void support(Device device, long now) {
        if (mapper.lockDevice(device.getId()) == null) throw new IllegalArgumentException("Device unavailable");
        for (Operation old : mapper.lock(device.getId())) {
            if ("support".equals(old.kind) && old.expiresAt > now && !terminalSupport(old.state))
                throw new IllegalArgumentException("A support request is already open");
        }
        Operation op = fresh(device, "support", now);
        op.expiresAt = now + SUPPORT_TTL_MS;
        mapper.save(op);
    }
    private Operation fresh(Device device, String kind, long now) {
        Operation op = new Operation();
        op.deviceId = device.getId(); op.kind = kind; op.revision = UUID.randomUUID().toString();
        op.state = "pending"; op.updatedAt = now;
        return op;
    }
    static boolean terminalSupport(String state) {
        return Arrays.asList("declined", "launched", "launch_failed", "expired", "unavailable").contains(state);
    }
    static boolean acknowledge(Operation op, Ack ack, long now) {
        if (ack == null || !Objects.equals(op.revision, ack.revision)) return false;
        if ("password".equals(op.kind)) {
            if (!"applying".equals(op.state) || !Objects.equals(op.lease, ack.lease)) return false;
            if ("applied".equals(ack.state)) {
                op.state = "applied";
                op.ciphertext = null; // No redelivery after confirmed application.
            } else if ("unsupported".equals(ack.state)) op.state = "unsupported";
            else if ("retry".equals(ack.state)) op.state = op.attempts >= MAX_ATTEMPTS ? "failed" : "retry";
            else return false;
        } else {
            if (terminalSupport(op.state)) return false;
            if (now >= op.expiresAt) op.state = "expired";
            else if (Arrays.asList("notified", "declined", "accepted", "launched", "launch_failed", "unavailable", "expired").contains(ack.state)) {
                if ("accepted".equals(op.state) && "notified".equals(ack.state)) return false;
                op.state = ack.state;
            } else return false;
        }
        op.updatedAt = now;
        return true;
    }
    public static class Ack {
        public String revision, lease, state;
    }
    public static class Sync {
        public String deviceNumber;
        public boolean supported;
        public Ack passwordAck, supportAck;
    }
    public static class Delivery {
        public String revision, lease, action;
        public long validForMs;
        // Used exclusively in authenticated, TLS-only device delivery, never admin/status responses.
        public String password;
    }
    @Transactional
    public Map<String, Delivery> sync(Device device, Sync request, long now) {
        Map<String, Delivery> deliveries = new HashMap<>();
        if (mapper.lockDevice(device.getId()) == null) return deliveries;
        for (Operation op : mapper.lock(device.getId())) {
            acknowledge(op, "password".equals(op.kind) ? request.passwordAck : request.supportAck, now);
            if (!request.supported && Arrays.asList("pending", "retry").contains(op.state)) {
                op.state = "waiting_compatible"; op.updatedAt = now;
            }
            if ("support".equals(op.kind)) {
                if (!terminalSupport(op.state) && now >= op.expiresAt) { op.state = "expired"; op.updatedAt = now; }
                if (request.supported && !terminalSupport(op.state)) {
                    Delivery d = delivery(op); d.validForMs = op.expiresAt - now;
                    deliveries.put("support", d);
                }
            } else if (request.supported && Arrays.asList("pending", "retry", "applying", "waiting_compatible").contains(op.state) && now >= op.nextAt) {
                if (op.attempts >= MAX_ATTEMPTS) { op.state = "failed"; op.updatedAt = now; }
                else {
                    // Decrypt before claiming: a missing/wrong key must not spend an attempt.
                    if ("set".equals(op.action) && op.ciphertext == null)
                        throw new IllegalStateException("Remote support secret unavailable");
                    String password = op.ciphertext == null ? null : box.open(op.ciphertext, context(device, op));
                    op.attempts++; op.lease = UUID.randomUUID().toString(); op.state = "applying";
                    op.nextAt = now + LEASE_MS * (1L << (op.attempts - 1)); op.updatedAt = now;
                    Delivery d = delivery(op); d.action = op.action;
                    d.password = password; d.validForMs = LEASE_MS;
                    deliveries.put("password", d);
                }
            }
            mapper.save(op);
        }
        return deliveries;
    }
    private Delivery delivery(Operation op) {
        Delivery d = new Delivery(); d.revision = op.revision; d.lease = op.lease;
        return d;
    }
    public List<Map<String, Object>> status(Device device, long now) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Operation op : mapper.status(device.getId())) {
            Map<String, Object> status = new LinkedHashMap<>();
            boolean expired = "support".equals(op.kind) && !terminalSupport(op.state) && now >= op.expiresAt;
            status.put("kind", op.kind);
            status.put("action", op.action);
            status.put("state", expired ? "expired" : op.state);
            status.put("attempts", op.attempts); status.put("updatedAt", expired ? op.expiresAt : op.updatedAt);
            status.put("expiresAt", op.expiresAt); result.add(status);
        }
        return result;
    }
}
