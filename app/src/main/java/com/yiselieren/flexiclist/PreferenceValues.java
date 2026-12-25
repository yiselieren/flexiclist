package com.yiselieren.flexiclist;

import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

final class PreferenceValues {
    private PreferenceValues() {}

    static String string(SharedPreferences preferences, String key, String fallback) {
        try {
            return preferences.getString(key, fallback);
        } catch (ClassCastException e) {
            return fallback;
        }
    }

    static int integer(SharedPreferences preferences, String key, int fallback) {
        try {
            return preferences.getInt(key, fallback);
        } catch (ClassCastException e) {
            return fallback;
        }
    }

    static int opaqueColor(SharedPreferences preferences, String key, int fallback) {
        int color = integer(preferences, key, fallback);
        return (color >>> 24) == 0xff ? color : fallback;
    }

    static boolean bool(SharedPreferences preferences, String key, boolean fallback) {
        try {
            return preferences.getBoolean(key, fallback);
        } catch (ClassCastException e) {
            return fallback;
        }
    }

    static Set<String> strings(Object value) {
        Set<String> strings = new HashSet<>();
        if (value instanceof Set<?> set) {
            for (Object entry : set) {
                if (entry instanceof String string) {
                    strings.add(string);
                }
            }
        }
        return strings;
    }
}
