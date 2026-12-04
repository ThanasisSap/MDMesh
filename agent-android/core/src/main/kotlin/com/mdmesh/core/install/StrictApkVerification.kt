package com.mdmesh.core.install

/** Fail closed before opening an install session when an APK differs from the approved artifact. */
internal fun strictApkProblem(
    expectedPackage: String,
    expectedVersion: Long,
    actualPackage: String?,
    actualVersion: Long,
    actualSigners: Set<String>,
    trustedSigners: Set<String>,
): String? = when {
    actualPackage != expectedPackage -> "APK package name mismatch"
    actualVersion != expectedVersion -> "APK version code mismatch"
    actualSigners.isEmpty() || trustedSigners.isEmpty() || actualSigners != trustedSigners ->
        "APK signing certificate mismatch"
    else -> null
}
