package com.yiselieren.flexiclist;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** Keeps the latest revision of each preview source and any older revisions still open. */
final class PreviewRevisions {
    private final Map<File, String> active = new HashMap<>();
    private final Map<String, String> newest = new HashMap<>();

    Scope open(File file, String key) {
        if (key.equals(active.put(file, key))) {
            return null;
        }
        String source = sourcePrefix(key);
        newest.put(source, key);
        return scope(source);
    }

    Scope close(File file) {
        String key = active.remove(file);
        if (key == null) {
            return null;
        }
        String source = sourcePrefix(key);
        Scope scope = scope(source);
        for (String value : active.values()) {
            if (value.startsWith(source)) {
                return scope;
            }
        }
        newest.remove(source);
        return scope;
    }

    private Scope scope(String source) {
        Set<String> keep = new HashSet<>();
        keep.add(newest.get(source));
        for (String key : active.values()) {
            if (key.startsWith(source)) {
                keep.add(key);
            }
        }
        return new Scope(source, keep);
    }

    private static String sourcePrefix(String key) {
        return key.substring(0, key.lastIndexOf(':') + 1);
    }

    record Scope(String source, Set<String> keep) {
        void prune(Map<String, Set<String>> progress) {
            Iterator<String> keys = progress.keySet().iterator();
            while (keys.hasNext()) {
                String key = keys.next();
                if (key.startsWith(source) && !keep.contains(key)) {
                    keys.remove();
                }
            }
        }
    }
}
