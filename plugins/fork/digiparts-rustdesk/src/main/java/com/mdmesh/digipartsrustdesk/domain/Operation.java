/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.mdmesh.digipartsrustdesk.domain;

/** Internal persistence only. Never return this object to the console. */
public class Operation {
    public int deviceId;
    public String kind, action, revision, ciphertext, state, lease;
    public int attempts;
    public long nextAt, expiresAt, updatedAt;
}
