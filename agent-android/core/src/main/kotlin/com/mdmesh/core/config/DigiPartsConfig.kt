package com.mdmesh.core.config

import com.mdmesh.proto.ConfigApplyPayload
import com.mdmesh.proto.ConfigApplyResult
import com.mdmesh.proto.ConfigDndProtection
import com.mdmesh.proto.ConfigOutcome

/** Fork sections and outcome reporting, alongside the upstream configuration sections. */
class DigiPartsConfig(
    private val appRestrictions: AppRestrictions? = null,
    private val applyDndProtection: (suspend (ConfigDndProtection) -> String)? = null,
    val onResult: (ConfigApplyResult) -> Unit = {},
    val onPackageResult: (ConfigApplyResult) -> Unit = onResult,
) {
    suspend fun apply(
        doc: ConfigApplyPayload,
        previous: List<ConfigApplyPayload>,
        outcomes: MutableMap<String, String>,
    ) {
        applyRestrictions(doc, previous, outcomes)
        doc.dndProtection?.let { policy ->
            outcomes["dndProtection"] = section("DND protection unavailable") {
                applyDndProtection?.invoke(policy) ?: ConfigOutcome.UNSUPPORTED
            }
        }
    }

    fun applyRestrictions(
        doc: ConfigApplyPayload,
        previous: List<ConfigApplyPayload>,
        outcomes: MutableMap<String, String>,
        onlyPackages: Set<String>? = null,
    ) {
        val protected = (doc.dndProtection ?: previous.lastOrNull { it.dndProtection != null }?.dndProtection)
            ?.enabled == true
        val helper = if (protected) setOf("com.mdmesh.dndhelper") else emptySet()
        val restrictions = doc.appRestrictions
            ?: if (protected) previous.lastOrNull { it.appRestrictions != null }?.appRestrictions else null
        restrictions?.let {
            runCatching { checkNotNull(appRestrictions).apply(it, helper, onlyPackages) }
                .onSuccess { outcomes.putAll(it) }
                .onFailure {
                    outcomes["appRestrictions"] = ConfigOutcome.failed(it.message ?: "app restrictions unavailable")
                }
        }
        if (restrictions == null && protected && appRestrictions != null) {
            runCatching { checkNotNull(appRestrictions).apply(emptyMap(), helper, helper) }
                .onSuccess { outcomes.putAll(it) }
                .onFailure {
                    outcomes["appRestrictions"] = ConfigOutcome.failed(it.message ?: "app restrictions unavailable")
                }
        }
    }
}
