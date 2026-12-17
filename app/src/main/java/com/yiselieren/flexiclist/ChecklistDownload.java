package com.yiselieren.flexiclist;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.CharacterCodingException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLPeerUnverifiedException;

final class ChecklistDownload {
    private static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_REDIRECTS = 5;
    private static final int SOCKET_TIMEOUT_MS = 10_000;
    private static final long DOWNLOAD_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(30);
    private static final String CHECKLIST_MEDIA_TYPES =
            "text/markdown, text/plain, text/html;q=0.9, */*;q=0.1";
    private static final Pattern SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://");

    final Checklist checklist;
    final String filename;
    final ChecklistDirectory directory;
    final Uri documentUri;

    private ChecklistDownload(Checklist checklist, String filename, ChecklistDirectory directory,
                              Uri documentUri) {
        this.checklist = checklist;
        this.filename = filename;
        this.directory = directory;
        this.documentUri = documentUri;
    }

    static ChecklistDownload directory(ChecklistDirectory directory) {
        return new ChecklistDownload(null, null, directory, null);
    }

    static ChecklistDownload file(Checklist checklist, String filename) {
        return new ChecklistDownload(checklist, filename, null, null);
    }

    static ChecklistDownload fromDocument(Context context, Uri uri, boolean enforceLimits)
            throws IOException {
        long deadline = System.nanoTime() + DOWNLOAD_TIMEOUT_NANOS;
        Checklist checklist;
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) {
                throw new IOException("Document provider did not open the file");
            }
            InputStream contents = input;
            if (enforceLimits) {
                contents = new ByteArrayInputStream(readBytes(input, deadline));
            }
            try (BufferedReader reader = Utils.utf8Reader(contents)) {
                checklist = Checklist.readMarkdown(reader);
            }
        }
        return new ChecklistDownload(checklist, Utils.getDisplayName(context, uri), null, uri);
    }

    static URL parseUrl(String address) throws MalformedURLException {
        String link = address.trim();
        if (link.startsWith("//")) {
            link = "https:" + link;
        } else if (!SCHEME.matcher(link).find()) {
            link = "https://" + link;
        }
        return requireWebUrl(new URL(link));
    }

    static URL requireWebUrl(URL url) throws MalformedURLException {
        String scheme = url.getProtocol();
        if ((!scheme.equals("http") && !scheme.equals("https")) || url.getHost().isEmpty()
                || url.getUserInfo() != null || url.getPort() > 65535) {
            throw new MalformedURLException("Expected an HTTP or HTTPS URL without credentials");
        }
        return url;
    }

    static ChecklistDownload fetch(URL url, boolean allowHttpFallback) throws IOException {
        Response response =
                fetchResponse(url, allowHttpFallback, CHECKLIST_MEDIA_TYPES, deadline(), false);
        return readResult(response.url(), response.contentType(), response.body());
    }

    static long deadline() {
        return System.nanoTime() + DOWNLOAD_TIMEOUT_NANOS;
    }

    static byte[] fetchBody(URL url, String accept, long deadline) throws IOException {
        return fetchResponse(url, false, accept, deadline, false).body();
    }

    static byte[] fetchUncachedBody(URL url, String accept, long deadline) throws IOException {
        return fetchResponse(url, false, accept, deadline, true).body();
    }

    private static Response fetchResponse(URL url, boolean allowHttpFallback, String accept,
                                          long deadline, boolean bypassCache) throws IOException {
        boolean tryHttp = allowHttpFallback && url.getProtocol().equals("https");
        int redirects = 0;
        while (true) {
            checkDeadline(deadline);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                int timeout = (int) Math.max(1, Math.min(SOCKET_TIMEOUT_MS,
                        TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())));
                connection.setConnectTimeout(timeout);
                connection.setReadTimeout(timeout);
                connection.setRequestProperty("Accept", accept);
                if (bypassCache) {
                    connection.setUseCaches(false);
                    connection.setRequestProperty("Cache-Control", "no-cache, no-store");
                }

                try {
                    connection.connect();
                } catch (IOException e) {
                    if (!tryHttp || !httpsUnavailable(e)) {
                        throw e;
                    }
                    url = new URL("http", url.getHost(), url.getPort(), url.getFile());
                    tryHttp = false;
                    continue;
                }
                tryHttp = false;

                int status = connection.getResponseCode();
                if (isRedirect(status)) {
                    if (redirects == MAX_REDIRECTS) {
                        throw new IOException("Too many redirects");
                    }
                    redirects++;
                    url = redirectUrl(url, connection.getHeaderField("Location"));
                    continue;
                }
                if (status != HttpURLConnection.HTTP_OK) {
                    throw new HttpStatusException(status);
                }

                return new Response(url, connection.getContentType(), readBody(connection, deadline));
            } finally {
                connection.disconnect();
            }
        }
    }

    private record Response(URL url, String contentType, byte[] body) {}

    private static ChecklistDownload readResult(URL url, String contentType, byte[] body)
            throws IOException {
        try (BufferedReader reader = Utils.utf8Reader(new ByteArrayInputStream(body))) {
            Checklist checklist = Checklist.readMarkdown(reader);
            String filename = Uri.parse(url.toExternalForm()).getLastPathSegment();
            return new ChecklistDownload(checklist, filename, null, null);
        } catch (Checklist.FormatException | CharacterCodingException e) {
            ChecklistDirectory directory = ChecklistDirectory.read(url, contentType, body);
            if (directory != null) {
                return directory(directory);
            }
            throw e;
        }
    }

    private static boolean httpsUnavailable(IOException error) {
        boolean transportFailure = false;
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SSLPeerUnverifiedException || cause instanceof CertificateException
                    || cause instanceof CertPathValidatorException) {
                return false;
            }
            if (cause instanceof SocketException || cause instanceof SocketTimeoutException
                    || cause instanceof EOFException) {
                transportFailure = true;
            }
            if (cause instanceof SSLException && cause.getMessage() != null) {
                String message = cause.getMessage().toLowerCase(Locale.ROOT);
                if (message.contains("certificate") || message.contains("hostname")
                        || message.contains("trust anchor")) {
                    return false;
                }
                if (message.contains("wrong_version_number") || message.contains("wrong version number")
                        || message.contains("unrecognized ssl message")
                        || message.contains("unable to parse tls packet header")
                        || message.contains("plaintext connection") || message.contains("connection closed")
                        || message.contains("protocol_version") || message.contains("unsupported protocol")
                        || message.contains("unknown protocol")) {
                    transportFailure = true;
                }
            }
        }
        return transportFailure;
    }

    private static byte[] readBody(HttpURLConnection connection, long deadline) throws IOException {
        if (connection.getContentLength() > MAX_BYTES) {
            throw new SizeLimitException();
        }
        try (InputStream input = connection.getInputStream()) {
            return readBytes(input, deadline);
        }
    }

    private static byte[] readBytes(InputStream input, long deadline) throws IOException {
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
