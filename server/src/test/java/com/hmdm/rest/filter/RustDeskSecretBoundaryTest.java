/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.hmdm.rest.filter;

import com.hmdm.plugins.audit.rest.filter.ResourceAuditInfo;
import org.junit.Test;
import static org.junit.Assert.assertFalse;

/** A future audit rule must never accidentally start capturing this secret channel. */
public class RustDeskSecretBoundaryTest {
    @Test public void secretRequestAndDeviceDeliveryAreNotBodyAudited() {
        assertFalse(ResourceAuditInfo.findAuditInfo("POST", "/rest/plugins/digiparts-rustdesk/private/password").isPresent());
        assertFalse(ResourceAuditInfo.findAuditInfo("POST", "/rest/plugins/digiparts-rustdesk/public/sync").isPresent());
    }
}
