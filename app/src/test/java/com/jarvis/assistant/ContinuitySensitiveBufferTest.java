package com.jarvis.assistant;

import org.junit.Test;
import static org.junit.Assert.*;

public class ContinuitySensitiveBufferTest {
    @Test public void wipesCharacterBuffers() {
        char[] value = "temporary-passphrase".toCharArray();
        ContinuitySensitiveBuffer.wipe(value);
        for (char character : value) assertEquals(0, character);
    }

    @Test public void wipesByteBuffers() {
        byte[] value = new byte[] { 1, 2, 3, 4 };
        ContinuitySensitiveBuffer.wipe(value);
        for (byte item : value) assertEquals(0, item);
    }

    @Test public void acceptsNullBuffers() {
        ContinuitySensitiveBuffer.wipe((char[]) null);
        ContinuitySensitiveBuffer.wipe((byte[]) null);
    }
}
