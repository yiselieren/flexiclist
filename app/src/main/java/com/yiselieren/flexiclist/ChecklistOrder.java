package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class ChecklistOrder {
    private static final String PREFERENCES = "checklist_order";
    private static final String ORDER = "filenames";

    private ChecklistOrder() {}

    static ArrayList<String> load(Context context, List<String> filenames) {
        SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        String stored = preferences.getString(ORDER, "[]");
        Set<String> remaining = new LinkedHashSet<>(filenames);
        ArrayList<String> order = new ArrayList<>(filenames.size());

        try {
            JSONArray saved = new JSONArray(stored);
            for (int index = 0; index < saved.length(); index++) {
                String filename = saved.optString(index);
                if (remaining.remove(filename)) {
                    order.add(filename);
                }
            }
        } catch (JSONException ignored) {
            // Fall back to the current list if a saved preference cannot be read.
        }

        order.addAll(remaining);
        String updated = new JSONArray(order).toString();
        if (!updated.equals(stored)) {
            preferences.edit().putString(ORDER, updated).apply();
        }
        return order;
    }

    static void save(Context context, List<String> order) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putString(ORDER, new JSONArray(order).toString())
                .apply();
    }
}
