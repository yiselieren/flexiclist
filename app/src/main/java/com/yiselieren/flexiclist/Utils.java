package com.yiselieren.flexiclist;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.OpenableColumns;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CharacterCodingException;
import java.util.Locale;

final class Utils {
    private static final String TEMP_PREFIX = ".checklist-";
    private static final String TEMP_SUFFIX = ".tmp";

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

    static File uniqueImportFile(File dir, String displayName) {
        String name = displayName == null ? "" : displayName;
        int lastSeparator = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        name = fileStem(name.substring(lastSeparator + 1).trim()).trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..") || name.equalsIgnoreCase(".md")
                || name.indexOf('\0') >= 0) {
            name = "checklist";
        }

        File file = new File(dir, name + ".md");
        for (int suffix = 2; file.exists(); suffix++) {
            file = new File(dir, name + " (" + suffix + ").md");
        }
        return file;
    }

    static Checklist readChecklist(File file) throws IOException {
        try (BufferedReader reader = utf8Reader(new FileInputStream(file))) {
            return Checklist.readSaved(reader, fileStem(file.getName()));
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
        output.write(checklist.toMarkdown().getBytes(StandardCharsets.UTF_8));
    }

    static void exportChecklist(File source, File destination) throws IOException {
        Checklist checklist;
        try {
            checklist = readChecklist(source);
        } catch (Checklist.FormatException | CharacterCodingException e) {
            writeAtomically(destination, output -> {
                try (InputStream input = new FileInputStream(source)) {
                    copy(input, output);
                }
            });
            return;
        }
        saveChecklist(destination, checklist);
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
