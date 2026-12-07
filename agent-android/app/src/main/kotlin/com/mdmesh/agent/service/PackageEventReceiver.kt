package com.mdmesh.agent.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.mdmesh.agent.admin.HelperProtection
import com.mdmesh.core.telemetry.EventLog
import com.mdmesh.proto.EventType
import com.mdmesh.core.sync.ConfigReapplyWorker

/** Records app install/uninstall events into the telemetry [EventLog]. */
class PackageEventReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pkg = intent.data?.schemeSpecificPart
        // ACTION_PACKAGE_ADDED fires on update too; EXTRA_REPLACING distinguishes a fresh install.
        val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
        when (intent.action) {
            Intent.ACTION_PACKAGE_ADDED -> {
                if (!replacing) runCatching { EventLog(context).record(EventType.APP_INSTALLED, pkg) }
                if (pkg == HelperProtection.PACKAGE) runCatching { HelperProtection.restore(context) }
                if (pkg != null) schedule(context, pkg)
            }
            Intent.ACTION_PACKAGE_REMOVED -> if (!replacing) {
                runCatching { EventLog(context).record(EventType.APP_UNINSTALLED, pkg) }
                if (pkg != null) schedule(context, pkg)
            }
        }
    }

    private fun schedule(context: Context, pkg: String) {
        runCatching { ConfigReapplyWorker.scheduleAfterPackageChange(context, pkg) }
            .onFailure { Log.w("PackageEventReceiver", "Could not schedule reconciliation for $pkg", it) }
    }
}
