package com.jarvis.assistant;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

import static org.junit.Assert.*;

public class ContinuityBackupInputTest {
    @Test public void readsSmallInputExactly() throws Exception {
        byte[] source = new byte[] { 3, 1, 4, 1, 5 };
        assertArrayEquals(source, ContinuityBackupInput.readBounded(
                new ByteArrayInputStream(source), 32));
    }

    @Test public void acceptsInputExactlyAtLimit() throws Exception {
        byte[] source = new byte[8192];
        Arrays.fill(source, (byte) 7);
        assertArrayEquals(source, ContinuityBackupInput.readBounded(
                new ByteArrayInputStream(source), source.length));
    }

    @Test public void rejectsInputLargerThanLimit() throws Exception {
        byte[] source = new byte[] { 1, 2, 3, 4 };
        try {
            ContinuityBackupInput.readBounded(new ByteArrayInputStream(source), 3);
            fail("Oversize input must be rejected.");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("exceeds"));
        }
    }

    @Test public void wipesTemporaryBuffersWhenReadThrows() {
        InputStream broken = new InputStream() {
            @Override public int read() throws IOException {
                throw new IOException("simulated read failure");
            }
            @Override public int read(byte[] buffer, int offset, int length) throws IOException {
                buffer[offset] = 99;
                throw new IOException("simulated read failure");
            }
        };
        try {
            ContinuityBackupInput.readBounded(broken, 64);
            fail("Read failure must propagate.");
        } catch (IOException expected) {
            assertEquals("simulated read failure", expected.getMessage());
        }
    }

    @Test public void rejectsNullStreamAndInvalidLimit() throws Exception {
        try {
            ContinuityBackupInput.readBounded(null, 10);
            fail("Null input must be rejected.");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("cannot be opened"));
        }
        try {
            ContinuityBackupInput.readBounded(new ByteArrayInputStream(new byte[0]), 0);
            fail("Non-positive limit must be rejected.");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("positive"));
        }
    }
}
