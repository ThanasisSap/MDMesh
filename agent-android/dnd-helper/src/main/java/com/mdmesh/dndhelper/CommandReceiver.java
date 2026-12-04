package com.mdmesh.dndhelper;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;

/** Explicit ordered broadcasts, protected by a signature permission. */
public final class CommandReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if ("com.mdmesh.dndhelper.ENABLE".equals(action)) {
            HelperState.enable(context, true);
            try {
                Intent service = new Intent(context, DndService.class);
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service);
                else context.startService(service);
            } catch (RuntimeException error) { HelperState.error(context, error.toString()); }
        } else if ("com.mdmesh.dndhelper.DISABLE".equals(action)) {
            HelperState.enable(context, false);
            context.stopService(new Intent(context, DndService.class));
        } else if (!"com.mdmesh.dndhelper.GET_STATUS".equals(action)) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        Bundle result = new Bundle();
        result.putString("version", BuildConfig.VERSION_NAME);
        result.putBoolean("policy_access", manager.isNotificationPolicyAccessGranted());
        result.putBoolean("service_running", DndService.running);
        result.putBoolean("enabled", HelperState.enabled(context));
        result.putInt("interruption_filter", manager.getCurrentInterruptionFilter());
        result.putLong("last_success", HelperState.lastSuccess(context));
        result.putString("error", HelperState.error(context));
        setResultExtras(result);
    }
}
