package com.mdmesh.core.config

import android.content.Context
import com.mdmesh.proto.ConfigApplyResult
import com.mdmesh.proto.ProtocolJson
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Last complete local apply, carried in telemetry until a newer apply replaces it. */
@Singleton
class ConfigResultStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("mdm_config_results", Context.MODE_PRIVATE)

    fun save(result: ConfigApplyResult) {
        check(prefs.edit().putString("result", ProtocolJson.json.encodeToString(ConfigApplyResult.serializer(), result)).commit())
    }

    fun read(): ConfigApplyResult? = prefs.getString("result", null)?.let {
        runCatching { ProtocolJson.json.decodeFromString(ConfigApplyResult.serializer(), it) }.getOrNull()
    }
}
