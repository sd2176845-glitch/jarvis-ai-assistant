package com.jarvis.assistant;

import org.junit.Test;
import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class ContinuityBackupCodecTest {
    private static final char[] PASSWORD = "Roy-Continuity-Backup-2026".toCharArray();

    @Test public void encryptionAndDecryptionDoNotMutateCallerOwnedInputs() throws Exception {
        byte[] plain = "owner-approved memory".getBytes(StandardCharsets.UTF_8);
        byte[] originalPlain = Arrays.copyOf(plain, plain.length);
        char[] password = "Owner-Backup-Passphrase-2026".toCharArray();
        char[] originalPassword = Arrays.copyOf(password, password.length);

        byte[] encrypted = ContinuityBackupCodec.encrypt(plain, password);
        assertArrayEquals(originalPlain, plain);
        assertArrayEquals(originalPassword, password);

        byte[] restored = ContinuityBackupCodec.decrypt(encrypted, password);
        assertArrayEquals(originalPlain, restored);
        assertArrayEquals(originalPassword, password);
    }

    @Test public void rejectsOverlongPassphraseWithoutMutatingIt() throws Exception {
        char[] password = new char[129];
        Arrays.fill(password, 'x');
        char[] before = Arrays.copyOf(password, password.length);
        try {
            ContinuityBackupCodec.encrypt(new byte[]{1}, password);
            fail("Overlong passphrase must be rejected.");
        } catch (IllegalArgumentException expected) {
            assertArrayEquals(before, password);
        }
    }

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

    @Test public void rejectsTruncatedAndUnsupportedVersionHeaders() throws Exception {
        byte[] valid = ContinuityBackupCodec.encrypt("payload".getBytes(StandardCharsets.UTF_8), PASSWORD);
        byte[] truncated = Arrays.copyOf(valid, 10);
        try {
            ContinuityBackupCodec.decrypt(truncated, PASSWORD);
            fail("Truncated header must be rejected.");
        } catch (IllegalArgumentException expected) { }

        byte[] unsupported = Arrays.copyOf(valid, valid.length);
        unsupported[4] = 2;
        try {
            ContinuityBackupCodec.decrypt(unsupported, PASSWORD);
            fail("Unsupported envelope version must be rejected.");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("version"));
        }
    }

    @Test public void rejectsKdfIterationsOutsideSafeBoundsBeforeDerivation() throws Exception {
        byte[] valid = ContinuityBackupCodec.encrypt("payload".getBytes(StandardCharsets.UTF_8), PASSWORD);
        byte[] tooFew = Arrays.copyOf(valid, valid.length);
        tooFew[5] = 0;
        tooFew[6] = 0;
        tooFew[7] = 0;
        tooFew[8] = 1;
        byte[] tooMany = Arrays.copyOf(valid, valid.length);
        tooMany[5] = 0x7f;
        tooMany[6] = (byte) 0xff;
        tooMany[7] = (byte) 0xff;
        tooMany[8] = (byte) 0xff;

        for (byte[] malformed : new byte[][]{tooFew, tooMany}) {
            try {
                ContinuityBackupCodec.decrypt(malformed, PASSWORD);
                fail("Out-of-range KDF work factor must be rejected.");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("security parameters"));
            }
        }
    }

    @Test public void rejectsInvalidSaltAndIvLengthFields() throws Exception {
        byte[] valid = ContinuityBackupCodec.encrypt("payload".getBytes(StandardCharsets.UTF_8), PASSWORD);
        byte[] badSaltLength = Arrays.copyOf(valid, valid.length);
        badSaltLength[9] = 15;
        try {
            ContinuityBackupCodec.decrypt(badSaltLength, PASSWORD);
            fail("Invalid salt length must be rejected.");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("salt"));
        }

        byte[] badIvLength = Arrays.copyOf(valid, valid.length);
        badIvLength[26] = 11;
        try {
            ContinuityBackupCodec.decrypt(badIvLength, PASSWORD);
            fail("Invalid IV length must be rejected.");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("IV"));
        }
    }


    @Test public void rejectsEveryTruncatedEnvelopeAndMissingAuthenticationTag() throws Exception {
        byte[] valid = ContinuityBackupCodec.encrypt(
                "payload".getBytes(StandardCharsets.UTF_8), PASSWORD);
        int headerLength = 39;
        for (int length = 0; length <= headerLength + 16; length++) {
            byte[] truncated = Arrays.copyOf(valid, length);
            try {
                ContinuityBackupCodec.decrypt(truncated, PASSWORD);
                fail("Truncated envelope of length " + length + " must be rejected.");
            } catch (Exception expected) {
                // Either malformed structure or failed authentication; no restore is possible.
            }
        }
    }

    @Test public void authenticatedHeaderBytesCannotBeModified() throws Exception {
        byte[] valid = ContinuityBackupCodec.encrypt(
                "payload".getBytes(StandardCharsets.UTF_8), PASSWORD);
        for (int offset : new int[]{10, 27}) {
            byte[] modified = Arrays.copyOf(valid, valid.length);
            modified[offset] ^= 0x01;
            try {
                ContinuityBackupCodec.decrypt(modified, PASSWORD);
                fail("Authenticated header modification must fail.");
            } catch (javax.crypto.AEADBadTagException expected) {
                // Header is authenticated as AES-GCM additional data.
            }
        }
    }
}
