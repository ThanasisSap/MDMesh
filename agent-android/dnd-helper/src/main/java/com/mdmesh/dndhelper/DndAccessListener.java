package com.mdmesh.dndhelper;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.os.Build;
import android.service.notification.NotificationListenerService;

/** Experimental auto-approval listener; it does not handle notifications. */
public final class DndAccessListener extends NotificationListenerService {
    @Override public void onListenerConnected() {
        super.onListenerConnected();
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 27 && manager.isNotificationListenerAccessGranted(
                new ComponentName(this, DndAccessListener.class))) {
            AgentEventRelay.report(this, "listener", 1);
        }
        AgentEventRelay.report(this, "dnd", getCurrentInterruptionFilter());
    }

    @Override public void onListenerDisconnected() {
        super.onListenerDisconnected();
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 27 && !manager.isNotificationListenerAccessGranted(
                new ComponentName(this, DndAccessListener.class))) {
            AgentEventRelay.report(this, "listener", 0);
        }
    }

    @Override public void onInterruptionFilterChanged(int interruptionFilter) {
        AgentEventRelay.report(this, "dnd", interruptionFilter);
    }
}
