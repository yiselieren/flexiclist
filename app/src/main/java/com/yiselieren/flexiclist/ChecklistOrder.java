package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.JsonReader;
import android.util.JsonToken;

import org.json.JSONArray;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class ChecklistOrder {
    private static final String PREFERENCES = "checklist_order";
    private static final String ORDER = "filenames";

    private ChecklistOrder() {}

    static ArrayList<String> load(Context context) throws IOException {
        SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        ArrayList<String> order = new ArrayList<>();
        String stored = PreferenceValues.string(preferences, ORDER, null);
        if (stored == null) {
            if (preferences.contains(ORDER)) {
                throw new IOException("Invalid checklist order setting");
            }
            return order;
        }
        Set<String> seen = new HashSet<>();

        try (JsonReader reader = new JsonReader(new StringReader(stored))) {
            reader.beginArray();
            while (reader.hasNext()) {
                if (reader.peek() != JsonToken.STRING) {
                    throw new IOException("Invalid filename in checklist order");
                }
                String filename = reader.nextString();
                if (!Utils.validFilename(filename)) {
                    throw new IOException("Invalid filename in checklist order");
                }
                if (seen.add(filename)) {
                    order.add(filename);
                }
            }
            reader.endArray();
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IOException("Unexpected data after the checklist order");
            }
        } catch (IllegalStateException e) {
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
