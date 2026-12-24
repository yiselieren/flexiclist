package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class ChecklistOrder {
    private static final String PREFERENCES = "checklist_order";
    private static final String ORDER = "filenames";

    private ChecklistOrder() {}

    static ArrayList<String> load(Context context) throws IOException {
        SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        String stored = preferences.getString(ORDER, "[]");
        ArrayList<String> order = new ArrayList<>();

        try {
            JSONArray saved = new JSONArray(stored);
            for (int index = 0; index < saved.length(); index++) {
                String filename = saved.optString(index);
                if (!filename.isEmpty() && filename.indexOf('/') < 0
                        && !filename.equals(".") && !filename.equals("..") && !order.contains(filename)) {
                    order.add(filename);
                }
            }
        } catch (JSONException e) {
            throw new IOException("Could not read the checklist order", e);
        }
        return order;
    }

    static void save(Context context, List<String> order) throws IOException {
        if (!context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit()
                .putString(ORDER, new JSONArray(order).toString())
                .commit()) {
            throw new IOException("Could not save the checklist order");
        }
    }
}
