package com.yiselieren.flexiclist;

import android.net.Uri;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.concurrent.TimeUnit;

final class ChecklistDownload {
    private static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_REDIRECTS = 5;
    private static final int SOCKET_TIMEOUT_MS = 10_000;
    private static final long DOWNLOAD_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(30);

    final Checklist checklist;
    final String filename;

    private ChecklistDownload(Checklist checklist, String filename) {
        this.checklist = checklist;
        this.filename = filename;
    }

    static URL parseUrl(String address) throws MalformedURLException {
        return requireWebUrl(new URL(address.trim()));
    }

    private static URL requireWebUrl(URL url) throws MalformedURLException {
        String scheme = url.getProtocol();
        if ((!scheme.equals("http") && !scheme.equals("https")) || url.getHost().isEmpty()
                || url.getUserInfo() != null || url.getPort() > 65535) {
            throw new MalformedURLException("Expected an HTTP or HTTPS URL without credentials");
        }
        return url;
    }

    static ChecklistDownload fetch(URL url) throws IOException {
        long deadline = System.nanoTime() + DOWNLOAD_TIMEOUT_NANOS;
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            checkDeadline(deadline);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(SOCKET_TIMEOUT_MS);
                connection.setReadTimeout(SOCKET_TIMEOUT_MS);
                connection.setRequestProperty("Accept", "text/markdown, text/plain, */*;q=0.1");

                int status = connection.getResponseCode();
                if (isRedirect(status)) {
                    if (redirects == MAX_REDIRECTS) {
                        throw new IOException("Too many redirects");
                    }
                    url = redirectUrl(url, connection.getHeaderField("Location"));
                    continue;
                }
                if (status != HttpURLConnection.HTTP_OK) {
                    throw new HttpStatusException(status);
                }

                byte[] body = readBody(connection, deadline);
                try (BufferedReader reader = Utils.utf8Reader(new ByteArrayInputStream(body))) {
                    Checklist checklist = Checklist.readMarkdown(reader);
                    String filename = Uri.parse(url.toExternalForm()).getLastPathSegment();
                    return new ChecklistDownload(checklist, filename);
                }
            } finally {
                connection.disconnect();
            }
        }
        throw new IOException("No checklist downloaded");
    }

    private static byte[] readBody(HttpURLConnection connection, long deadline) throws IOException {
        if (connection.getContentLength() > MAX_BYTES) {
            throw new SizeLimitException();
        }
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                checkDeadline(deadline);
                if (count > MAX_BYTES - bytes.size()) {
                    throw new SizeLimitException();
                }
                bytes.write(buffer, 0, count);
            }
            checkDeadline(deadline);
            return bytes.toByteArray();
        }
    }

    private static boolean isRedirect(int status) {
        return status == HttpURLConnection.HTTP_MOVED_PERM
                || status == HttpURLConnection.HTTP_MOVED_TEMP
                || status == HttpURLConnection.HTTP_SEE_OTHER
                || status == 307 || status == 308;
    }

    private static URL redirectUrl(URL current, String location) throws IOException {
        if (location == null || location.trim().isEmpty()) {
            throw new IOException("Redirect missing a destination");
        }
        URL next = requireWebUrl(new URL(current, location.trim()));
        if (current.getProtocol().equals("https") && next.getProtocol().equals("http")) {
            throw new IOException("HTTPS URL redirected to HTTP");
        }
        return next;
    }

    private static void checkDeadline(long deadline) throws IOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Download cancelled");
        }
        if (System.nanoTime() - deadline >= 0) {
            throw new SocketTimeoutException("Checklist download timed out");
        }
    }

    static final class HttpStatusException extends IOException {
        final int status;

        HttpStatusException(int status) {
            this.status = status;
        }
    }

    static final class SizeLimitException extends IOException {
    }
}
