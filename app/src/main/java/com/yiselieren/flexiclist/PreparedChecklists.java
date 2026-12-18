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

record PreparedChecklists(List<Entry> entries) {
    private static final String DIRECTORY = "https://raw.githubusercontent.com/"
            + "yiselieren/flexiclist/prepared-checklists/Checklists/";

    record Entry(String filename, String title, String info, URL downloadUrl) {}

    static PreparedChecklists load() throws IOException {
        byte[] response;
        try {
            response = ChecklistDownload.fetchUncachedBody(new URL(DIRECTORY + "index.json"),
                    "application/json, text/plain;q=0.9", ChecklistDownload.deadline());
        } catch (ChecklistDownload.HttpStatusException e) {
            if (e.status == 404) {
                throw new IndexUnavailableException();
            }
            throw e;
        }

        return readIndex(response);
    }

    private static PreparedChecklists readIndex(byte[] response) throws IOException {
        JSONArray files;
        try {
            String json = StandardCharsets.UTF_8.newDecoder()
                    .decode(ByteBuffer.wrap(response)).toString();
            files = new JSONArray(json);
        } catch (JSONException | CharacterCodingException e) {
            throw new InvalidIndexException();
        }

        List<Entry> entries = new ArrayList<>();
        Set<String> filenames = new HashSet<>();
        for (int index = 0; index < files.length(); index++) {
            JSONObject file = files.optJSONObject(index);
            if (file == null || !(file.opt("filename") instanceof String filename)
                    || !(file.opt("title") instanceof String title)
                    || !ChecklistDirectory.isChecklistFile(filename)
                    || filename.indexOf('/') >= 0 || filename.indexOf('\\') >= 0
                    || filename.indexOf('\0') >= 0 || title.trim().isEmpty()
                    || !filenames.add(filename)) {
                throw new InvalidIndexException();
            }
            Object info = file.opt("info");
            if (info != null && !(info instanceof String)) {
                throw new InvalidIndexException();
            }
            URL url = new URL(DIRECTORY + Uri.encode(filename));
            String infoText = info == null ? "" : (String) info;
            entries.add(new Entry(filename, title.trim(), infoText, url));
        }
        return new PreparedChecklists(Collections.unmodifiableList(entries));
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
