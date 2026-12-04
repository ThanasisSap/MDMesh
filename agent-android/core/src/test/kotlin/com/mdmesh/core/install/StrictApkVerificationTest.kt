package com.mdmesh.core.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StrictApkVerificationTest {
    @Test fun `requires exact package version and signer`() {
        fun check(pkg: String?, version: Long, signers: Set<String>, trusted: Set<String> = setOf("agent")) =
            strictApkProblem("com.mdmesh.dndhelper", 3, pkg, version, signers, trusted)
        assertNull(check("com.mdmesh.dndhelper", 3, setOf("agent")))
        assertEquals("APK package name mismatch", check("other", 3, setOf("agent")))
        assertEquals("APK version code mismatch", check("com.mdmesh.dndhelper", 2, setOf("agent")))
        assertEquals("APK signing certificate mismatch", check("com.mdmesh.dndhelper", 3, setOf("other")))
        assertEquals("APK signing certificate mismatch", check("com.mdmesh.dndhelper", 3, emptySet()))
        assertEquals("APK signing certificate mismatch", check("com.mdmesh.dndhelper", 3, setOf("agent"), emptySet()))
    }
}
