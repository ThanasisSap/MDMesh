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
}
