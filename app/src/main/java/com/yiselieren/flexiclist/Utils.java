package com.yiselieren.flexiclist;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.OpenableColumns;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CharacterCodingException;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Set;

final class Utils {
    private static final String TEMP_PREFIX = ".checklist-";
    private static final String TEMP_SUFFIX = ".tmp";
    private static final int MAX_FILENAME_BYTES = 255;

    private Utils() {}

    static String getDisplayName(Context context, Uri uri, CancellationSignal cancellation) {
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null, cancellation)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                String name = index >= 0 ? cursor.getString(index) : null;
                if (name != null && !name.trim().isEmpty()) {
                    return name;
                }
            }
        } catch (RuntimeException ignored) {
            // Metadata is optional and some providers do not implement a valid cursor.
        }
        return null;
    }

    static String fileStem(String name) {
        int extension = name.lastIndexOf('.');
        return extension > 0 ? name.substring(0, extension) : name;
    }

    static String markdownFileName(String name) {
        return name.toLowerCase(Locale.ROOT).endsWith(".md") ? name : name + ".md";
    }

    static boolean validFilename(String name) {
        return !name.isEmpty() && !name.equals(".") && !name.equals("..")
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0 && name.indexOf('\0') < 0;
    }

    static File uniqueImportFile(File dir, String displayName, Set<String> reserved) {
        String name = displayName == null ? "" : displayName;
        int lastSeparator = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        name = fileStem(name.substring(lastSeparator + 1).trim()).trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..") || name.equalsIgnoreCase(".md")
                || name.indexOf('\0') >= 0) {
            name = "checklist";
        }

        for (int suffix = 1; ; suffix++) {
            String ending = suffix == 1 ? ".md" : " (" + suffix + ").md";
            String stem = trimUtf8(name, MAX_FILENAME_BYTES - ending.length()).trim();
            File file = new File(dir, (validFilename(stem) ? stem : "checklist") + ending);
            if (!file.exists() && !reserved.contains(file.getName())) {
                return file;
            }
        }
    }

    private static String trimUtf8(String text, int budget) {
        int end = 0;
        while (end < text.length()) {
            int codePoint = text.codePointAt(end);
            int bytes = codePoint <= 0x7f ? 1 : codePoint <= 0x7ff ? 2 : codePoint <= 0xffff ? 3 : 4;
            if (bytes > budget) {
                break;
            }
            budget -= bytes;
            end += Character.charCount(codePoint);
        }
        return text.substring(0, end);
    }

    static Checklist readChecklist(File file) throws IOException {
        return loadChecklist(file).checklist();
    }

    record LoadedChecklist(Checklist checklist, String revision) {}

    static LoadedChecklist loadChecklist(File file) throws IOException {
        byte[] bytes;
        try (FileInputStream input = new FileInputStream(file)) {
            bytes = ChecklistDownload.readBytes(input, () -> {});
        }
        MessageDigest digest = DraftFile.digest();
        digest.update(bytes);
        try (BufferedReader reader = utf8Reader(new ByteArrayInputStream(bytes))) {
            Checklist checklist = Checklist.readSaved(reader, fileStem(file.getName()));
            return new LoadedChecklist(checklist, DraftFile.revision(digest));
        }
    }

    static boolean hasChecklistHeader(File file) {
        if (file.getName().startsWith(".")) {
            return false;
        }
        try (BufferedReader reader = utf8Reader(new FileInputStream(file))) {
            char[] prefix = new char[512];
            int count = reader.read(prefix);
            if (count >= 0) {
                String text = new String(prefix, 0, count).replaceFirst("^\uFEFF", "").trim();
                return text.startsWith("# ") || text.startsWith("*****");
            }
        } catch (IOException ignored) {
            // Unknown files need a recognizable checklist header.
        }
        return false;
    }

    static BufferedReader utf8Reader(InputStream input) {
        return new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder()));
    }

    static Checklist readImport(BufferedReader reader) throws IOException {
        Checklist checklist = Checklist.readMarkdown(reader);
        markdownBytes(checklist);
        return checklist;
    }

    static void copyResource(Context context, int resource, File destination) throws IOException {
        Checklist checklist;
        try (BufferedReader reader = utf8Reader(context.getResources().openRawResource(resource))) {
            checklist = Checklist.readMarkdown(reader);
        }
        saveChecklist(destination, checklist);
    }

    static void saveChecklist(File destination, Checklist checklist) throws IOException {
        writeAtomically(destination, output -> writeMarkdown(output, checklist));
    }

    static void writeAtomically(File destination, WriteOperation operation) throws IOException {
        File temporary = File.createTempFile(TEMP_PREFIX, TEMP_SUFFIX, destination.getParentFile());
        try {
            try (FileOutputStream output = new FileOutputStream(temporary)) {
                operation.write(output);
                output.getFD().sync();
            }
            if (!temporary.renameTo(destination)) {
                throw new IOException("Unable to save checklist " + destination.getName());
            }
        } finally {
            temporary.delete();
        }
    }

    static void writeMarkdown(OutputStream output, Checklist checklist) throws IOException {
        output.write(markdownBytes(checklist));
    }

    static byte[] markdownBytes(Checklist checklist) throws IOException {
        byte[] bytes = checklist.toMarkdown().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > ChecklistDownload.MAX_BYTES) {
            throw new ChecklistDownload.SizeLimitException();
        }
        return bytes;
    }

    static void exportChecklist(File source, File destination) throws IOException {
        try {
            saveChecklist(destination, readChecklist(source));
        } catch (Checklist.FormatException | CharacterCodingException
                 | Checklist.ItemLimitException | Checklist.TopicLimitException
                 | ChecklistDownload.SizeLimitException e) {
            // Keep the original bytes available for recovering an unreadable checklist.
            writeAtomically(destination, output -> {
                try (InputStream input = new FileInputStream(source)) {
                    copy(input, output);
                }
            });
        }
    }

    static void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[8192];
        for (int count; (count = input.read(buffer)) != -1;) {
            if (Thread.currentThread().isInterrupted()) {
                throw new java.io.InterruptedIOException("Transfer cancelled");
            }
            output.write(buffer, 0, count);
        }
    }

    interface WriteOperation {
        void write(OutputStream output) throws IOException;
    }
}
