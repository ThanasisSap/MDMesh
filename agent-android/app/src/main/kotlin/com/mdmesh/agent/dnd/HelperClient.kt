package com.mdmesh.agent.dnd

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import com.mdmesh.agent.admin.HelperProtection

/** Explicit IPC; only a helper signed with the agent's certificate is trusted. */
object HelperClient {
    enum class Command(val action: String) {
        ENABLE("ENABLE"), DISABLE("DISABLE"), GET_STATUS("GET_STATUS")
    }

    fun send(context: Context, command: Command, callback: (Result<Bundle>) -> Unit) {
        if (context.packageManager.checkSignatures(context.packageName, HelperProtection.PACKAGE) != PackageManager.SIGNATURE_MATCH) {
            callback(Result.failure(SecurityException("Helper missing or signature mismatch")))
            return
        }
        val intent = Intent("com.mdmesh.dndhelper.${command.action}").setComponent(
            ComponentName(HelperProtection.PACKAGE, "com.mdmesh.dndhelper.CommandReceiver"),
        )
        try {
            context.sendOrderedBroadcast(intent, null, object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val status = getResultExtras(false)
                    if (status == null) callback(Result.failure(IllegalStateException("Helper did not respond")))
                    else callback(Result.success(status))
                }
            }, null, 0, null, null)
        } catch (error: RuntimeException) {
            callback(Result.failure(error))
        }
    }
}
