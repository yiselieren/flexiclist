package com.yiselieren.flexiclist;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Stages a replacement before committing the checkmark reset. */
final class ChecklistRestore {
    private ChecklistRestore() {}

    static void stage(File journal, byte[] markdown) throws IOException {
        File parent = journal.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create the checklist restore directory");
        }
        if (!journal.isDirectory() && !journal.mkdir()) {
            throw new IOException("Could not start restoring the checklist");
        }
        if (pending(journal)) {
            throw new IOException("A checklist restore is already pending");
        }
        File payload = payload(journal);
        Utils.writeAtomically(payload, output -> output.write(markdown));
        String revision = DraftFile.revision(payload);
        Utils.writeAtomically(marker(journal),
                output -> output.write(revision.getBytes(StandardCharsets.US_ASCII)));
    }

    static boolean pending(File journal) {
        return marker(journal).exists() || payload(journal).exists();
    }

    static void finish(File destination, File journal, Reset reset) throws IOException {
        File marker = marker(journal);
        File staged = payload(journal);
        if (!marker.exists()) {
            // An interrupted stage has not installed the replacement or touched progress.
            delete(staged);
            journal.delete();
            return;
        }

        String revision = readRevision(marker);
        if (staged.exists()) {
            if (destination.exists() || !DraftFile.matches(staged, revision)
                    || !staged.renameTo(destination)) {
                throw new IOException("Could not install the staged checklist");
            }
        } else if (destination.length() > ChecklistDownload.MAX_BYTES
                || !DraftFile.matches(destination, revision)) {
            throw new IOException("The staged checklist revision is unavailable");
        }

        try {
            reset.run();
        } catch (IOException | SecurityException failure) {
            if (!destination.renameTo(staged)) {
                failure.addSuppressed(new IOException("The replacement remains staged for recovery"));
            }
            throw failure;
        }
        delete(marker);
        journal.delete();
    }

    private static String readRevision(File marker) throws IOException {
        if (marker.length() < 1 || marker.length() > 64) {
            throw new IOException("Invalid checklist restore revision");
        }
        try (BufferedReader reader = Utils.utf8Reader(new FileInputStream(marker))) {
            String revision = reader.readLine();
            if (revision == null || !revision.matches("[0-9a-f]{1,64}") || reader.read() != -1) {
                throw new IOException("Invalid checklist restore revision");
            }
            return revision;
        }
    }

    private static void delete(File file) throws IOException {
        if (!file.delete() && file.exists()) {
            throw new IOException("Could not remove the checklist restore record");
        }
    }

    private static File marker(File journal) {
        return new File(journal, "revision");
    }

    private static File payload(File journal) {
        return new File(journal, "checklist");
    }

    interface Reset {
        void run() throws IOException;
    }
}
