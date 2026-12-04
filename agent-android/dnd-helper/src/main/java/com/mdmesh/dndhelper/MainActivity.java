package com.mdmesh.dndhelper;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private TextView status;
    private NotificationManager manager;
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refresh(); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        manager = getSystemService(NotificationManager.class);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (24 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);
        status = new TextView(this);
        status.setTextSize(18);
        layout.addView(status);
        Button button = new Button(this);
        button.setText("Grant Notification Policy Access");
        button.setOnClickListener(view -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
        layout.addView(button);
        setContentView(layout);
    }

    @Override protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        filter.addAction(NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver, filter);
        refresh();
        if (HelperState.enabled(this)) {
            try {
                Intent service = new Intent(this, DndService.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
            } catch (RuntimeException error) {
                HelperState.error(this, error.toString());
            }
        }
    }

    @Override protected void onPause() {
        unregisterReceiver(receiver);
        super.onPause();
    }

    private void refresh() {
        int filter = manager.getCurrentInterruptionFilter();
        String name;
        switch (filter) {
            case NotificationManager.INTERRUPTION_FILTER_ALL: name = "OFF (ALL)"; break;
            case NotificationManager.INTERRUPTION_FILTER_PRIORITY: name = "ON (PRIORITY)"; break;
            case NotificationManager.INTERRUPTION_FILTER_NONE: name = "ON (NONE)"; break;
            case NotificationManager.INTERRUPTION_FILTER_ALARMS: name = "ON (ALARMS)"; break;
            default: name = "UNKNOWN (" + filter + ")";
        }
        status.setText("DND: " + name + "\nNotification Policy Access: "
                + (manager.isNotificationPolicyAccessGranted() ? "granted" : "not granted"));
    }
}
