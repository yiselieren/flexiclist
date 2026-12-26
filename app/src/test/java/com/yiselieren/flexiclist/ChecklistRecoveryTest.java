package com.yiselieren.flexiclist;

import android.content.SharedPreferences;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public final class ChecklistRecoveryTest {
    @Rule public TemporaryFolder directory = new TemporaryFolder();

    @Test
    public void externalRevisionsKeepUnchangedProgressAndSeparateDuplicateTopicEdits() throws IOException {
        File preview = directory.newFile("preview.md");
        String uri = "content://provider/document";
        String first = "# Test\n## A\n- Check\n- One\n## A\n- Check\n- Two\n";
        write(preview, first);
        String original = ChecklistProgress.documentKey(uri, Utils.loadChecklist(preview).revision());
        String same = ChecklistProgress.documentKey(uri, Utils.loadChecklist(preview).revision());
        assertEquals(original, same);
        write(preview, "# Test\n## A\n- Check\n- Two\n");
        String removed = ChecklistProgress.documentKey(uri, Utils.loadChecklist(preview).revision());
        assertNotEquals(original, removed);
        write(preview, "# Test\n## A\n- Check\n- Two\n## A\n- Check\n- One\n");
        String reordered = ChecklistProgress.documentKey(uri, Utils.loadChecklist(preview).revision());
        assertNotEquals(original, reordered);

        Map<String, Set<String>> session = Map.of(original, Set.of("old-occurrence"));
        assertEquals(Set.of("old-occurrence"), session.get(same));
        assertFalse(session.containsKey(removed));
        assertFalse(session.containsKey(reordered));
        assertNotEquals(reordered, ChecklistProgress.documentKey("content://other/document",
                Utils.loadChecklist(preview).revision()));
    }

    @Test
    public void oldPreviewCheckmarksAreRemovedFromSavedProgress() throws IOException {
        String original = ChecklistProgress.documentKey("content://provider/document", "older");
        String changed = ChecklistProgress.documentKey("content://provider/document", "newer");
        File root = directory.getRoot();
        Map<String, Set<String>> saved = Map.of("saved:library.md", Set.of("keep"));
        new ProgressFile(new File(root, ".progress")).write(Map.of(
                original, Set.of("old"), changed, Set.of("new"), "saved:library.md", Set.of("keep")));
        ProgressStorage progress = new ProgressStorage(root);
        assertEquals(saved, progress.load(Map.of()));
        assertEquals(saved, new ProgressFile(new File(root, ".progress")).read());
    }

    @Test
    public void recoveryFilenamesFitTheByteLimitEvenAfterSuffixing() throws IOException {
        String original = "בדיקה".repeat(24) + "א".repeat(4) + ".md";
        String recovery = "Recovered " + original;
        File first = Utils.uniqueImportFile(directory.getRoot(), recovery, Set.of());
        assertTrue(first.getName().startsWith("Recovered "));
        assertTrue(first.getName().getBytes(StandardCharsets.UTF_8).length <= 255);
        assertTrue(first.createNewFile());
        File second = Utils.uniqueImportFile(directory.getRoot(), recovery, Set.of());
        assertTrue(second.getName().endsWith(" (2).md"));
        assertTrue(second.getName().getBytes(StandardCharsets.UTF_8).length <= 255);

        String emoji = "Recovered " + "🛩".repeat(90) + ".md";
        File firstEmoji = Utils.uniqueImportFile(directory.getRoot(), emoji, Set.of());
        File secondEmoji = Utils.uniqueImportFile(directory.getRoot(), emoji, Set.of(firstEmoji.getName()));
        assertTrue(secondEmoji.getName().endsWith(" (2).md"));
        assertTrue(secondEmoji.getName().getBytes(StandardCharsets.UTF_8).length <= 255);
        assertTrue(StandardCharsets.UTF_8.newEncoder().canEncode(secondEmoji.getName()));
    }

    @Test
    public void importAllocatesAroundMissingAndPresentLibraryNames() throws IOException {
        directory.newFile("C172 (2).md");
        File chosen = Utils.uniqueImportFile(directory.getRoot(), "C172.md",
                Set.of("C172.md", "C172 (3).md"));
        assertEquals("C172 (4).md", chosen.getName());
    }

    @Test
    public void truncatedProgressIsPreservedWhenStartingFresh() throws IOException {
        File file = directory.newFile(".progress");
        byte[] damaged = {0, 0, 0, 1, 0, 0, 0};
        Files.write(file.toPath(), damaged);
        ProgressStorage storage = new ProgressStorage(directory.getRoot());
        assertThrows(IOException.class, () -> storage.load(Map.of()));
        assertArrayEquals(damaged, Files.readAllBytes(file.toPath()));

        storage.reset(true);
        File[] archives = directory.getRoot().listFiles(
                (dir, name) -> name.startsWith(".progress-recovery-"));
        assertEquals(1, archives.length);
        assertArrayEquals(damaged, Files.readAllBytes(archives[0].toPath()));
        assertTrue(new ProgressStorage(directory.getRoot()).load(Map.of()).isEmpty());
    }

    @Test
    public void unsupportedAndUnreadableProgressDoNotLoadLegacyMarks() throws IOException {
        File root = directory.getRoot();
        File file = directory.newFile(".progress");
        Files.write(file.toPath(), new byte[]{0, 0, 0, 2, 0, 0, 0, 0});
        Map<String, Set<String>> legacy = Map.of("saved:A.md", Set.of("old-step"));
        ProgressStorage storage = new ProgressStorage(root);
        assertThrows(IOException.class, () -> storage.load(legacy));
        assertTrue(file.delete());
        assertTrue(file.mkdir());
        assertThrows(IOException.class, () -> storage.load(legacy));
        storage.reset(true);
        assertTrue(new ProgressStorage(root).load(legacy).isEmpty());
    }

    @Test
    public void legacyProgressMigratesOnceAndNeverRestoresUriOnlyMarks() throws IOException {
        File root = directory.getRoot();
        Map<String, Set<String>> legacy = Map.of(
                "saved:A.md", Set.of("keep"), "document:uri-only", Set.of("ambiguous"));
        ProgressStorage storage = new ProgressStorage(root);
        assertEquals(Map.of("saved:A.md", Set.of("keep")), storage.load(legacy));
        assertEquals(Map.of("saved:A.md", Set.of("keep")), new ProgressFile(new File(root, ".progress")).read());
        storage.reset(false);
        assertTrue(new ProgressStorage(root).load(legacy).isEmpty());
        assertTrue(new File(root, ".progress").delete());
        assertThrows(IOException.class, () -> new ProgressStorage(root).load(legacy));
    }

    @Test
    public void failedMovesAndUnlinksLeaveProgressUntouched() throws IOException {
        File original = directory.newFolder("not-a-checklist");
        File journal = new File(directory.getRoot(), "deleting");
        assertThrows(IOException.class, () -> ChecklistDeletion.stage(original, journal));
        assertTrue(original.isDirectory());
        assertFalse(journal.exists());

        File checklist = directory.newFile("checklist.md");
        write(checklist, "# Checklist\n- Step\n");
        ChecklistDeletion.stage(checklist, journal);
        File staged = new File(journal, "checklist");
        assertTrue(staged.delete());
        assertTrue(staged.mkdir());
        AtomicInteger cleaned = new AtomicInteger();
        assertThrows(IOException.class, () -> ChecklistDeletion.finish(checklist, journal, cleaned::incrementAndGet));
        assertEquals(0, cleaned.get());
        assertTrue(journal.isDirectory());
    }

    @Test
    public void interruptedDeletionCanFinishAfterRestart() throws IOException {
        File original = directory.newFile("checklist.md");
        File journal = new File(directory.getRoot(), "pending");
        ChecklistDeletion.stage(original, journal);
        assertThrows(IOException.class, () -> ChecklistDeletion.finish(original, journal, () -> {
            throw new IOException("Metadata is temporarily unavailable");
        }));
        assertFalse(original.exists());
        assertTrue(journal.isDirectory());
        File reopenedJournal = new File(directory.getRoot(), "pending");
        AtomicInteger cleaned = new AtomicInteger();
        ChecklistDeletion.finish(original, reopenedJournal, cleaned::incrementAndGet);
        assertEquals(1, cleaned.get());
        assertFalse(reopenedJournal.exists());

        File untouched = directory.newFile("untouched.md");
        assertTrue(reopenedJournal.mkdir());
        ChecklistDeletion.finish(untouched, reopenedJournal, cleaned::incrementAndGet);
        assertTrue(untouched.isFile());
        assertEquals(1, cleaned.get());
    }

    @Test
    public void canonicalSizeIsCheckedBeforeAcceptingAnImportOrSave() throws IOException {
        int bytes = ChecklistDownload.MAX_BYTES;
        String prefix = "# Test\n- ";
        String source = prefix + "x".repeat(bytes - prefix.length() - 1) + "\n";
        assertEquals(bytes, source.getBytes(StandardCharsets.UTF_8).length);
        Checklist parsed = Checklist.readMarkdown(reader(source));
        assertThrows(ChecklistDownload.SizeLimitException.class, () -> Utils.readImport(reader(source)));
        File original = directory.newFile("saved.md");
        write(original, "# Original\n");
        assertThrows(ChecklistDownload.SizeLimitException.class, () -> Utils.saveChecklist(original, parsed));
        assertEquals("# Original\n", Utils.readChecklist(original).toMarkdown());
    }

    @Test
    public void nestedMultibyteMarkdownRoundTripsAtTheCanonicalLimit() throws IOException {
        String prefix = "# בדיקה\n\n## מידע\n\n### תת נושא\n\n- é";
        int room = ChecklistDownload.MAX_BYTES - prefix.getBytes(StandardCharsets.UTF_8).length - 1;
        String text = prefix + "ב".repeat(room / 2) + "x".repeat(room % 2) + "\n";
        Checklist imported = Utils.readImport(reader(text));
        File stored = directory.newFile("saved.md");
        File export = directory.newFile("export.md");
        Utils.saveChecklist(stored, imported);
        Utils.exportChecklist(stored, export);
        assertEquals(ChecklistDownload.MAX_BYTES, export.length());
        try (BufferedReader input = Files.newBufferedReader(export.toPath())) {
            assertEquals(text, Utils.readImport(input).toMarkdown());
        }
    }

    @Test
    public void savedParsingBoundsTopicAndItemCounts() {
        String topics = "# Test\n" + "## Topic\n".repeat(Checklist.MAX_TOPICS + 1);
        assertThrows(Checklist.TopicLimitException.class,
                () -> Checklist.readSaved(reader(topics), "Old"));
        String items = "***** Old *****\n   Topic\n" + "Step\n".repeat(Checklist.MAX_ITEMS + 1);
        assertThrows(Checklist.ItemLimitException.class,
                () -> Checklist.readSaved(reader(items), "Old"));
    }

    @Test
    public void damagedPreferenceTypesRecoverPerValue() {
        SharedPreferences damaged = (SharedPreferences) Proxy.newProxyInstance(
                SharedPreferences.class.getClassLoader(), new Class<?>[]{SharedPreferences.class},
                (proxy, method, arguments) -> {
                    if ("working_color".equals(arguments[0])) {
                        return 0xFF123456;
                    }
                    if ("transparent_color".equals(arguments[0])) {
                        return 0x40123456;
                    }
                    throw new ClassCastException("Incorrect value type");
                });
        assertEquals("DAY", PreferenceValues.string(damaged, "theme", "DAY"));
        assertEquals(0, PreferenceValues.integer(damaged, "font", 0));
        assertTrue(PreferenceValues.bool(damaged, "counts", true));
        assertEquals(0xFF123456, PreferenceValues.opaqueColor(damaged, "working_color", 0xFF000000));
        assertEquals(0xFF000000, PreferenceValues.opaqueColor(damaged, "transparent_color", 0xFF000000));
        assertEquals(Set.of("name"), PreferenceValues.strings(Set.of("name", 3)));
    }

    @Test
    public void draftsMigrateAndExpiryRespectsActiveSessions() throws IOException {
        File files = directory.newFolder("files");
        File noBackup = directory.newFolder("no-backup");
        File old = new File(files, ".drafts/session");
        DraftFile.Draft draft = new DraftFile.Draft("original", "Large unsaved text");
        new DraftFile(old).write(draft);

        DraftStore store = new DraftStore(files, noBackup);
        DraftFile restored = store.open("aircraft.md", "session");
        assertEquals(draft, restored.read());
        assertFalse(old.exists());
        long later = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(8);
        store.prune(later);
        assertEquals(draft, restored.read());
        store.close("aircraft.md", "session");
        store.prune(later);
        assertNull(restored.read());

        DraftFile working = store.open("aircraft.md", "new-session");
        DraftFile unrelated = store.open("another.md", "separate");
        working.write(draft);
        unrelated.write(draft);
        store.discardFor("aircraft.md");
        assertNull(working.read());
        assertEquals(draft, unrelated.read());
    }

    @Test
    public void plaintextApprovalIsScopedToTheDestinationHostAndPort() throws IOException {
        URL target = new URL("http://example.test/list.md");
        assertThrows(ChecklistDownload.HttpConsentException.class,
                () -> ChecklistDownload.requireHttpConsent(target, null));
        ChecklistDownload.requireHttpConsent(target, new URL("http://EXAMPLE.test:80/folder/"));
        assertThrows(ChecklistDownload.HttpConsentException.class,
                () -> ChecklistDownload.requireHttpConsent(target, new URL("http://example.test:81/")));
        assertThrows(ChecklistDownload.HttpConsentException.class,
                () -> ChecklistDownload.requireHttpConsent(target, new URL("http://another.test/")));
        ChecklistDownload.requireHttpConsent(new URL("https://another.test/"), null);
        assertThrows(IOException.class, () -> ChecklistDownload.fetchBody(target, "text/plain", null));
    }

    private static void write(File file, String text) throws IOException {
        Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static BufferedReader reader(String text) {
        return new BufferedReader(new StringReader(text));
    }
}
