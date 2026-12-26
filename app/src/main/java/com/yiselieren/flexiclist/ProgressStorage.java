package com.yiselieren.flexiclist;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Keeps migration and recovery ordered around the atomic progress file. */
final class ProgressStorage {
    private final File file;
    private final File migrated;
    private final ProgressFile contents;

    ProgressStorage(File directory) {
        file = new File(directory, ".progress");
        migrated = new File(directory, ".progress-migrated");
        contents = new ProgressFile(file);
    }

    Map<String, Set<String>> load(Map<String, Set<String>> legacy) throws IOException {
        Map<String, Set<String>> progress;
        if (file.exists()) {
            progress = contents.read();
        } else {
            if (migrated.exists()) {
                throw new IOException("The migrated progress file is missing");
            }
            contents.write(legacy);
            progress = contents.read();
            if (!progress.equals(legacy)) {
                throw new IOException("Could not verify migrated progress");
            }
        }
        markMigrated();
        // URI-only progress cannot be assigned safely to a particular document revision.
        Map<String, Set<String>> safe = new HashMap<>();
        for (Map.Entry<String, Set<String>> entry : progress.entrySet()) {
            if (!entry.getKey().startsWith("document:")) {
                safe.put(entry.getKey(), entry.getValue());
            }
        }
        if (!safe.equals(progress)) {
            contents.write(safe);
        }
        return safe;
    }

    Map<String, Set<String>> replace(Map<String, Set<String>> current, String key,
                                     Set<String> checked) throws IOException {
        return contents.replace(current, key, checked);
    }

    Map<String, Set<String>> loadForInstallation(File stamp, String installation) throws IOException {
        if (stamp.exists()) {
            if (stamp.length() > 64) {
                throw new IOException("Invalid installation progress marker");
            }
            try (BufferedReader reader = Utils.utf8Reader(new FileInputStream(stamp))) {
                String recorded = reader.readLine();
                if (recorded == null || !recorded.matches("[0-9]+:[0-9]+")
                        || reader.read() != -1) {
                    throw new IOException("Invalid installation progress marker");
                }
                if (installation.equals(recorded)) {
                    return load(Collections.emptyMap());
                }
            }
        }
        reset(file.isDirectory());
        recordInstallation(stamp, installation);
        return Collections.emptyMap();
    }

    void recordInstallation(File stamp, String installation) throws IOException {
        Utils.writeAtomically(stamp,
                output -> output.write(installation.getBytes(StandardCharsets.US_ASCII)));
    }

    Map<String, Set<String>> prunePreviews(Map<String, Set<String>> current, PreviewRevisions.Scope scope)
            throws IOException {
        Map<String, Set<String>> updated = null;
        for (String key : current.keySet()) {
            if (scope.obsolete(key)) {
                if (updated == null) {
                    updated = new HashMap<>(current);
                }
                updated.remove(key);
            }
        }
        if (updated == null) {
            return current;
        }
        contents.write(updated);
        return updated;
    }

    void reset(boolean preserveDamagedFile) throws IOException {
        markMigrated();
        if (preserveDamagedFile && file.exists()) {
            // Keep the original bytes even if installing the replacement fails.
            File backup = File.createTempFile(".progress-recovery-", ".bin", file.getParentFile());
            if (!backup.delete() || !file.renameTo(backup)) {
                throw new IOException("Could not preserve the unreadable progress file");
            }
        }
        contents.write(Collections.emptyMap());
    }

    private void markMigrated() throws IOException {
        if (!migrated.isFile()) {
            Utils.writeAtomically(migrated, output -> {});
        }
    }
}
