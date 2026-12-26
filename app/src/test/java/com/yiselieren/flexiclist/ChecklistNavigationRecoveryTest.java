package com.yiselieren.flexiclist;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public final class ChecklistNavigationRecoveryTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void uniqueTopicIsRemappedAfterReordering() {
        ChecklistProgress.ItemList a = topic("A", "a", true, topic("Child", "a/child", true));
        ChecklistProgress.ItemList b = topic("B", "b", true);
        var selected = ChecklistProgress.selectTopic(List.of(b, a), "new",
                new int[]{0, 0}, "old", "a/child", true);
        assertEquals("Child", selected.topic().name);
        assertArrayEquals(new int[]{1, 0}, selected.path());
        assertNull(ChecklistProgress.selectTopic(List.of(b, a), "same", new int[]{0},
                "same", "a", true));
    }

    @Test
    public void removedOrAmbiguousTopicCannotReuseAnOldPath() {
        var remaining = topic("B", "b", true);
        assertNull(ChecklistProgress.selectTopic(List.of(remaining), "new", new int[]{0},
                "old", "a/1", true));
        var first = topic("A", "a/1", false);
        var second = topic("A", "a/2", false);
        assertNull(ChecklistProgress.selectTopic(List.of(first, second), "new", new int[]{0},
                "old", "a/1", true));
        var formerlyDuplicated = topic("A", "a/1", true);
        assertNull(ChecklistProgress.selectTopic(List.of(formerlyDuplicated), "new", new int[]{0},
                "old", "a/1", false));
        assertEquals(first, ChecklistProgress.selectTopic(List.of(first, second), "same",
                new int[]{0}, "same", "a/1", false).topic());
    }

    @Test
    public void checkmarksResetOnAChangedInstallationAndSurviveOrdinaryRestart() throws IOException {
        File root = temporary.getRoot();
        File stamp = new File(temporary.newFolder("private"), "stamp");
        ProgressStorage progress = new ProgressStorage(root);
        String key = "saved:checklist.md";
        progress.load(Map.of(key, Set.of("before-upgrade")));
        Map<String, Set<String>> fresh = progress.loadForInstallation(stamp, "7:100");
        assertTrue(fresh.isEmpty());
        progress.replace(fresh, key, Set.of("saved"));
        assertEquals(Set.of("saved"), new ProgressStorage(root).loadForInstallation(stamp, "7:100").get(key));
        assertTrue(new ProgressStorage(root).loadForInstallation(stamp, "7:200").isEmpty());
        assertTrue(new ProgressStorage(root).loadForInstallation(stamp, "7:200").isEmpty());
    }

    @Test
    public void malformedInstallationStampDoesNotSilentlyClearProgress() throws IOException {
        File stamp = temporary.newFile("stamp");
        Files.write(stamp.toPath(), "damaged".getBytes(StandardCharsets.UTF_8));
        ProgressStorage progress = new ProgressStorage(temporary.getRoot());
        Map<String, Set<String>> before = Map.of("saved:checklist.md", Set.of("checked"));
        progress.load(before);
        assertThrows(IOException.class, () -> progress.loadForInstallation(stamp, "7:100"));
        assertEquals(before, progress.load(Map.of()));
    }

    @Test
    public void retryAfterAFailedInstallationMarkerWriteKeepsNewCheckmarksOnReload() throws IOException {
        File root = temporary.getRoot();
        File stamp = temporary.newFolder("blocked-stamp");
        ProgressStorage progress = new ProgressStorage(root);
        assertThrows(IOException.class, () -> progress.resetForInstallation(stamp, "7:100"));
        assertThrows(IOException.class, () -> progress.loadForInstallation(stamp, "7:100"));

        assertTrue(stamp.delete());
        Map<String, Set<String>> empty = progress.resetForInstallation(stamp, "7:100");
        String key = "saved:checklist.md";
        progress.replace(empty, key, Set.of("checked-after-retry"));
        assertEquals(Set.of("checked-after-retry"),
                new ProgressStorage(root).loadForInstallation(stamp, "7:100").get(key));
    }

    @Test
    public void upgradeArchivesUnreadableProgressBeforeStartingFresh() throws IOException {
        File root = temporary.getRoot();
        File stamp = new File(temporary.newFolder("private"), "stamp");
        ProgressStorage progress = new ProgressStorage(root);
        progress.loadForInstallation(stamp, "7:100");
        byte[] truncated = {0, 0, 0, 1, 0, 0, 0};
        Files.write(new File(root, ".progress").toPath(), truncated);
        assertTrue(progress.loadForInstallation(stamp, "7:200").isEmpty());
        File[] backups = root.listFiles((dir, name) -> name.startsWith(".progress-recovery-"));
        assertEquals(1, backups.length);
        assertArrayEquals(truncated, Files.readAllBytes(backups[0].toPath()));
        assertTrue(new ProgressStorage(root).loadForInstallation(stamp, "7:200").isEmpty());
    }

    @Test
    public void previewPruningKeepsOpenRevisionsAndTheLatestRevisionAfterClose() throws IOException {
        PreviewRevisions revisions = new PreviewRevisions();
        String original = ChecklistProgress.documentKey("content://a", "original");
        String changed = ChecklistProgress.documentKey("content://a", "changed");
        String unused = ChecklistProgress.documentKey("content://a", "obsolete");
        String other = ChecklistProgress.documentKey("content://b", "retained");
        String saved = "saved:checklist.md";
        Map<String, Set<String>> marks = new HashMap<>(Map.of(original, Set.of("a"),
                changed, Set.of("b"), unused, Set.of("c"), other, Set.of("d"), saved, Set.of("e")));
        File first = temporary.newFile("first");
        File second = temporary.newFile("second");
        revisions.open(first, original);
        revisions.open(second, changed).prune(marks);
        assertEquals(Set.of(original, changed, other, saved), marks.keySet());
        assertNull(revisions.open(first, original));
        revisions.close(second).prune(marks);
        assertEquals(Set.of(original, changed, other, saved), marks.keySet());
        revisions.close(first).prune(marks);
        assertEquals(Set.of(changed, other, saved), marks.keySet());
    }

    @Test
    public void damagedRestoreCancellationPreservesTheStagedAndIndependentFiles() throws IOException {
        File journal = new File(temporary.getRoot(), "journal");
        File destination = new File(temporary.getRoot(), "saved.md");
        byte[] staged = "# Replacement\n".getBytes(StandardCharsets.UTF_8);
        byte[] independent = "# Independent change\n".getBytes(StandardCharsets.UTF_8);
        ChecklistRestore.stage(journal, staged);
        Files.write(new File(journal, "revision").toPath(), new byte[0]);
        Files.write(destination.toPath(), independent);
        AtomicInteger resets = new AtomicInteger();
        assertThrows(ChecklistRestore.DamagedRestoreException.class,
                () -> ChecklistRestore.finish(destination, journal, resets::incrementAndGet));
        assertThrows(IOException.class, () -> ChecklistRestore.cancel(destination, journal, file -> {
            if (file.equals(destination)) {
                throw new IOException("Recovery copy is temporarily blocked");
            }
            Files.move(file.toPath(), new File(temporary.getRoot(), "staged-copy.md").toPath());
        }));
        assertTrue(ChecklistRestore.cancelling(journal));
        assertArrayEquals(independent, Files.readAllBytes(destination.toPath()));
        ChecklistRestore.cancel(destination, journal,
                file -> Files.move(file.toPath(), new File(temporary.getRoot(), "destination-copy.md").toPath()));
        assertFalse(ChecklistRestore.pending(journal));
        assertArrayEquals(staged, Files.readAllBytes(new File(temporary.getRoot(), "staged-copy.md").toPath()));
        assertArrayEquals(independent,
                Files.readAllBytes(new File(temporary.getRoot(), "destination-copy.md").toPath()));
        assertEquals(0, resets.get());
    }

    @Test
    public void missingRestorePayloadCanBeCanceledWithoutTouchingProgress() throws IOException {
        File journal = new File(temporary.getRoot(), "journal");
        File destination = new File(temporary.getRoot(), "saved.md");
        ChecklistRestore.stage(journal, "# Replacement\n".getBytes(StandardCharsets.UTF_8));
        assertTrue(new File(journal, "checklist").delete());
        assertThrows(ChecklistRestore.DamagedRestoreException.class,
                () -> ChecklistRestore.finish(destination, journal, () -> {
                    throw new AssertionError("Reset before verifying the replacement");
                }));
        ChecklistRestore.cancel(destination, journal, file -> {
            throw new AssertionError("No recovery files exist");
        });
        assertFalse(ChecklistRestore.pending(journal));
    }

    @Test
    public void changedDestinationAfterAnInterruptedRestoreIsKeptAsARecoveryCopy() throws IOException {
        File root = temporary.getRoot();
        File journal = new File(root, "journal");
        File destination = new File(root, "saved.md");
        ChecklistRestore.stage(journal, "# Replacement\n".getBytes(StandardCharsets.UTF_8));
        Files.move(new File(journal, "checklist").toPath(), destination.toPath());
        byte[] independent = "# Independent edit\n".getBytes(StandardCharsets.UTF_8);
        Files.write(destination.toPath(), independent);

        assertThrows(ChecklistRestore.DamagedRestoreException.class,
                () -> ChecklistRestore.finish(destination, journal, () -> {
                    throw new AssertionError("An independently changed destination must not reset progress");
                }));
        File recovered = new File(root, "recovered.md");
        ChecklistRestore.cancel(destination, journal, file -> Files.move(file.toPath(), recovered.toPath()));
        assertFalse(ChecklistRestore.pending(journal));
        assertFalse(destination.exists());
        assertArrayEquals(independent, Files.readAllBytes(recovered.toPath()));
    }

    @Test
    public void backSwipeWorksInBothDirectionsAndLeavesVerticalGesturesAlone() {
        BackSwipe swipe = new BackSwipe(8, 64);
        swipe.start(100, 100, false);
        swipe.move(125, 103);
        assertTrue(swipe.claimed());
        assertFalse(swipe.finishes(155, 108));
        assertTrue(swipe.finishes(180, 110));
        swipe.start(100, 100, true);
        swipe.move(76, 105);
        assertTrue(swipe.claimed());
        assertTrue(swipe.finishes(20, 112));
        swipe.start(100, 100, false);
        swipe.move(102, 125);
        swipe.move(192, 126);
        assertFalse(swipe.claimed());
        assertFalse(swipe.finishes(192, 126));
        assertTrue(swipe.dragged());
    }

    @Test
    public void canceledOrOppositeSwipeDoesNotNavigate() {
        BackSwipe swipe = new BackSwipe(8, 64);
        swipe.start(100, 100, false);
        swipe.move(72, 100);
        assertFalse(swipe.claimed());
        assertFalse(swipe.finishes(0, 104));
        swipe.start(100, 100, false);
        swipe.move(140, 100);
        swipe.cancel();
        assertTrue(swipe.claimed());
        assertFalse(swipe.finishes(194, 100));
    }

    private static ChecklistProgress.ItemList topic(String name, String key, boolean unique,
                                                   ChecklistProgress.ItemList... children) {
        return new ChecklistProgress.ItemList(name, List.of(), key, List.of(children), unique);
    }
}
