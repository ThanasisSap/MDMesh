package com.hmdm.rest.resource.support;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveConfigOutcomesTest {
    @Test public void acceptsOnlyACompleteSnapshotOfTheAssignedRevision() {
        String telemetry = "{\"configOutcomes\":{\"revision\":\"r1\",\"outcomes\":{\"dndProtection\":\"deferred: access_required\"}}}";
        assertNotNull(LiveConfigOutcomes.read(telemetry, "r1"));
        assertTrue(LiveConfigOutcomes.hasDeferred(LiveConfigOutcomes.read(telemetry, "r1")));
        assertFalse(LiveConfigOutcomes.hasDeferred(LiveConfigOutcomes.read("{\"configOutcomes\":{\"revision\":\"r1\",\"outcomes\":{\"x\":\"applied\"}}}", "r1")));
        assertNull(LiveConfigOutcomes.read(telemetry, "r2"));
        assertNull(LiveConfigOutcomes.read("{\"configOutcomes\":{\"revision\":\"r1\",\"outcomes\":{\"x\":true}}}", "r1"));
        assertNull(LiveConfigOutcomes.read("{", "r1"));
    }

    @Test public void onlyMissingAppRestrictionsAreNotWarnings() {
        String protectedOnly = "{\"outcomes\":{\"appRestrictions.com.example.app\":\"deferred: Not installed\"}}";
        assertFalse(LiveConfigOutcomes.hasDeferred(LiveConfigOutcomes.readDetail(protectedOnly)));
        String mixed = "{\"outcomes\":{\"appRestrictions.com.example.app\":\"deferred: Not installed\","
                + "\"dndProtection\":\"deferred: access_required\"}}";
        assertTrue(LiveConfigOutcomes.hasDeferred(LiveConfigOutcomes.readDetail(mixed)));
        assertTrue(LiveConfigOutcomes.hasDeferred(LiveConfigOutcomes.readDetail(
                "{\"outcomes\":{\"appPermissions.com.example.app\":\"deferred: Not installed\"}}")));
        assertTrue(LiveConfigOutcomes.hasDeferred(LiveConfigOutcomes.readDetail(
                "{\"outcomes\":{\"appRestrictions.com.example.app\":\"deferred: access_required\"}}")));
        assertTrue(LiveConfigOutcomes.hasFailed(LiveConfigOutcomes.readDetail(
                "{\"outcomes\":{\"appRestrictions.com.example.app\":\"failed: denied\"}}")));
        assertNull(LiveConfigOutcomes.readDetail("{\"outcomes\":{\"x\":true}}"));
        assertNull(LiveConfigOutcomes.readDetail("{"));
    }
}
