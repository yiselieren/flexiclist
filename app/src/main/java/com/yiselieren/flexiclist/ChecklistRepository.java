package com.yiselieren.flexiclist;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Serializes private checklist and progress updates. Provider I/O uses separate workers. */
final class ChecklistRepository {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final Context context;
    private final Map<File, Cached> cache = new HashMap<>();
    private final ProgressFile progressFile;
    private final File storedProgress;
    private Map<String, Set<String>> savedProgress;

    ChecklistRepository(Context context) {
        this.context = context;
        storedProgress = new File(context.getFilesDir(), ".progress");
        progressFile = new ProgressFile(storedProgress);
    }

    static ChecklistRepository get(Context context) {
        return ((FlexiCListApplication) context.getApplicationContext()).checklists();
    }

    static void execute(Runnable task) {
        WORKER.execute(task);
    }

    static <T> void run(Job<T> job, Result<T> result) {
        execute(() -> {
            try {
                T value = job.read();
                MAIN.post(() -> result.complete(value, null));
            } catch (IOException | SecurityException e) {
                MAIN.post(() -> result.complete(null, e));
            }
        });
    }

    record Row(ChecklistProgress progress, IOException error) {}

    private record Cached(long length, long modified, String key, ChecklistProgress progress) {}

    ChecklistProgress open(File file, Uri uri) throws IOException {
        if (!file.isFile() || !file.canRead()) {
            throw new FileNotFoundException(file.getName());
        }
        long length = file.length();
        long modified = file.lastModified();
        String key = ChecklistProgress.key(file, uri);
        Cached previous = cache.get(file);
        if (previous != null && previous.length == length && previous.modified == modified
                && previous.key.equals(key)) {
            return previous.progress;
        }
        ChecklistProgress progress = new ChecklistProgress(Utils.readChecklist(file), checked(key));
        cache.put(file, new Cached(length, modified, key, progress));
        return progress;
    }

    Map<String, Row> library() throws IOException {
        File[] files = context.getFilesDir().listFiles();
        if (files == null) {
            throw new IOException("Could not list saved checklists");
        }
        List<String> order = ChecklistOrder.load(context);
        Set<String> known = new HashSet<>(order);
        Map<String, Row> rows = new LinkedHashMap<>();
        for (String filename : order) {
            rows.put(filename, libraryRow(filename));
        }
        for (File file : files) {
            String name = file.getName();
            if (file.isFile() && !known.contains(name)
                    && (ChecklistDirectory.isChecklistFile(name) || Utils.hasChecklistHeader(file))) {
                rows.put(name, libraryRow(name));
            }
        }
        if (rows.size() != order.size()) {
            ChecklistOrder.save(context, new ArrayList<>(rows.keySet()));
        }
        return rows;
    }

    private Row libraryRow(String filename) {
        try {
            return new Row(open(savedFile(filename), null), null);
        } catch (IOException e) {
            return new Row(null, e);
        }
    }

    File savedFile(String filename) {
        return new File(context.getFilesDir(), filename);
    }

    void removePreview(File file) {
        cache.remove(file);
        file.delete();
    }

    void save(File file, Checklist checklist) throws IOException {
        Utils.saveChecklist(file, checklist);
        cache.remove(file);
    }

    boolean hasProgress(File file) throws IOException {
        return !checked(ChecklistProgress.key(file, null)).isEmpty();
    }

    void setChecked(File file, Uri uri, ChecklistProgress expected, String itemKey, boolean checked)
            throws IOException {
        verifyCurrent(file, uri, expected);
        String key = ChecklistProgress.key(file, uri);
        Set<String> current = checked(key);
        if (current.contains(itemKey) == checked) {
            return;
        }
        Set<String> updated = new HashSet<>(current);
        if (checked) {
            updated.add(itemKey);
        } else {
            updated.remove(itemKey);
        }
        writeProgress(key, Collections.unmodifiableSet(updated));
    }

    void reset(File file, Uri uri, ChecklistProgress expected) throws IOException {
        if (expected != null) {
            verifyCurrent(file, uri, expected);
        }
        String key = ChecklistProgress.key(file, uri);
        if (!checked(key).isEmpty()) {
            writeProgress(key, Collections.emptySet());
        }
    }

    private void verifyCurrent(File file, Uri uri, ChecklistProgress expected) throws IOException {
        if (open(file, uri) != expected) {
            throw new ChangedException();
        }
    }

    void resetAll() throws IOException {
        Map<String, Set<String>> empty = new HashMap<>();
        progressFile.write(empty);
        savedProgress = empty;
        for (Cached cached : cache.values()) {
            cached.progress.update(Collections.emptySet());
        }
    }

    void delete(String filename) throws IOException {
        File file = savedFile(filename);
        reset(file, null, null);
        if (!file.delete() && file.exists()) {
            throw new IOException("Could not delete the checklist");
        }
        cache.remove(file);
        List<String> order = ChecklistOrder.load(context);
        order.remove(filename);
        ChecklistOrder.save(context, order);
        EmergencyChecklists.set(context, filename, false);
    }

    private Set<String> checked(String key) throws IOException {
        Set<String> value = progress().get(key);
        return value == null ? Collections.emptySet() : value;
    }

    private Map<String, Set<String>> progress() throws IOException {
        if (savedProgress == null) {
            if (storedProgress.exists()) {
                savedProgress = progressFile.read();
            } else {
                Map<String, Set<String>> legacy = new HashMap<>();
                for (Map.Entry<String, ?> entry : context
                        .getSharedPreferences("checklist_progress", Context.MODE_PRIVATE)
                        .getAll().entrySet()) {
                    if (entry.getValue() instanceof Set<?> set) {
                        Set<String> keys = new HashSet<>();
                        for (Object value : set) {
                            if (value instanceof String key) {
                                keys.add(key);
                            }
                        }
                        legacy.put(entry.getKey(), Collections.unmodifiableSet(keys));
                    }
                }
                savedProgress = legacy;
            }
        }
        return savedProgress;
    }

    private void writeProgress(String key, Set<String> checked) throws IOException {
        savedProgress = progressFile.replace(progress(), key, checked);
        for (Cached cached : cache.values()) {
            if (cached.key.equals(key)) {
                cached.progress.update(checked);
            }
        }
    }

    static final class ChangedException extends IOException {}

    interface Job<T> {
        T read() throws IOException;
    }

    interface Result<T> {
        void complete(T value, Exception error);
    }
}
