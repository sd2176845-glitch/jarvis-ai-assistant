package com.jarvis.assistant;

import org.junit.Test;
import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class ContinuityBackupCodecTest {
    private static final char[] PASSWORD = "Roy-Continuity-Backup-2026".toCharArray();

    @Test public void encryptDecryptRoundTrip() throws Exception {
        byte[] original = "{\"notes\":\"owner-approved\",\"timeline\":[]}".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = ContinuityBackupCodec.encrypt(original, PASSWORD);
        assertFalse(Arrays.equals(original, encrypted));
        assertArrayEquals(original, ContinuityBackupCodec.decrypt(encrypted, PASSWORD));
    }

    @Test public void eachBackupUsesFreshRandomSaltAndIv() throws Exception {
        byte[] original = "same payload".getBytes(StandardCharsets.UTF_8);
        byte[] first = ContinuityBackupCodec.encrypt(original, PASSWORD);
        byte[] second = ContinuityBackupCodec.encrypt(original, PASSWORD);
        assertFalse(Arrays.equals(first, second));
    }

    @Test public void wrongPassphraseCannotDecrypt() throws Exception {
        byte[] encrypted = ContinuityBackupCodec.encrypt("private".getBytes(StandardCharsets.UTF_8), PASSWORD);
        try {
            ContinuityBackupCodec.decrypt(encrypted, "Wrong-Passphrase-2026".toCharArray());
            fail("Wrong passphrase must fail authentication.");
        } catch (javax.crypto.AEADBadTagException expected) {
            // Expected: AES-GCM authentication rejected the wrong passphrase.
        }
    }

    @Test public void modifiedCiphertextCannotDecrypt() throws Exception {
        byte[] encrypted = ContinuityBackupCodec.encrypt("private".getBytes(StandardCharsets.UTF_8), PASSWORD);
        encrypted[encrypted.length - 1] ^= 0x01;
        try {
            ContinuityBackupCodec.decrypt(encrypted, PASSWORD);
            fail("Modified backup must fail authentication.");
        } catch (javax.crypto.AEADBadTagException expected) {
            // Expected: tampering detected.
        }
    }

    @Test public void rejectsShortPassphrase() throws Exception {
        try {
            ContinuityBackupCodec.encrypt(new byte[]{1}, "short".toCharArray());
            fail("Short passphrase must be rejected.");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("12"));
        }
    }

    @Test public void rejectsWrongFileMagic() throws Exception {
        byte[] encrypted = ContinuityBackupCodec.encrypt(new byte[]{1, 2, 3}, PASSWORD);
        encrypted[0] = 'X';
        try {
            ContinuityBackupCodec.decrypt(encrypted, PASSWORD);
            fail("Unknown file magic must be rejected.");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("not a JARVIS"));
        }
    }

    @Test public void rejectsOversizedPlaintext() throws Exception {
        byte[] oversized = new byte[ContinuityBackupCodec.MAX_BACKUP_BYTES + 1];
        try {
            ContinuityBackupCodec.encrypt(oversized, PASSWORD);
            fail("Oversized backup must be rejected.");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("5 MB"));
        }
    }
}
