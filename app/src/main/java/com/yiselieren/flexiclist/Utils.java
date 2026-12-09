package com.yiselieren.flexiclist;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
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
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

final class Utils {
    private static final String TEMP_PREFIX = ".checklist-";
    private static final String TEMP_SUFFIX = ".tmp";

    private Utils() {}

    static Map<String, ChecklistProgress> savedChecklists(Context context) {
        Map<String, ChecklistProgress> checklists = new LinkedHashMap<>();
        File[] files = context.getFilesDir().listFiles(file -> {
            String name = file.getName();
            return file.isFile() && !(name.startsWith(TEMP_PREFIX) && name.endsWith(TEMP_SUFFIX));
        });
        if (files != null) {
            for (File file : files) {
                try {
                    checklists.put(file.getName(), new ChecklistProgress(context, file, null));
                } catch (IOException ignored) {
                    // Android libraries can store their own files in this directory.
                }
            }
        }
        return checklists;
    }

    static String getDisplayName(Context context, Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.trim().isEmpty()) {
                    return name;
                }
            }
        } catch (IllegalArgumentException | SecurityException ignored) {
            // Some document providers omit the display name.
        }
        return uri.getLastPathSegment();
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
        File temporary = File.createTempFile(TEMP_PREFIX, TEMP_SUFFIX, destination.getParentFile());
        try {
            try (OutputStream output = new FileOutputStream(temporary)) {
                writeMarkdown(output, checklist);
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
}
