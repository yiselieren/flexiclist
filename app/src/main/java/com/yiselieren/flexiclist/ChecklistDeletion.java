package com.yiselieren.flexiclist;

import java.io.File;
import java.io.IOException;

final class ChecklistDeletion {
    private ChecklistDeletion() {}

    static void stage(File original, File journal) throws IOException {
        File directory = journal.getParentFile();
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("Could not create the checklist deletion directory");
        }
        if (!journal.mkdir()) {
            throw new IOException("Could not record the checklist deletion");
        }
        if (original.exists() && (!original.isFile() || !original.renameTo(payload(journal)))) {
            journal.delete();
            throw new IOException("Could not move the checklist for deletion");
        }
    }

    static void finish(File original, File journal, Cleanup cleanup) throws IOException {
        if (!journal.isDirectory()) {
            throw new IOException("The checklist deletion record could not be read");
        }
        File staged = payload(journal);
        if (original.exists()) {
            if (staged.exists()) {
                throw new IOException("A different checklist now uses the staged filename");
            }
            // A crash before the move leaves an empty journal and the original intact.
            removeJournal(journal);
            return;
        }
        if (staged.exists() && (!staged.isFile() || !staged.delete())) {
            throw new IOException("Could not remove the staged checklist");
        }
        // The journal survives if metadata cleanup fails or the process is killed.
        cleanup.run();
        removeJournal(journal);
    }

    private static void removeJournal(File journal) throws IOException {
        if (!journal.delete() && journal.exists()) {
            throw new IOException("Could not remove the checklist deletion record");
        }
    }

    private static File payload(File journal) {
        return new File(journal, "checklist");
    }

    interface Cleanup {
        void run() throws IOException;
    }
}
