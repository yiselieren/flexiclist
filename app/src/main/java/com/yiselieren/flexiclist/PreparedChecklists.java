package com.yiselieren.flexiclist;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

record PreparedChecklists(List<Entry> entries, int unavailable) {
    private static final String REPOSITORY = "yiselieren/flexiclist";
    private static final String DIRECTORY = "https://api.github.com/repos/"
            + REPOSITORY + "/contents/Checklists";

    record Entry(String filename, String title, URL downloadUrl) {}

    static PreparedChecklists load() throws IOException {
        long deadline = ChecklistDownload.deadline();
        JSONArray files;
        try {
            byte[] response = ChecklistDownload.fetchBody(new URL(DIRECTORY),
                    "application/vnd.github+json", deadline);
            files = new JSONArray(new String(response, StandardCharsets.UTF_8));
        } catch (ChecklistDownload.HttpStatusException e) {
            if (e.status == 404) {
                throw new DirectoryUnavailableException();
            }
            throw e;
        } catch (JSONException e) {
            throw new IOException("Invalid GitHub directory response", e);
        }

        List<Entry> entries = new ArrayList<>();
        int unavailable = 0;
        IOException firstError = null;
        for (int index = 0; index < files.length(); index++) {
            JSONObject file = files.optJSONObject(index);
            if (file == null || !"file".equals(file.optString("type"))) {
                continue;
            }
            String name = file.optString("name");
            if (!ChecklistDirectory.isChecklistFile(name)) {
                continue;
            }
            try {
                URL url = rawFileUrl(file.optString("download_url"));
                entries.add(new Entry(name, readChecklist(url, deadline).title, url));
            } catch (IOException e) {
                if (Thread.currentThread().isInterrupted()) {
                    throw e;
                }
                unavailable++;
                if (firstError == null) {
                    firstError = e;
                }
            }
        }
        if (entries.isEmpty() && firstError != null) {
            throw firstError;
        }
        Collections.sort(entries, (left, right) -> left.filename().compareToIgnoreCase(right.filename()));
        return new PreparedChecklists(entries, unavailable);
    }

    static ChecklistDownload download(Entry entry) throws IOException {
        Checklist checklist = readChecklist(entry.downloadUrl(), ChecklistDownload.deadline());
        return ChecklistDownload.file(checklist, entry.filename());
    }

    private static URL rawFileUrl(String address) throws MalformedURLException {
        URL url = ChecklistDownload.requireWebUrl(new URL(address));
        if (!"https".equals(url.getProtocol())
                || !"raw.githubusercontent.com".equalsIgnoreCase(url.getHost())
                || (url.getPort() != -1 && url.getPort() != 443)
                || !url.getPath().startsWith("/" + REPOSITORY + "/")) {
            throw new MalformedURLException("Expected a raw checklist from the FlexiCList repository");
        }
        return url;
    }

    private static Checklist readChecklist(URL url, long deadline) throws IOException {
        byte[] bytes = ChecklistDownload.fetchBody(url, "text/markdown, text/plain, */*", deadline);
        try (BufferedReader reader = Utils.utf8Reader(new ByteArrayInputStream(bytes))) {
            return Checklist.readMarkdown(reader);
        }
    }

    static final class DirectoryUnavailableException extends IOException {}
}
