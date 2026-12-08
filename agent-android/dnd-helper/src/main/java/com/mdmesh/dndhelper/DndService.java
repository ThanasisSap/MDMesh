package com.mdmesh.dndhelper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

public final class DndService extends Service {
    static final String TAG = "DIGIPARTS_DND_HELPER";
    private static final String CHANNEL = "dnd_monitor";
    private final Handler handler = new Handler(Looper.getMainLooper());
    static boolean running;
    private NotificationManager manager;
    private RetryCycle cycle;
    private boolean registered;
    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED.equals(intent.getAction())) {
                cycle.start();
            }
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "DND monitoring", NotificationManager.IMPORTANCE_LOW));
        }
        Intent launch = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        startForeground(1, builder.setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle(getString(R.string.app_name)).setContentText("Monitoring Do Not Disturb")
                .setContentIntent(pending).setOngoing(true).build());
        running = true;
        cycle = new RetryCycle(new RetryCycle.Environment() {
            @Override public boolean hasAccess() { return manager.isNotificationPolicyAccessGranted(); }
            @Override public int filter() { return manager.getCurrentInterruptionFilter(); }
            @Override public void clear() { manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL); }
            @Override public void postDelayed(Runnable task, long delay) { handler.postDelayed(task, delay); }
            @Override public void cancel(Runnable task) { handler.removeCallbacks(task); }
            @Override public void log(String message) {
                Log.i(TAG, message);
                if (message.startsWith("DND off;")) HelperState.success(DndService.this);
                if ((message.startsWith("Attempt ") && message.contains("failed:"))
                        || message.startsWith("Attempts exhausted")
                        || message.startsWith("Notification Policy Access missing")) HelperState.error(DndService.this, message);
            }
            @Override public void onPolicyEnforced() {
                AgentEventRelay.report(DndService.this, "policyEnforced", NotificationManager.INTERRUPTION_FILTER_ALL);
            }
        });
        IntentFilter filter = new IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(receiver, filter);
        registered = true;
        Log.i(TAG, "Service started; checking initial filter");
        if (HelperState.enabled(this)) cycle.start();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (!HelperState.enabled(this)) { stopSelf(); return START_NOT_STICKY; }
        cycle.start();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        running = false;
        cycle.stop();
        if (registered) unregisterReceiver(receiver);
        registered = false;
        Log.i(TAG, "Service destroyed");
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
