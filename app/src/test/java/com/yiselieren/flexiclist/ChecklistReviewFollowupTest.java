package com.yiselieren.flexiclist;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public final class ChecklistReviewFollowupTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void staleRetainedIndexReturnsToTheCurrentChecklistsFirstUncheckedItem() {
        ItemPosition old = new ItemPosition("longer", "topic", 7);
        assertEquals(1, old.resolve("shorter", "topic", 2, 1));
        assertEquals(0, new ItemPosition("longer", "topic", 1).resolve("shorter", "topic", 2, 0));
        assertEquals(0, new ItemPosition("same", "old-topic", 1).resolve("same", "new-topic", 2, 0));
        assertEquals(1, old.resolve("longer", "topic", 2, 1));
    }

    @Test
    public void completionOnlyClosesTheTopicAndRevisionThatProducedIt() {
        ItemPosition done = new ItemPosition("old", "topic", ItemPosition.FINISHED);
        assertEquals(1, done.resolve("new", "topic", 3, 1));
        assertEquals(2, done.resolve("old", "another", 3, 2));
        assertEquals(ItemPosition.FINISHED, done.resolve("old", "topic", 3, 1));
        assertEquals(ItemPosition.FINISHED, done.resolve("new", "topic", 0, 9));
        assertEquals(2, new ItemPosition("old", "topic", 2).resolve("old", "topic", 3, 0));
    }

    @Test
    public void pausingWithMissingSourceKeepsRecoveredTextAcrossReopen() throws IOException {
        File source = temporary.newFile("source.md");
        String baseline = "# Checklist\n- Original\n";
        Files.write(source.toPath(), baseline.getBytes(StandardCharsets.UTF_8));
        DraftFile.Draft original = new DraftFile.Draft(DraftFile.revision(source), "# Draft\n- Unsaved\n");
        File file = temporary.newFile("draft");
        new DraftFile(file).write(original);
        assertTrue(source.delete());

        DraftFile reopened = new DraftFile(file);
        reopened.retain(source, "", reopened.read());
        assertEquals(original, new DraftFile(file).read());

        DraftFile.Draft updated = new DraftFile.Draft(original.revision(), "");
        reopened.retain(source, "", updated);
        assertEquals(updated, new DraftFile(file).read());
    }

    @Test
    public void undoClearsADraftOnlyWhenTheOriginalRevisionIsReadable() throws IOException {
        File source = temporary.newFile("source.md");
        String baseline = "# Checklist\n- Original\n";
        Files.write(source.toPath(), baseline.getBytes(StandardCharsets.UTF_8));
        String revision = DraftFile.revision(source);
        DraftFile draft = new DraftFile(temporary.newFile("draft"));
        draft.write(new DraftFile.Draft(revision, "Unsaved"));
        draft.retain(source, baseline, new DraftFile.Draft(revision, baseline));
        assertNull(draft.read());

        Files.write(source.toPath(), "# Checklist\n- Newer\n".getBytes(StandardCharsets.UTF_8));
        draft.retain(source, baseline, new DraftFile.Draft(revision, baseline));
        assertEquals(baseline, draft.read().text());
    }

    @Test
    public void failedStageOrInstallLeavesOldProgressOnDisk() throws IOException {
        File root = temporary.getRoot();
        ProgressStorage marks = new ProgressStorage(root);
        String key = "saved:missing.md";
        Map<String, Set<String>> initial = Map.of(key, Set.of("old-step"));
        marks.load(initial);
        File blockedParent = temporary.newFile("blocked-parent");
        byte[] replacement = "# Replacement\n\n- Test\n".getBytes(StandardCharsets.UTF_8);
        assertThrows(IOException.class,
                () -> ChecklistRestore.stage(new File(blockedParent, "journal"), replacement));
        File destination = temporary.newFolder("missing.md");
        File journal = new File(root, "restore");
        ChecklistRestore.stage(journal, replacement);
        assertThrows(IOException.class, () -> ChecklistRestore.finish(destination, journal,
                () -> marks.replace(initial, key, Set.of())));
        assertEquals(initial, new ProgressStorage(root).load(Map.of()));
        assertTrue(ChecklistRestore.pending(journal));
    }

    @Test
    public void failedResetRollsBackTheInstallationAndCanBeRetried() throws IOException {
        File root = temporary.getRoot();
        ProgressStorage marks = new ProgressStorage(root);
        String key = "saved:missing.md";
        Map<String, Set<String>> initial = Map.of(key, Set.of("old-step"));
        marks.load(initial);
        File destination = new File(root, "missing.md");
        File journal = new File(root, "restore");
        byte[] replacement = "# Replacement\n\n- Test\n".getBytes(StandardCharsets.UTF_8);
        ChecklistRestore.stage(journal, replacement);
        assertThrows(IOException.class, () -> ChecklistRestore.finish(destination, journal, () -> {
            assertTrue(destination.isFile());
            throw new IOException("Injected progress write failure");
        }));
        assertFalse(destination.exists());
        assertTrue(ChecklistRestore.pending(journal));
        assertEquals(initial, new ProgressStorage(root).load(Map.of()));

        ChecklistRestore.finish(destination, journal, () -> marks.replace(initial, key, Set.of()));
        assertFalse(ChecklistRestore.pending(journal));
        assertArrayEquals(replacement, Files.readAllBytes(destination.toPath()));
        assertTrue(new ProgressStorage(root).load(Map.of()).isEmpty());
    }

    @Test
    public void restartBetweenFileInstallAndProgressResetFinishesTheSameRevision() throws IOException {
        File root = temporary.getRoot();
        File journal = new File(root, "restore");
        File destination = new File(root, "missing.md");
        byte[] replacement = "# Replacement\n\n- Test\n".getBytes(StandardCharsets.UTF_8);
        ChecklistRestore.stage(journal, replacement);
        Files.move(new File(journal, "checklist").toPath(), destination.toPath());
        assertTrue(ChecklistRestore.pending(new File(root, "restore")));
        AtomicInteger reset = new AtomicInteger();
        ChecklistRestore.finish(destination, new File(root, "restore"), reset::incrementAndGet);
        assertEquals(1, reset.get());
        assertFalse(ChecklistRestore.pending(journal));
        assertArrayEquals(replacement, Files.readAllBytes(destination.toPath()));
    }

    @Test
    public void deletionReportsJournalCleanupFailureAndCanFinishOnRetry() throws IOException {
        File original = new File(temporary.getRoot(), "missing.md");
        File journal = temporary.newFolder("journal");
        File extra = new File(journal, "unexpected");
        assertTrue(extra.createNewFile());
        AtomicInteger cleanup = new AtomicInteger();
        assertThrows(IOException.class, () -> ChecklistDeletion.finish(original, journal,
                cleanup::incrementAndGet));
        assertTrue(journal.isDirectory());
        assertEquals(1, cleanup.get());
        assertTrue(extra.delete());
        ChecklistDeletion.finish(original, journal, cleanup::incrementAndGet);
        assertFalse(journal.exists());
    }

    @Test
    public void journalCleanupFailureBeforeDeletePreservesTheOriginalAndMetadata() throws IOException {
        File original = temporary.newFile("checklist.md");
        File journal = temporary.newFolder("journal");
        assertTrue(new File(journal, "unexpected").createNewFile());
        AtomicInteger cleanup = new AtomicInteger();
        assertThrows(IOException.class,
                () -> ChecklistDeletion.finish(original, journal, cleanup::incrementAndGet));
        assertTrue(original.isFile());
        assertEquals(0, cleanup.get());
        assertTrue(journal.isDirectory());
    }
}
