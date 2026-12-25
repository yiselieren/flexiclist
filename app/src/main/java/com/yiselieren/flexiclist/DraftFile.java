package com.yiselieren.flexiclist;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** A draft and the revision it was edited against share one atomic file. */
final class DraftFile {
    private static final int VERSION = 1;

    record Draft(String revision, String text) {}

    private final File file;

    DraftFile(File file) {
        this.file = file;
    }

    Draft read() throws IOException {
        if (!file.exists()) {
            return null;
        }
        try (DataInputStream input = new DataInputStream(
                new BufferedInputStream(new FileInputStream(file)))) {
            if (input.readInt() != VERSION) {
                throw new IOException("Unsupported checklist draft file");
            }
            String revision = input.readUTF();
            int size = input.readInt();
            if (size < 0 || 2L * size > file.length()) {
                throw new IOException("Invalid checklist draft length");
            }
            char[] text = new char[size];
            for (int index = 0; index < size; index++) {
                text[index] = input.readChar();
            }
            return new Draft(revision, new String(text));
        }
    }

    void write(Draft draft) throws IOException {
        File directory = file.getParentFile();
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("Could not create the draft directory");
        }
        Utils.writeAtomically(file, stream -> {
            DataOutputStream output = new DataOutputStream(new BufferedOutputStream(stream));
            output.writeInt(VERSION);
            output.writeUTF(draft.revision());
            output.writeInt(draft.text().length());
            output.writeChars(draft.text());
            output.flush();
        });
    }

    void discard() {
        file.delete();
    }

    void retain(File source, String originalText, Draft draft) throws IOException {
        if (draft.text().equals(originalText) && source.length() <= ChecklistDownload.MAX_BYTES) {
            try {
                if (matches(source, draft.revision())) {
                    discard();
                    return;
                }
            } catch (IOException ignored) {
                // Without a readable source, the draft may be the only copy.
            }
        }
        write(draft);
    }

    static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    static String revision(MessageDigest digest) {
        return new BigInteger(1, digest.digest()).toString(16);
    }

    static String hashText(String text) {
        MessageDigest digest = digest();
        digest.update(text.getBytes(StandardCharsets.UTF_8));
        return revision(digest);
    }

    static String revision(File file) throws IOException {
        MessageDigest digest = digest();
        try (DigestInputStream input = new DigestInputStream(new FileInputStream(file), digest)) {
            byte[] buffer = new byte[8192];
            while (input.read(buffer) != -1) {
                // Consume the original bytes, including formatting and whitespace.
            }
        }
        return revision(digest);
    }

    static boolean matches(File file, String expected) throws IOException {
        return file.isFile() && expected.equals(revision(file));
    }
}
