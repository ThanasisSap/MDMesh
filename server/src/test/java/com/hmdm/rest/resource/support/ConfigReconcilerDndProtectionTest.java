/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.resource.support;

import com.hmdm.persistence.UnsecureDAO;
import com.hmdm.persistence.domain.Application;
import com.hmdm.persistence.domain.ApplicationVersion;
import com.hmdm.persistence.domain.Configuration;
import com.hmdm.persistence.domain.Device;
import com.hmdm.persistence.domain.ManagedAppPermission;
import com.hmdm.rest.json.agent.DesiredConfig;
import com.hmdm.testsupport.Fakes;
import com.hmdm.util.DesiredConfigBuilder;
import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;

public class ConfigReconcilerDndProtectionTest {
    private static final String HASH = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final Set<String> CAPABLE = Collections.singleton(DesiredConfigBuilder.DND_PROTECTION_CAPABILITY);

    private static class FakeDao extends UnsecureDAO {
        final Configuration config = new Configuration();
        final Application app = new Application();
        final ApplicationVersion version = new ApplicationVersion();
        FakeDao() {
            super(null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                    "/tmp", 0, "com.mdmesh.agent");
            config.setId(7); config.setCustomerId(1); config.setDndProtectionEnabled(true);
            config.setDndHelperApplicationId(4);
            app.setId(4); app.setCustomerId(1); app.setPkg("com.mdmesh.dndhelper"); app.setLatestVersion(9);
            version.setApplicationId(4); version.setVersionCode(3);
            version.setUrl("https://example.test/helper.apk"); version.setApkHash(HASH);
        }
        @Override public Configuration getConfigurationById(Integer id) { return config; }
        @Override public <T> T inOneSnapshot(java.util.function.Supplier<T> reads) { return reads.get(); }
        @Override public List<Application> getPlainConfigurationAppsOptimized(Integer id) { return Collections.emptyList(); }
        @Override public List<ManagedAppPermission> getManagedAppPermissions(Integer id) { return Collections.emptyList(); }
        @Override public Application findApplicationById(Integer id) { return app; }
        @Override public ApplicationVersion findApplicationVersionById(Integer id) { return version; }
    }

    private static Device device() { Device d = new Device(); d.setConfigurationId(7); return d; }
    private static ConfigReconciler reconciler(FakeDao dao) {
        return new ConfigReconciler(dao, null, Fakes.noExtensionPoints());
    }

    @Test public void sendsSelectedLatestApkOnlyToCapableAgents() {
        FakeDao dao = new FakeDao();
        ConfigReconciler r = reconciler(dao);
        DesiredConfig current = r.currentDocument(device(), CAPABLE);
        assertTrue(current.getDndProtection().isEnabled());
        assertEquals("https://example.test/helper.apk", current.getDndProtection().getUrl());
        assertEquals(Integer.valueOf(3), current.getDndProtection().getVersionCode());
        assertEquals(HASH, current.getDndProtection().getSha256());
        DesiredConfig old = r.currentDocument(device(), Collections.emptySet());
        assertNull(old.getDndProtection());
        assertNotEquals(current.getRevision(), old.getRevision());
        assertNotEquals(old.getRevision(), r.currentRevision(device(), Collections.emptySet()));
        dao.version.setVersionCode(4);
        assertNotEquals(current.getRevision(), r.currentDocument(device(), CAPABLE).getRevision());
    }

    @Test public void disabledStopsEnforcementWithoutApkAndDoesNotDisturbOldAgents() {
        FakeDao dao = new FakeDao();
        dao.config.setDndProtectionEnabled(false);
        ConfigReconciler r = reconciler(dao);
        DesiredConfig disabled = r.currentDocument(device(), CAPABLE);
        assertFalse(disabled.getDndProtection().isEnabled());
        assertNull(disabled.getDndProtection().getUrl());
        assertEquals(r.currentDocument(device(), Collections.emptySet()).getRevision(),
                r.currentRevision(device(), Collections.emptySet()));
    }

    @Test public void refusesToSendUnownedOrUnverifiedApk() {
        FakeDao dao = new FakeDao();
        dao.app.setCustomerId(2);
        assertNull(reconciler(dao).currentDocument(device(), CAPABLE).getDndProtection());
        dao.app.setCustomerId(1); dao.version.setApkHash(null);
        ConfigReconciler r = reconciler(dao);
        assertNull(r.currentDocument(device(), CAPABLE).getDndProtection());
        assertNotEquals(r.currentDocument(device(), CAPABLE).getRevision(), r.currentRevision(device(), CAPABLE));
    }
}
