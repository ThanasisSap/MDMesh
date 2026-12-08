package com.mdmesh.dndhelper;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/** Sends only DND state metadata to the same-signed Agent; notification content is never inspected. */
final class AgentEventRelay {
    private static final String ACTION = "com.mdmesh.agent.action.HELPER_EVENT";
    private static final String RECEIVER_PERMISSION = "com.mdmesh.agent.permission.REPORT_DEVICE_EVENT";

    private AgentEventRelay() { }

    static void report(Context context, String kind, int value) {
        Intent event = new Intent(ACTION)
                .setComponent(new ComponentName("com.mdmesh.agent", "com.mdmesh.agent.service.HelperEventReceiver"))
                .putExtra("kind", kind)
                .putExtra("value", value)
                .putExtra("ts", System.currentTimeMillis());
        context.sendBroadcast(event, RECEIVER_PERMISSION);
    }
}
