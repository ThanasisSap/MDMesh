package com.mdmesh.agent.dnd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HelperPolicyTest {
    @Test fun `approved policy round trips for offline reapply`() {
        val policy = HelperPolicy(HelperPolicy.Mode.ENABLED, "https://example.test/helper.apk", 3, "a".repeat(64))
        assertEquals(policy, HelperPolicy.decode(policy.encode()))
        val removal = HelperPolicy(HelperPolicy.Mode.REMOVED)
        assertEquals(removal, HelperPolicy.decode(removal.encode()))
    }

    @Test fun `install policy requires url version and sha256`() {
        val valid = HelperPolicy(HelperPolicy.Mode.ENABLED, "https://example.test/helper.apk", 3, "a".repeat(64))
        valid.validate()
        for (invalid in listOf(valid.copy(url = "file:///x"), valid.copy(versionCode = 0), valid.copy(sha256 = "bad"))) {
            assertThrows(IllegalArgumentException::class.java) { invalid.validate() }
        }
    }
}
