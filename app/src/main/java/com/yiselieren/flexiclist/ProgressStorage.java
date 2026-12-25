package com.yiselieren.flexiclist;

import java.io.File;
import java.io.IOException;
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
