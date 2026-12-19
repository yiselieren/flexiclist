package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Filenames of the saved checklists that the user marked as emergency checklists. */
final class EmergencyChecklists {
    private static final String PREFERENCES = "emergency_checklists";
    private static final String FILENAMES = "filenames";

    private EmergencyChecklists() {}

    static boolean contains(Context context, String filename) {
        return load(context).contains(filename);
    }

    static void set(Context context, String filename, boolean emergency) {
        Set<String> filenames = new HashSet<>(load(context));
        if (emergency ? filenames.add(filename) : filenames.remove(filename)) {
            preferences(context).edit().putStringSet(FILENAMES, filenames).apply();
        }
    }

    private static Set<String> load(Context context) {
        return preferences(context).getStringSet(FILENAMES, Collections.emptySet());
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
