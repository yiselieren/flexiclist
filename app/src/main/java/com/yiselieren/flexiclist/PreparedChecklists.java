package com.yiselieren.flexiclist;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URL;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

record PreparedChecklists(Folder root) {
    private static final String PUBLICATION = "https://raw.githubusercontent.com/"
            + "yiselieren/flexiclist/prepared-checklists/";
    private static final String DIRECTORY = PUBLICATION + "Checklists/";
    private static final String INDEX_FORMAT = "application/json, text/plain;q=0.9";

    interface Item {
        String title();
        String info();
    }

    record Folder(String title, String info, List<Item> entries) implements Item {
        boolean hasSubfolders() {
            for (Item item : entries) {
                if (item instanceof Folder) {
                    return true;
                }
            }
            return false;
        }
    }

    record Entry(String filename, String title, String info, URL downloadUrl) implements Item {}

    static PreparedChecklists load() throws IOException {
        long deadline = ChecklistDownload.deadline();
        try {
            return readIndex(fetchIndex(PUBLICATION + "index.json", deadline), false);
        } catch (ChecklistDownload.HttpStatusException e) {
            if (e.status != 404) {
                throw e;
            }
        }
        // The existing flat list is available before the first hierarchical publication.
        try {
            return readIndex(fetchIndex(DIRECTORY + "index.json", deadline), true);
        } catch (ChecklistDownload.HttpStatusException e) {
            if (e.status == 404) {
                throw new IndexUnavailableException();
            }
            throw e;
        }
    }

    private static byte[] fetchIndex(String address, long deadline) throws IOException {
        return ChecklistDownload.fetchUncachedBody(new URL(address), INDEX_FORMAT, deadline);
    }

    private static PreparedChecklists readIndex(byte[] response, boolean legacy) throws IOException {
        try {
            String json = StandardCharsets.UTF_8.newDecoder()
                    .decode(ByteBuffer.wrap(response)).toString();
            if (legacy) {
                return new PreparedChecklists(new Folder("", "",
                        readEntries(new JSONArray(json), DIRECTORY, true)));
            }
            return new PreparedChecklists(readFolder(new JSONObject(json), "", DIRECTORY));
        } catch (JSONException | CharacterCodingException e) {
            throw new InvalidIndexException();
        }
    }

    private static Folder readFolder(JSONObject folder, String name, String address)
            throws IOException, JSONException {
        return new Folder(name, readInfo(folder),
                readEntries(folder.getJSONArray("entries"), address, false));
    }

    private static List<Item> readEntries(JSONArray rows, String directory, boolean legacy)
            throws IOException, JSONException {
        List<Item> entries = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (int index = 0; index < rows.length(); index++) {
            JSONObject row = rows.getJSONObject(index);
            if (!legacy && row.has("name")) {
                String name = readName(row.opt("name"), names);
                entries.add(readFolder(row, name, directory + Uri.encode(name) + "/"));
                continue;
            }
            String filename = readName(row.opt("filename"), names);
            if (!ChecklistDirectory.isChecklistFile(filename)
                    || !(row.opt("title") instanceof String title) || title.trim().isEmpty()) {
                throw new InvalidIndexException();
            }
            URL url = new URL(directory + Uri.encode(filename));
            entries.add(new Entry(filename, title.trim(), readInfo(row), url));
        }
        return Collections.unmodifiableList(entries);
    }

    private static String readName(Object value, Set<String> names) throws InvalidIndexException {
        if (!(value instanceof String name) || name.isEmpty() || name.equals(".")
                || name.equals("..") || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0
                || name.indexOf('\0') >= 0 || !names.add(name)) {
            throw new InvalidIndexException();
        }
        return name;
    }

    private static String readInfo(JSONObject row) throws InvalidIndexException {
        Object info = row.opt("info");
        if (info != null && !(info instanceof String)) {
            throw new InvalidIndexException();
        }
        return info == null ? "" : (String) info;
    }

    static ChecklistDownload download(Entry entry) throws IOException {
        byte[] bytes = ChecklistDownload.fetchBody(entry.downloadUrl(),
                "text/markdown, text/plain, */*", ChecklistDownload.deadline());
        try (BufferedReader reader = Utils.utf8Reader(new ByteArrayInputStream(bytes))) {
            return ChecklistDownload.file(Checklist.readMarkdown(reader), entry.filename());
        }
    }

    static final class IndexUnavailableException extends IOException {}

    static final class InvalidIndexException extends IOException {}
}
