package com.jarvis.assistant;

/** Best-effort clearing for temporary credential and backup byte buffers. */
final class ContinuitySensitiveBuffer {
    private ContinuitySensitiveBuffer() { }

    static void wipe(char[] value) {
        if (value != null) java.util.Arrays.fill(value, (char) 0);
    }

    static void wipe(byte[] value) {
        if (value != null) java.util.Arrays.fill(value, (byte) 0);
    }
}
