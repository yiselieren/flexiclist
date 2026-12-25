package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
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
    static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_REDIRECTS = 5;
    private static final int SOCKET_TIMEOUT_MS = 10_000;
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

    static ChecklistDownload fromDocument(Context context, Uri uri, boolean preview, TransferRequest request)
            throws IOException {
        byte[] bytes;
        try (AssetFileDescriptor descriptor = context.getContentResolver()
                .openAssetFileDescriptor(uri, "r", request.provider)) {
            if (descriptor == null) {
                throw new IOException("Document provider did not open the file");
            }
            request.track(() -> TransferRequest.close(descriptor));
            if (descriptor.getDeclaredLength() > MAX_BYTES) {
                throw new SizeLimitException();
            }
            try (InputStream input = descriptor.createInputStream()) {
                request.track(() -> TransferRequest.close(input));
                bytes = readBytes(input, request::checkActive);
            }
        } finally {
            request.untrack();
        }
        Checklist checklist;
        try (BufferedReader reader = Utils.utf8Reader(new ByteArrayInputStream(bytes))) {
            checklist = Utils.readImport(reader);
        }
        String name = preview ? null : request.optionalDisplayName(context, uri);
        return new ChecklistDownload(checklist, name, null, uri);
    }

    record Address(URL url, boolean schemeOmitted, URL approvedHttp) {
        Address(URL url, boolean schemeOmitted) {
            this(url, schemeOmitted, null);
        }
    }

    static Address parseUrl(String address) throws MalformedURLException {
        String link = address.trim();
        boolean omitted = !SCHEME.matcher(link).find();
        if (link.startsWith("//")) {
            link = "https:" + link;
        } else if (omitted) {
            link = "https://" + link;
        }
        return new Address(requireWebUrl(new URL(link)), omitted);
    }

    static URL requireWebUrl(URL url) throws MalformedURLException {
        String scheme = url.getProtocol();
        if ((!scheme.equals("http") && !scheme.equals("https")) || url.getHost().isEmpty()
                || url.getUserInfo() != null || url.getPort() > 65535) {
            throw new MalformedURLException("Expected an HTTP or HTTPS URL without credentials");
        }
        return url;
    }

    static ChecklistDownload fetch(Address address, TransferRequest request) throws IOException {
        Response response = fetchResponse(address, CHECKLIST_MEDIA_TYPES, request, false);
        return readResult(response.url(), response.contentType(), response.body());
    }

    static byte[] fetchBody(URL url, String accept, TransferRequest request) throws IOException {
        return fetchResponse(httpsOnly(url), accept, request, false).body();
    }

    static byte[] fetchUncachedBody(URL url, String accept, TransferRequest request) throws IOException {
        return fetchResponse(httpsOnly(url), accept, request, true).body();
    }

    private static Address httpsOnly(URL url) throws MalformedURLException {
        if (!requireWebUrl(url).getProtocol().equals("https")) {
            throw new MalformedURLException("Prepared checklists require HTTPS");
        }
        return new Address(url, false);
    }

    private static Response fetchResponse(Address address, String accept, TransferRequest request,
                                          boolean bypassCache) throws IOException {
        URL url = address.url();
        int redirects = 0;
        while (true) {
            request.checkActive();
            requireHttpConsent(url, address.approvedHttp());
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                request.track(connection::disconnect);
                connection.setInstanceFollowRedirects(false);
                int timeout = (int) Math.max(1, Math.min(SOCKET_TIMEOUT_MS,
                        TimeUnit.NANOSECONDS.toMillis(request.deadline - System.nanoTime())));
                connection.setConnectTimeout(timeout);
                connection.setReadTimeout(timeout);
                connection.setRequestProperty("Accept", accept);
                if (bypassCache) {
                    connection.setUseCaches(false);
                    connection.setRequestProperty("Cache-Control", "no-cache, no-store");
                }

                int status;
                try {
                    connection.connect();
                    status = connection.getResponseCode();
                } catch (IOException e) {
                    request.checkActive();
                    URL retry = httpRetryAddress(new Address(url, address.schemeOmitted() && redirects == 0), e);
                    if (retry != null) {
                        throw new HttpRetryException(retry, e);
                    }
                    throw e;
                }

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

                return new Response(url, connection.getContentType(), readBody(connection, request));
            } finally {
                connection.disconnect();
                request.untrack();
            }
        }
    }

    private record Response(URL url, String contentType, byte[] body) {}

    private static ChecklistDownload readResult(URL url, String contentType, byte[] body)
            throws IOException {
        try (BufferedReader reader = Utils.utf8Reader(new ByteArrayInputStream(body))) {
            Checklist checklist = Utils.readImport(reader);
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

    static URL httpRetryAddress(Address address, IOException error) throws MalformedURLException {
        URL url = address.url();
        if (!address.schemeOmitted() || !url.getProtocol().equals("https") || !httpsUnavailable(error)) {
            return null;
        }
        return new URL("http", url.getHost(), url.getPort(), url.getFile());
    }

    static void requireHttpConsent(URL target, URL approved) throws HttpConsentException {
        if ("http".equals(target.getProtocol())
                && (approved == null || !"http".equals(approved.getProtocol())
                || !target.getHost().equalsIgnoreCase(approved.getHost())
                || effectivePort(target) != effectivePort(approved))) {
            throw new HttpConsentException(target);
        }
    }

    private static int effectivePort(URL url) {
        return url.getPort() < 0 ? url.getDefaultPort() : url.getPort();
    }

    static String httpHost(URL target) {
        return effectivePort(target) == 80 ? target.getHost() : target.getAuthority();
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

    private static byte[] readBody(HttpURLConnection connection, TransferRequest request) throws IOException {
        if (connection.getContentLength() > MAX_BYTES) {
            throw new SizeLimitException();
        }
        try (InputStream input = connection.getInputStream()) {
            return readBytes(input, request::checkActive);
        }
    }

    static byte[] readBytes(InputStream input, ActiveCheck check) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while (true) {
            check.run();
            count = input.read(buffer);
            if (count == -1) {
                break;
            }
            if (count > MAX_BYTES - bytes.size()) {
                throw new SizeLimitException();
            }
            bytes.write(buffer, 0, count);
        }
        check.run();
        return bytes.toByteArray();
    }

    private static boolean isRedirect(int status) {
        return status == HttpURLConnection.HTTP_MOVED_PERM
                || status == HttpURLConnection.HTTP_MOVED_TEMP
                || status == HttpURLConnection.HTTP_SEE_OTHER
                || status == 307 || status == 308;
    }

    static URL redirectUrl(URL current, String location) throws IOException {
        if (location == null || location.trim().isEmpty()) {
            throw new IOException("Redirect missing a destination");
        }
        URL next = requireWebUrl(new URL(current, location.trim()));
        if (current.getProtocol().equals("https") && next.getProtocol().equals("http")) {
            throw new IOException("HTTPS URL redirected to HTTP");
        }
        return next;
    }

    static class HttpConsentException extends IOException {
        final URL target;

        HttpConsentException(URL target) {
            this.target = target;
        }
    }

    static final class HttpRetryException extends HttpConsentException {
        HttpRetryException(URL target, IOException cause) {
            super(target);
            initCause(cause);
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

    interface ActiveCheck {
        void run() throws IOException;
    }

}
