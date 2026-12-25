package com.yiselieren.flexiclist;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Keeps drafts on this device and associates new drafts with their checklist. */
final class DraftStore {
    private static final long RETENTION_MS = TimeUnit.DAYS.toMillis(7);
    private final File originalDirectory;
    private final File directory;
    private final File legacyDirectory;
    private final Set<File> active = new HashSet<>();

    DraftStore(File files, File noBackup) {
        originalDirectory = new File(files, ".drafts");
        directory = new File(noBackup, ".drafts");
        legacyDirectory = new File(directory, ".legacy");
    }

    DraftFile open(String filename, String id) throws IOException {
        migrateLegacy();
        File destination = new File(checklistDirectory(filename), id);
        File legacy = new File(legacyDirectory, id);
        if (!destination.exists() && legacy.isFile()) {
            ensureDirectory(destination.getParentFile());
            if (!legacy.renameTo(destination)) {
                throw new IOException("Could not move the recovered draft");
            }
        }
        active.add(destination);
        return new DraftFile(destination);
    }

    void close(String filename, String id) {
        active.remove(new File(checklistDirectory(filename), id));
    }

    void discardFor(String filename) throws IOException {
        File folder = checklistDirectory(filename);
        if (!folder.exists()) {
            return;
        }
        File[] drafts = folder.listFiles();
        if (drafts == null) {
            throw new IOException("Could not list the checklist's drafts");
        }
        for (File draft : drafts) {
            if (!draft.delete() && draft.exists()) {
                throw new IOException("Could not remove a checklist draft");
            }
        }
        folder.delete();
    }

    void prune(long now) throws IOException {
        migrateLegacy();
        File[] folders = directory.listFiles();
        if (folders == null) {
            if (directory.exists()) {
                throw new IOException("Could not list the draft directory");
            }
            return;
        }
        boolean failed = false;
        for (File folder : folders) {
            if (!folder.isDirectory()) {
                continue;
            }
            File[] drafts = folder.listFiles();
            if (drafts == null) {
                failed = true;
                continue;
            }
            for (File draft : drafts) {
                if (draft.isFile() && !active.contains(draft)
                        && draft.lastModified() < now - RETENTION_MS
                        && !draft.delete() && draft.exists()) {
                    failed = true;
                }
            }
            folder.delete();
        }
        if (failed) {
            throw new IOException("Could not remove some expired checklist drafts");
        }
    }

    private File checklistDirectory(String filename) {
        return new File(directory, DraftFile.hashText(filename));
    }

    private void migrateLegacy() throws IOException {
        if (!originalDirectory.isDirectory()) {
            return;
        }
        ensureDirectory(directory);
        if (!legacyDirectory.exists() && originalDirectory.renameTo(legacyDirectory)) {
            return;
        }
        ensureDirectory(legacyDirectory);
        File[] drafts = originalDirectory.listFiles();
        if (drafts == null) {
            throw new IOException("Could not list old checklist drafts");
        }
        for (File draft : drafts) {
            File target = new File(legacyDirectory, draft.getName());
            if (draft.isFile() && !target.exists() && !draft.renameTo(target)) {
                throw new IOException("Could not move an old checklist draft");
            }
        }
        originalDirectory.delete();
    }

    private static void ensureDirectory(File folder) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("Could not create the draft directory");
        }
    }
}
