package com.yiselieren.flexiclist;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class ProgressFile {
    private static final int VERSION = 1;
    private final File file;

    ProgressFile(File file) {
        this.file = file;
    }

    Map<String, Set<String>> read() throws IOException {
        Map<String, Set<String>> result = new HashMap<>();
        readInto(result);
        return result;
    }

    void verify() throws IOException {
        readInto(null);
    }

    private void readInto(Map<String, Set<String>> result) throws IOException {
        try (DataInputStream input = new DataInputStream(
                new BufferedInputStream(new FileInputStream(file)))) {
            if (input.readInt() != VERSION) {
                throw new IOException("Unsupported checklist progress file");
            }
            int count = readCount(input);
            for (int index = 0; index < count; index++) {
                String name = input.readUTF();
                int size = readCount(input);
                Set<String> keys = result == null ? null : new HashSet<>();
                for (int key = 0; key < size; key++) {
                    String value = input.readUTF();
                    if (keys != null) {
                        keys.add(value);
                    }
                }
                if (result != null) {
                    result.put(name, Collections.unmodifiableSet(keys));
                }
            }
            if (input.read() != -1) {
                throw new IOException("Unexpected data in checklist progress file");
            }
        }
    }

    void write(Map<String, Set<String>> progress) throws IOException {
        Utils.writeAtomically(file, stream -> {
            DataOutputStream output = new DataOutputStream(new BufferedOutputStream(stream));
            output.writeInt(VERSION);
            output.writeInt(progress.size());
            for (Map.Entry<String, Set<String>> entry : progress.entrySet()) {
                output.writeUTF(entry.getKey());
                output.writeInt(entry.getValue().size());
                for (String key : entry.getValue()) {
                    output.writeUTF(key);
                }
            }
            output.flush();
        });
    }

    Map<String, Set<String>> replace(Map<String, Set<String>> previous, String name,
                                     Set<String> checked) throws IOException {
        Map<String, Set<String>> updated = new HashMap<>(previous);
        if (checked.isEmpty()) {
            updated.remove(name);
        } else {
            updated.put(name, checked);
        }
        write(updated);
        return updated;
    }

    private static int readCount(DataInputStream input) throws IOException {
        int count = input.readInt();
        if (count < 0) {
            throw new IOException("Invalid checklist progress file");
        }
        return count;
    }
}
