package com.mdmesh.core.telemetry

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import com.mdmesh.proto.RustDeskStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RustDeskStatusCollector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val management: com.mdmesh.core.support.RustDeskManagement,
) {
    companion object {
        private const val PACKAGE = "com.digiparts.rustdesk"
        private const val AUTHORITY = "content://com.digiparts.rustdesk.id"
    }

    fun collect(): RustDeskStatus? {
        val capturedAt = System.currentTimeMillis()

        val installed = try {
            context.packageManager.getPackageInfo(PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: RuntimeException) {
            return null
        }

        if (!installed) {
            return RustDeskStatus(
                capturedAt = capturedAt,
                installed = false,
            )
        }

        val id = runCatching {
            context.contentResolver.query(
                Uri.parse("$AUTHORITY/id"),
                arrayOf("rustdesk_id"),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }
                } else null
            }
        }.getOrNull()

        val status = runCatching {
            context.contentResolver.query(
                Uri.parse("$AUTHORITY/status"),
                arrayOf("is_ready", "is_capturing"),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    Pair(
                        cursor.getInt(0) == 1,
                        cursor.getInt(1) == 1,
                    )
                } else null
            }
        }.getOrNull()

        return RustDeskStatus(
            capturedAt = capturedAt,
            installed = true,
            id = id,
            isReady = status?.first,
            isCapturing = status?.second,
            managementSupported = management.supported(),
        )
    }
}
