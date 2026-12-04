package com.mdmesh.dndhelper;

import android.content.Context;
import android.content.SharedPreferences;

final class HelperState {
    private static SharedPreferences prefs(Context context) { return context.getSharedPreferences("policy", Context.MODE_PRIVATE); }
    static boolean enabled(Context context) { return prefs(context).getBoolean("enabled", false); }
    static void enable(Context context, boolean enabled) { prefs(context).edit().putBoolean("enabled", enabled).commit(); }
    static void error(Context context, String error) { prefs(context).edit().putString("error", error).apply(); }
    static void success(Context context) { prefs(context).edit().putLong("last_success", System.currentTimeMillis()).remove("error").apply(); }
    static long lastSuccess(Context context) { return prefs(context).getLong("last_success", 0); }
    static String error(Context context) { return prefs(context).getString("error", null); }
}
