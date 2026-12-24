package com.yiselieren.flexiclist;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.io.UTFDataFormatException;
import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.cert.CertificateException;
import java.util.Map;
import java.util.Set;

import javax.net.ssl.SSLHandshakeException;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public final class ChecklistReviewTest {
    @Rule public TemporaryFolder directory = new TemporaryFolder();

    @Test
    public void editResetClearsOldOccurrencesAfterReload() throws IOException {
        String checklist = "saved:duplicates.md";
        String other = "saved:another.md";
        String firstOccurrence = "A/1/Check/1";
        File disk = directory.newFile();
        ProgressFile progress = new ProgressFile(disk);
        progress.write(Map.of(checklist, Set.of(firstOccurrence), other, Set.of("unchanged")));
        assertTrue(new ProgressFile(disk).read().get(checklist).contains(firstOccurrence));

        progress.replace(progress.read(), checklist, Set.of());
        Map<String, Set<String>> reopened = new ProgressFile(disk).read();
        assertFalse(reopened.containsKey(checklist));
        assertEquals(Set.of("unchanged"), reopened.get(other));
    }

    @Test
    public void aFailedProgressWriteKeepsTheLastCommittedState() throws IOException {
        File disk = directory.newFile();
        ProgressFile progress = new ProgressFile(disk);
        Map<String, Set<String>> original = Map.of("saved:A.md", Set.of("old-step"));
        progress.write(original);
        assertThrows(UTFDataFormatException.class,
                () -> progress.replace(original, "saved:A.md", Set.of("x".repeat(70_000))));
        assertEquals(original, new ProgressFile(disk).read());
        progress.replace(original, "saved:A.md", Set.of());
        assertTrue(new ProgressFile(disk).read().isEmpty());
    }

    @Test
    public void aFailedResetLeavesTheOldProgressUntilRetry() throws IOException {
        File disk = directory.newFile();
        Map<String, Set<String>> original = Map.of("saved:A.md", Set.of("old-step"));
        ProgressFile progress = new ProgressFile(disk);
        progress.write(original);
        File unavailableParent = new File(directory.getRoot(), "unavailable");
        File path = new File(disk.getPath()) {
            @Override
            public File getParentFile() {
                return unavailableParent;
            }
        };
        ProgressFile unavailable = new ProgressFile(path);
        assertThrows(IOException.class,
                () -> unavailable.replace(unavailable.read(), "saved:A.md", Set.of()));
        assertEquals(original, new ProgressFile(disk).read());
        progress.replace(original, "saved:A.md", Set.of());
        assertTrue(new ProgressFile(disk).read().isEmpty());
    }

    @Test
    public void recoveredDraftKeepsOriginalRevisionWhenFileChanges() throws IOException {
        File source = directory.newFile("source.md");
        Files.write(source.toPath(), "# Test\n\n- Before\n".getBytes(StandardCharsets.UTF_8));
        String revision = DraftFile.revision(source);
        File draft = directory.newFile("draft");
        new DraftFile(draft).write(new DraftFile.Draft(revision, "# Test\n\n- My edit\n"));
        assertTrue(DraftFile.matches(source, revision));

        Files.write(source.toPath(), "# Test\n\n- Latest\n".getBytes(StandardCharsets.UTF_8));
        DraftFile.Draft reopened = new DraftFile(draft).read();
        assertEquals("# Test\n\n- My edit\n", reopened.text());
        assertFalse(DraftFile.matches(source, reopened.revision()));
    }

    @Test
    public void draftTextSurvivesOnBothSidesOfTheOldBundleLimit() throws IOException {
        File file = directory.newFile("draft");
        for (int size : new int[]{131_071, 131_073, 280_000}) {
            String text = "ש".repeat(size - 2) + "✈\n";
            DraftFile.Draft expected = new DraftFile.Draft("original", text);
            new DraftFile(file).write(expected);
            assertEquals(expected, new DraftFile(file).read());
        }
    }

    @Test
    public void providerInputUsesTheSameByteLimitForEverySource() throws IOException {
        byte[] allowed = new byte[ChecklistDownload.MAX_BYTES];
        assertArrayEquals(allowed,
                ChecklistDownload.readBytes(new ByteArrayInputStream(allowed), () -> {}));
        byte[] tooLarge = new byte[allowed.length + 1];
        assertThrows(ChecklistDownload.SizeLimitException.class,
                () -> ChecklistDownload.readBytes(new ByteArrayInputStream(tooLarge), () -> {}));
    }

    @Test
    public void onlyAnInferredSchemeCanOfferHttpAfterATransportFailure() throws IOException {
        ConnectException refused = new ConnectException("refused");
        ChecklistDownload.Address explicit = ChecklistDownload.parseUrl("https://example.test/a?q=1");
        ChecklistDownload.Address inferred = ChecklistDownload.parseUrl("example.test/a?q=1");
        assertNull(ChecklistDownload.httpRetryAddress(explicit, refused));
        assertEquals("http://example.test/a?q=1",
                ChecklistDownload.httpRetryAddress(inferred, refused).toExternalForm());
        SSLHandshakeException certificate = new SSLHandshakeException("TLS rejected");
        certificate.initCause(new CertificateException("invalid certificate"));
        assertNull(ChecklistDownload.httpRetryAddress(inferred, certificate));
        assertThrows(IOException.class,
                () -> ChecklistDownload.redirectUrl(explicit.url(), "http://example.test/a"));
        assertEquals("https", ChecklistDownload.redirectUrl(explicit.url(), "/b").getProtocol());
    }

    @Test
    public void markdownImportEnforcesTheItemBudgetAndRejectsLegacyInputs() throws IOException {
        String allowed = "# Test\n" + "- Check\n".repeat(Checklist.MAX_ITEMS);
        assertEquals(Checklist.MAX_ITEMS, markdown(allowed).items.size());
        assertThrows(Checklist.ItemLimitException.class, () -> markdown(allowed + "- Another\n"));
        assertThrows(Checklist.FormatException.class,
                () -> markdown("***** Test *****\n    Topic\nCheck\n"));
    }

    @Test
    public void savedFilesStillReadTheOriginalBannerFormat() throws IOException {
        Checklist saved = Checklist.readSaved(new BufferedReader(new StringReader(
                "***** Sample *****\n    Topic\n1. בדיקה - Set\n")), "fallback");
        assertEquals("Sample", saved.title);
        assertEquals("בדיקה", saved.topics.get(0).items.get(0).description);
        assertThrows(Checklist.FormatException.class, () -> Checklist.readSaved(
                new BufferedReader(new StringReader("ordinary file\n  indented line\n")), "fallback"));
    }

    private static Checklist markdown(String text) throws IOException {
        return Checklist.readMarkdown(new BufferedReader(new StringReader(text)));
    }
}
