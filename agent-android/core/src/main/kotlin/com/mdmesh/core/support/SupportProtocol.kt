package com.mdmesh.core.support

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

// Deliberately separate from telemetry, configuration and the general command queue.
@Serializable
class SupportAck(val revision: String, val lease: String? = null, val state: String)

@Serializable
class SupportSyncRequest(
    val deviceNumber: String,
    val supported: Boolean,
    val passwordAck: SupportAck? = null,
    val supportAck: SupportAck? = null,
)

@Serializable
class SupportDelivery(
    val revision: String,
    val lease: String? = null,
    val action: String? = null,
    val validForMs: Long = 0,
    val password: String? = null,
) {
    override fun toString(): String = "SupportDelivery(redacted)"
}

@Serializable
class SupportDeliveries(val password: SupportDelivery? = null, val support: SupportDelivery? = null)

@Serializable
class SupportResponse(val status: String? = null, val data: SupportDeliveries? = null) {
    val isOk: Boolean get() = status == "OK"
}

interface SupportApi {
    @POST("rest/plugins/digiparts-rustdesk/public/sync")
    suspend fun sync(
        @Header("Authorization") authorization: String,
        @Body request: SupportSyncRequest,
    ): SupportResponse
}

fun interface RemoteSupportSync {
    suspend fun sync(deviceId: String, authorization: String)
}
