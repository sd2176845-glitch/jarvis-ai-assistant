package com.jarvis.assistant;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * Bounded reader for encrypted continuity files.
 * Temporary scratch and accumulation buffers are best-effort wiped on every exit.
 */
final class ContinuityBackupInput {
    private static final int CHUNK_SIZE = 8192;

    private ContinuityBackupInput() { }

    static byte[] readBounded(InputStream input, int maxBytes) throws IOException {
        if (input == null) throw new IOException("Selected backup cannot be opened.");
        if (maxBytes <= 0) throw new IllegalArgumentException("A positive read limit is required.");

        byte[] scratch = new byte[Math.min(CHUNK_SIZE, maxBytes)];
        byte[] collected = new byte[Math.min(CHUNK_SIZE, maxBytes)];
        int size = 0;
        try {
            int count;
            while ((count = input.read(scratch, 0, scratch.length)) != -1) {
                if (count == 0) continue;
                if (count > maxBytes - size) {
                    throw new IOException("Backup file exceeds the allowed size limit.");
                }
                int required = size + count;
                if (required > collected.length) {
                    int grown = Math.min(maxBytes,
                            Math.max(required, collected.length + (collected.length / 2) + 1));
                    byte[] replacement = Arrays.copyOf(collected, grown);
                    Arrays.fill(collected, (byte) 0);
                    collected = replacement;
                }
                System.arraycopy(scratch, 0, collected, size, count);
                size = required;
            }
            return Arrays.copyOf(collected, size);
        } finally {
            Arrays.fill(scratch, (byte) 0);
            Arrays.fill(collected, (byte) 0);
        }
    }
}
