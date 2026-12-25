package com.yiselieren.flexiclist;

import android.net.Uri;
import android.util.Base64;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ChecklistProgress {
    private static final String SAVED_PREFIX = "saved:";

    final String title;
    final String info;
    final String key;
    final String revision;
    final ItemList flatItems;
    final List<ItemList> topics;
    private volatile Status status;

    ChecklistProgress(Checklist checklist, String key, String revision, Set<String> checked) {
        title = checklist.title;
        info = checklist.info;
        this.key = key;
        this.revision = revision;
        topics = buildTopics(checklist.topics, "");
        flatItems = topics.isEmpty()
                ? new ItemList(checklist.title, checklist.items, "flat", Collections.emptyList()) : null;
        update(checked);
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

    static String savedKey(String filename) {
        return SAVED_PREFIX + filename;
    }

    static String savedName(String key) {
        return key.startsWith(SAVED_PREFIX) ? key.substring(SAVED_PREFIX.length()) : null;
    }

    static String key(File file, Uri documentUri, String revision) {
        return documentUri == null ? savedKey(file.getName())
                : documentKey(documentUri.toString(), revision);
    }

    static String documentKey(String uri, String revision) {
        return "preview:" + DraftFile.hashText(uri) + ":" + revision;
    }

    boolean progressKnown() {
        return status.known;
    }

    Set<String> checkedItems() {
        return status.checked;
    }

    Counts totalCounts() {
        return status.total;
    }

    Counts counts(ItemList topic) {
        return status.topics.get(topic);
    }

    void update(Set<String> checked) {
        boolean known = checked != null;
        if (!known) {
            checked = Collections.emptySet();
        }
        Map<ItemList, Counts> counts = new HashMap<>();
        List<ItemList> roots = flatItems == null ? topics : Collections.singletonList(flatItems);
        int passed = 0;
        int total = 0;
        for (ItemList topic : roots) {
            Counts count = topic.counts(checked, counts);
            passed += count.passed;
            total += count.total;
        }
        status = new Status(known, checked, counts, new Counts(passed, total));
    }

    private record Status(boolean known, Set<String> checked, Map<ItemList, Counts> topics,
                          Counts total) {}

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
        private final List<String> itemKeys;

        ItemList(String name, List<Checklist.Entry> entries, String key, List<ItemList> topics) {
            this.name = name;
            this.entries = entries;
            this.key = key;
            this.topics = topics;
            itemKeys = buildItemKeys();
        }

        Counts counts(Set<String> checked, Map<ItemList, Counts> output) {
            int passed = passedCount(checked);
            int total = entries.size();
            for (ItemList topic : topics) {
                Counts counts = topic.counts(checked, output);
                passed += counts.passed;
                total += counts.total;
            }
            Counts result = new Counts(passed, total);
            output.put(this, result);
            return result;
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
            return itemKeys;
        }

        String key() {
            return key;
        }

        private List<String> buildItemKeys() {
            List<String> keys = new ArrayList<>(entries.size());
            Map<String, Integer> occurrences = new HashMap<>();
            Map<String, String> hashes = new HashMap<>();
            for (Checklist.Entry item : entries) {
                String text = item.text();
                int occurrence = nextOccurrence(occurrences, text);
                String hash = hashes.get(text);
                if (hash == null) {
                    hash = hash(text);
                    hashes.put(text, hash);
                }
                keys.add(key + "/" + hash + "/" + occurrence);
            }
            return Collections.unmodifiableList(keys);
        }
    }
}
