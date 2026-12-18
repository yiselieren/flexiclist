package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ChecklistProgress {
    private static final String PREFERENCES = "checklist_progress";
    private static final String SAVED_PREFIX = "saved:";

    final String title;
    final String info;
    final ItemList flatItems;
    final List<ItemList> topics;
    private final SharedPreferences preferences;
    private final String checklistKey;

    ChecklistProgress(Context context, File file, Uri documentUri) throws IOException {
        Checklist checklist = Utils.readChecklist(file);
        title = checklist.title;
        info = checklist.info;
        preferences = preferences(context);
        checklistKey = documentUri == null ? SAVED_PREFIX + file.getName()
                : "document:" + hash(documentUri.toString());
        flatItems = checklist.topics.isEmpty()
                ? new ItemList(checklist.title, checklist.items, "flat", Collections.emptyList()) : null;
        topics = buildTopics(checklist.topics, "");
    }

    private static List<ItemList> buildTopics(List<Checklist.Topic> source, String keyPrefix) {
        if (source.isEmpty()) {
            return Collections.emptyList();
        }
        // Match unchanged text after edits and keep repeated headings and items distinct.
        List<ItemList> topics = new ArrayList<>();
        Map<String, Integer> occurrences = new HashMap<>();
        for (Checklist.Topic topic : source) {
            int occurrence = nextOccurrence(occurrences, topic.name);
            String key = keyPrefix + hash(topic.name) + "/" + occurrence;
            List<ItemList> children = buildTopics(topic.topics, key + "/");
            if (!topic.items.isEmpty() || !children.isEmpty()) {
                topics.add(new ItemList(topic.name, topic.items, key, children));
            }
        }
        return topics;
    }

    ItemList topicAt(int[] path) {
        List<ItemList> siblings = topics;
        ItemList topic = null;
        for (int index : path) {
            if (index < 0 || index >= siblings.size()) {
                return null;
            }
            topic = siblings.get(index);
            siblings = topic.topics;
        }
        return topic;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }

    static void forgetSaved(Context context, String filename) {
        preferences(context).edit().remove(SAVED_PREFIX + filename).apply();
    }

    static void resetAll(Context context) {
        preferences(context).edit().clear().apply();
    }

    Set<String> checkedItems() {
        return preferences.getStringSet(checklistKey, Collections.emptySet());
    }

    Counts totalCounts() {
        Set<String> checked = checkedItems();
        if (flatItems != null) {
            return flatItems.counts(checked);
        }

        int passed = 0;
        int total = 0;
        for (ItemList topic : topics) {
            Counts counts = topic.counts(checked);
            passed += counts.passed;
            total += counts.total;
        }
        return new Counts(passed, total);
    }

    void setChecked(String itemKey, boolean checked) {
        Set<String> current = checkedItems();
        if (current.contains(itemKey) == checked) {
            return;
        }
        Set<String> updated = new HashSet<>(current);
        if (checked) {
            updated.add(itemKey);
        } else {
            updated.remove(itemKey);
        }
        preferences.edit().putStringSet(checklistKey, updated).apply();
    }

    void reset() {
        preferences.edit().remove(checklistKey).apply();
    }

    private static int nextOccurrence(Map<String, Integer> occurrences, String text) {
        Integer count = occurrences.get(text);
        int occurrence = count == null ? 1 : count + 1;
        occurrences.put(text, occurrence);
        return occurrence;
    }

    private static String hash(String text) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    static final class Counts {
        final int passed;
        final int total;

        Counts(int passed, int total) {
            this.passed = passed;
            this.total = total;
        }
    }

    static final class ItemList {
        final String name;
        final List<Checklist.Entry> entries;
        final List<ItemList> topics;
        private final String key;
        private List<String> itemKeys;

        ItemList(String name, List<Checklist.Entry> entries, String key, List<ItemList> topics) {
            this.name = name;
            this.entries = entries;
            this.key = key;
            this.topics = topics;
        }

        Counts counts(Set<String> checked) {
            int passed = passedCount(checked);
            int total = entries.size();
            for (ItemList topic : topics) {
                Counts counts = topic.counts(checked);
                passed += counts.passed;
                total += counts.total;
            }
            return new Counts(passed, total);
        }

        private int passedCount(Set<String> checked) {
            if (checked.isEmpty()) {
                return 0;
            }
            int passed = 0;
            for (String key : itemKeys()) {
                if (checked.contains(key)) {
                    passed++;
                }
            }
            return passed;
        }

        List<String> itemKeys() {
            if (itemKeys == null) {
                itemKeys = new ArrayList<>(entries.size());
                Map<String, Integer> occurrences = new HashMap<>();
                for (Checklist.Entry item : entries) {
                    String text = item.text();
                    int occurrence = nextOccurrence(occurrences, text);
                    itemKeys.add(key + "/" + hash(text) + "/" + occurrence);
                }
            }
            return itemKeys;
        }
    }
}
