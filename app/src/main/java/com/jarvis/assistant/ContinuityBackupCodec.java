package com.jarvis.assistant;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Portable JARVIS continuity envelope.
 *
 * Uses PBKDF2-HMAC-SHA256 + AES-256-GCM. The passphrase is never stored.
 * This codec deliberately contains no account tokens or device-bound Keystore keys.
 */
public final class ContinuityBackupCodec {
    private static final byte[] MAGIC = new byte[]{'J', 'I', 'C', 'B'};
    private static final int VERSION = 1;
    private static final int ITERATIONS = 310_000;
    private static final int MIN_ITERATIONS = 200_000;
    private static final int MAX_ITERATIONS = 1_000_000;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BITS = 256;
    public static final int MAX_BACKUP_BYTES = 5 * 1024 * 1024;
    private static final int MAX_PASSPHRASE_CHARS = 128;

    private ContinuityBackupCodec() { }

    public static byte[] encrypt(byte[] plaintext, char[] passphrase) throws Exception {
        validateInputs(plaintext, passphrase);
        if (plaintext.length > MAX_BACKUP_BYTES) throw new IllegalArgumentException("Backup exceeds 5 MB.");

        byte[] salt = new byte[SALT_BYTES];
        byte[] iv = new byte[IV_BYTES];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(iv);

        byte[] header = buildHeader(ITERATIONS, salt, iv);
        byte[] keyBytes = null;
        byte[] ciphertext = null;
        try {
            // Keep derivation inside the protected scope so even KDF failures clear
            // the temporary salt/IV arrays allocated above.
            keyBytes = deriveKey(passphrase, salt, ITERATIONS);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyBytes, "AES"),
                    new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(header);
            ciphertext = cipher.doFinal(plaintext);
            ByteArrayOutputStream output = new ByteArrayOutputStream(header.length + ciphertext.length);
            output.write(header);
            output.write(ciphertext);
            return output.toByteArray();
        } finally {
            if (keyBytes != null) Arrays.fill(keyBytes, (byte) 0);
            if (ciphertext != null) Arrays.fill(ciphertext, (byte) 0);
            Arrays.fill(salt, (byte) 0);
            Arrays.fill(iv, (byte) 0);
            Arrays.fill(header, (byte) 0);
        }
    }

    public static byte[] decrypt(byte[] envelope, char[] passphrase) throws Exception {
        if (envelope == null || envelope.length < 4 + 1 + 4 + 1 + SALT_BYTES + 1 + IV_BYTES + 16
                || envelope.length > MAX_BACKUP_BYTES + 128) {
            throw new IllegalArgumentException("Backup file size or header is invalid.");
        }
        if (passphrase == null || passphrase.length < 12 || passphrase.length > MAX_PASSPHRASE_CHARS) {
            throw new IllegalArgumentException("Passphrase must contain 12–128 characters.");
        }

        ByteBuffer input = ByteBuffer.wrap(envelope);
        byte[] magic = new byte[4];
        input.get(magic);
        if (!Arrays.equals(MAGIC, magic)) throw new IllegalArgumentException("This is not a JARVIS continuity backup.");
        int version = input.get() & 0xff;
        if (version != VERSION) throw new IllegalArgumentException("Unsupported backup version.");
        int iterations = input.getInt();
        if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS) {
            throw new IllegalArgumentException("Backup security parameters are invalid.");
        }
        int saltLength = input.get() & 0xff;
        if (saltLength != SALT_BYTES || input.remaining() < saltLength + 1 + IV_BYTES + 16) {
            throw new IllegalArgumentException("Backup salt header is invalid.");
        }
        byte[] salt = new byte[saltLength];
        input.get(salt);
        int ivLength = input.get() & 0xff;
        if (ivLength != IV_BYTES || input.remaining() < ivLength + 16) {
            throw new IllegalArgumentException("Backup IV header is invalid.");
        }
        byte[] iv = new byte[ivLength];
        input.get(iv);
        int headerLength = input.position();
        byte[] header = Arrays.copyOfRange(envelope, 0, headerLength);
        byte[] ciphertext = Arrays.copyOfRange(envelope, headerLength, envelope.length);
        byte[] keyBytes = null;
        try {
            // Include KDF derivation in the cleanup scope: malformed provider/KDF
            // failures must not skip wiping temporary parsed header material.
            keyBytes = deriveKey(passphrase, salt, iterations);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, "AES"),
                    new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(header);
            byte[] plaintext = cipher.doFinal(ciphertext);
            if (plaintext.length > MAX_BACKUP_BYTES) {
                Arrays.fill(plaintext, (byte) 0);
                throw new IllegalArgumentException("Restored data exceeds 5 MB.");
            }
            return plaintext;
        } finally {
            if (keyBytes != null) Arrays.fill(keyBytes, (byte) 0);
            Arrays.fill(salt, (byte) 0);
            Arrays.fill(iv, (byte) 0);
            Arrays.fill(header, (byte) 0);
            Arrays.fill(ciphertext, (byte) 0);
        }
    }

    private static void validateInputs(byte[] plaintext, char[] passphrase) {
        if (plaintext == null) throw new IllegalArgumentException("Backup data is missing.");
        if (passphrase == null || passphrase.length < 12 || passphrase.length > MAX_PASSPHRASE_CHARS) {
            throw new IllegalArgumentException("Passphrase must contain 12–128 characters.");
        }
    }

    private static byte[] buildHeader(int iterations, byte[] salt, byte[] iv) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.write(MAGIC);
        out.writeByte(VERSION);
        out.writeInt(iterations);
        out.writeByte(salt.length);
        out.write(salt);
        out.writeByte(iv.length);
        out.write(iv);
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] deriveKey(char[] passphrase, byte[] salt, int iterations) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(passphrase, salt, iterations, KEY_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
