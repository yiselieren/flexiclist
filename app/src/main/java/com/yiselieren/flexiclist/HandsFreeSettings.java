package com.yiselieren.flexiclist;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

final class HandsFreeSettings {
    private static final String PREFERENCES = "hands_free";
    private static final String ENABLED = "enabled";
    private static final String HEBREW = "hebrew_commands";

    final boolean enabled;
    final boolean hebrew;

    HandsFreeSettings(boolean enabled, boolean hebrew) {
        this.enabled = enabled;
        this.hebrew = hebrew;
    }

    static HandsFreeSettings load(Context context) {
        SharedPreferences preferences = preferences(context);
        return new HandsFreeSettings(isSupported() && preferences.getBoolean(ENABLED, false),
                preferences.getBoolean(HEBREW, false));
    }

    static boolean isSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N;
    }

    void save(Context context) {
        preferences(context).edit().putBoolean(ENABLED, enabled).putBoolean(HEBREW, hebrew).apply();
    }

    static boolean canRecord(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
