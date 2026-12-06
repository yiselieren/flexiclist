package com.yiselieren.flexiclist;

import android.text.Spanned;
import android.text.style.URLSpan;

import androidx.core.text.HtmlCompat;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ChecklistDirectory {
    private static final Pattern CHARSET = Pattern.compile(
            ";\\s*charset\\s*=\\s*[\\\"']?([^;\\\"'\\s]+)", Pattern.CASE_INSENSITIVE);

    final URL url;
    final URL parentUrl;
    final String path;
    final List<Entry> entries;

    private ChecklistDirectory(URI directory, List<Entry> entries) throws MalformedURLException {
        url = directory.toURL();
        parentUrl = "/".equals(directory.getRawPath()) ? null : directory.resolve("../").toURL();
        path = directory.getPath();
        this.entries = entries;
    }

    static ChecklistDirectory read(URL page, String contentType, byte[] body) throws IOException {
        String html = new String(body, htmlCharset(contentType));
        if (!looksLikeHtml(contentType, html)) {
            return null;
        }

        URI directory;
        boolean directoryAddress = true;
        try {
            URI address = page.toURI().normalize();
            String urlPath = address.getRawPath();
            String base = address.getScheme() + "://" + address.getRawAuthority();
            if (urlPath == null || urlPath.isEmpty()) {
                urlPath = "/";
            } else if (!urlPath.endsWith("/")) {
                String lastSegment = urlPath.substring(urlPath.lastIndexOf('/') + 1)
                        .toLowerCase(Locale.ROOT);
                if (lastSegment.equals("index.html") || lastSegment.equals("index.htm")) {
                    urlPath = urlPath.substring(0, urlPath.lastIndexOf('/') + 1);
                } else {
                    directoryAddress = lastSegment.indexOf('.') < 0;
                    urlPath += "/";
                }
            }
            directory = new URI(base + urlPath);
        } catch (URISyntaxException e) {
            throw new IOException("Invalid directory URL", e);
        }

        Spanned text = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY);
        Map<String, Entry> links = new LinkedHashMap<>();
        for (URLSpan span : text.getSpans(0, text.length(), URLSpan.class)) {
            Entry entry = parseEntry(page, directory, span.getURL());
            if (entry != null) {
                links.put(entry.url.toExternalForm(), entry);
            }
        }
        List<Entry> entries = new ArrayList<>(links.values());
        Collections.sort(entries, (first, second) -> {
            if (first.directory != second.directory) {
                return first.directory ? -1 : 1;
            }
            return first.name.compareToIgnoreCase(second.name);
        });
        return entries.isEmpty() && !directoryAddress ? null : new ChecklistDirectory(directory, entries);
    }

    private static Entry parseEntry(URL page, URI directory, String link) {
        try {
            URI child = directory.resolve(new URI(link.trim().replace(" ", "%20"))).normalize();
            String path = child.getPath();
            String parentPath = directory.getPath();
            if (path == null || !path.startsWith(parentPath)) {
                return null;
            }

            String name = path.substring(parentPath.length());
            boolean folder = name.endsWith("/");
            if (folder) {
                name = name.substring(0, name.length() - 1);
            }
            if (name.isEmpty() || name.equals(".") || name.equals("..") || name.indexOf('/') >= 0
                    || name.indexOf('\\') >= 0 || (!folder && !isChecklistFile(name))) {
                return null;
            }

            String url = child.toASCIIString();
            int fragment = url.indexOf('#');
            URL target = ChecklistDownload.requireWebUrl(
                    new URL(fragment < 0 ? url : url.substring(0, fragment)));
            if (!page.getProtocol().equals(target.getProtocol())
                    || !page.getHost().equalsIgnoreCase(target.getHost())
                    || effectivePort(page) != effectivePort(target)) {
                return null;
            }
            return new Entry(name, target, folder);
        } catch (MalformedURLException | URISyntaxException e) {
            return null;
        }
    }

    private static int effectivePort(URL url) {
        return url.getPort() == -1 ? url.getDefaultPort() : url.getPort();
    }

    private static boolean isChecklistFile(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".md") || lower.endsWith(".markdown") || lower.endsWith(".txt");
    }

    private static Charset htmlCharset(String contentType) {
        if (contentType != null) {
            Matcher matcher = CHARSET.matcher(contentType);
            if (matcher.find()) {
                try {
                    return Charset.forName(matcher.group(1));
                } catch (IllegalArgumentException ignored) {
                    // Use UTF-8 if the server declares an unrecognized charset.
                }
            }
        }
        return StandardCharsets.UTF_8;
    }

    private static boolean looksLikeHtml(String contentType, String body) {
        if (contentType != null) {
            String type = contentType.split(";", 2)[0].trim();
            if (type.equalsIgnoreCase("text/html") || type.equalsIgnoreCase("application/xhtml+xml")) {
                return true;
            }
        }
        String prefix = body.substring(0, Math.min(body.length(), 512))
                .replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT);
        return prefix.startsWith("<!doctype html") || prefix.startsWith("<html")
                || prefix.startsWith("<head") || prefix.startsWith("<body")
                || prefix.startsWith("<title") || prefix.startsWith("<pre")
                || prefix.startsWith("<a ") || prefix.startsWith("<ul");
    }

    static final class Entry {
        final String name;
        final URL url;
        final boolean directory;

        Entry(String name, URL url, boolean directory) {
            this.name = name;
            this.url = url;
            this.directory = directory;
        }
    }
}
