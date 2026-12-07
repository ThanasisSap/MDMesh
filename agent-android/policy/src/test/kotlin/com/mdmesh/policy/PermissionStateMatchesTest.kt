package com.mdmesh.policy

import android.app.admin.DevicePolicyManager.*
import org.junit.Assert.*
import org.junit.Test

class PermissionStateMatchesTest {
    @Test fun `both policy and actual grant must match`() {
        assertTrue(permissionStateMatches(PERMISSION_GRANT_STATE_GRANTED, PERMISSION_GRANT_STATE_GRANTED, true))
        assertFalse(permissionStateMatches(PERMISSION_GRANT_STATE_GRANTED, PERMISSION_GRANT_STATE_GRANTED, false))
        assertFalse(permissionStateMatches(PERMISSION_GRANT_STATE_DENIED, PERMISSION_GRANT_STATE_DENIED, true))
        assertFalse(permissionStateMatches(PERMISSION_GRANT_STATE_GRANTED, PERMISSION_GRANT_STATE_DEFAULT, true))
        assertTrue(permissionStateMatches(PERMISSION_GRANT_STATE_DEFAULT, PERMISSION_GRANT_STATE_DEFAULT, false))
    }
}
