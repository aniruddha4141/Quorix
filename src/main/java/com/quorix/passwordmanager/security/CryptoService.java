package com.quorix.passwordmanager.security;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;

/**
 * Cryptographic engine providing AES-256-GCM authenticated encryption and
 * PBKDF2-HMAC-SHA256 key derivation with versioned ciphertext formatting.
 *
 * <p><strong>Versioned ciphertext format:</strong> {@code v1:<base64-nonce>:<base64-ciphertext-with-tag>}</p>
 *
 * <p><strong>Java memory-management limitation:</strong> While {@code char[]} passphrases and raw
 * {@code byte[]} key buffers are explicitly zeroed via {@code Arrays.fill} after use,
 * {@link java.lang.String} instances returned for UI binding are immutable and managed by the JVM
 * garbage collector until reclaimed. Sensitive byte arrays and {@code SecretKey} wrappers are
 * minimized in lifetime and wiped on vault lock.</p>
 */
public class CryptoService {

    public static final String FORMAT_VERSION = "v1";
    public static final String KDF_ALGORITHM = "PBKDF2WithHmacSHA256";
    public static final String CIPHER_TRANSFORMATION = "AES/GCM/NoPadding";
    public static final int DEFAULT_PBKDF2_ITERATIONS = 310_000;
    public static final int KEY_LENGTH_BITS = 256;
    public static final int KEY_LENGTH_BYTES = 32;
    public static final int SALT_LENGTH_BYTES = 16;
    public static final int GCM_NONCE_LENGTH_BYTES = 12;
    public static final int GCM_TAG_LENGTH_BITS = 128;

    private static final String DEK_WRAP_AAD = "quorix:dek:v1";

    private final SecureRandom secureRandom;

    public CryptoService() {
        this.secureRandom = new SecureRandom();
    }

    public byte[] generateRandomBytes(int length) {
        byte[] bytes = new byte[length];
        secureRandom.nextBytes(bytes);
        return bytes;
    }

    public byte[] generateSalt() {
        return generateRandomBytes(SALT_LENGTH_BYTES);
    }

    public SecretKey generateDataEncryptionKey() {
        byte[] keyBytes = generateRandomBytes(KEY_LENGTH_BYTES);
        try {
            return createAesKey(keyBytes);
        } finally {
            Arrays.fill(keyBytes, (byte) 0);
        }
    }

    /**
     * Derives a 256-bit AES Key Encryption Key (KEK) from a master password and salt.
     */
    public SecretKey deriveKey(char[] password, byte[] salt, int iterations) {
        if (password == null || password.length == 0) {
            throw new CryptoException("Password must not be empty.");
        }
        if (salt == null || salt.length < 16) {
            throw new CryptoException("Salt must be at least 16 bytes.");
        }
        if (iterations < 10_000) {
            throw new CryptoException("PBKDF2 iteration count is below minimum security threshold.");
        }
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS);
        byte[] derived = null;
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(KDF_ALGORITHM);
            derived = factory.generateSecret(spec).getEncoded();
            return createAesKey(derived);
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Failed to derive cryptographic key.", e);
        } finally {
            spec.clearPassword();
            if (derived != null) {
                Arrays.fill(derived, (byte) 0);
            }
        }
    }

    /**
     * Wraps (encrypts) the vault's Data Encryption Key (DEK) using the master-derived KEK.
     * Authenticated decryption with AES-256-GCM serves as both master password verification
     * and DEK recovery.
     */
    public String wrapDataKey(SecretKey dek, SecretKey kek) {
        Objects.requireNonNull(dek, "DEK is required");
        Objects.requireNonNull(kek, "KEK is required");
        byte[] rawDek = dek.getEncoded();
        if (rawDek == null || rawDek.length != KEY_LENGTH_BYTES) {
            throw new CryptoException("Invalid DEK key material.");
        }
        try {
            return encryptBytes(rawDek, kek, DEK_WRAP_AAD);
        } finally {
            Arrays.fill(rawDek, (byte) 0);
        }
    }

    /**
     * Unwraps (decrypts and authenticates) the vault's DEK using the master-derived KEK.
     * Throws {@link CryptoException} if the master password is incorrect or data was tampered.
     */
    public SecretKey unwrapDataKey(String wrappedDek, SecretKey kek) {
        Objects.requireNonNull(kek, "KEK is required");
        byte[] rawDek = null;
        try {
            rawDek = decryptToBytes(wrappedDek, kek, DEK_WRAP_AAD);
            if (rawDek.length != KEY_LENGTH_BYTES) {
                throw new CryptoException("Unwrapped key has unexpected length.");
            }
            return createAesKey(rawDek);
        } finally {
            if (rawDek != null) {
                Arrays.fill(rawDek, (byte) 0);
            }
        }
    }

    public String encrypt(String plaintext, SecretKey key) {
        return encrypt(plaintext, key, null);
    }

    public String encrypt(String plaintext, SecretKey key, String associatedData) {
        String safeText = plaintext == null ? "" : plaintext;
        byte[] plainBytes = safeText.getBytes(StandardCharsets.UTF_8);
        try {
            return encryptBytes(plainBytes, key, associatedData);
        } finally {
            Arrays.fill(plainBytes, (byte) 0);
        }
    }

    public String decrypt(String encryptedPayload, SecretKey key) {
        return decrypt(encryptedPayload, key, null);
    }

    public String decrypt(String encryptedPayload, SecretKey key, String associatedData) {
        byte[] plainBytes = decryptToBytes(encryptedPayload, key, associatedData);
        try {
            return new String(plainBytes, StandardCharsets.UTF_8);
        } finally {
            Arrays.fill(plainBytes, (byte) 0);
        }
    }

    public String encryptBytes(byte[] plaintext, SecretKey key, String associatedData) {
        Objects.requireNonNull(plaintext, "Plaintext bytes are required");
        Objects.requireNonNull(key, "Encryption key is required");
        byte[] nonce = generateRandomBytes(GCM_NONCE_LENGTH_BYTES);
        try {
            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce));
            if (associatedData != null && !associatedData.isEmpty()) {
                cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
            }
            byte[] cipherBytes = cipher.doFinal(plaintext);
            Base64.Encoder encoder = Base64.getEncoder();
            return FORMAT_VERSION + ":" + encoder.encodeToString(nonce) + ":" + encoder.encodeToString(cipherBytes);
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Encryption failed.", e);
        } finally {
            Arrays.fill(nonce, (byte) 0);
        }
    }

    public byte[] decryptToBytes(String encryptedPayload, SecretKey key, String associatedData) {
        if (encryptedPayload == null || encryptedPayload.isBlank()) {
            throw new CryptoException("Encrypted payload is missing.");
        }
        Objects.requireNonNull(key, "Decryption key is required");
        String[] parts = encryptedPayload.split(":", -1);
        if (parts.length != 3) {
            throw new CryptoException("Unsupported or malformed ciphertext format.");
        }
        if (!FORMAT_VERSION.equals(parts[0])) {
            throw new CryptoException("Unsupported encryption version: " + parts[0]);
        }

        byte[] nonce;
        byte[] cipherBytes;
        try {
            Base64.Decoder decoder = Base64.getDecoder();
            nonce = decoder.decode(parts[1]);
            cipherBytes = decoder.decode(parts[2]);
        } catch (IllegalArgumentException e) {
            throw new CryptoException("Malformed Base64 encoding in ciphertext.", e);
        }

        if (nonce.length != GCM_NONCE_LENGTH_BYTES) {
            throw new CryptoException("Invalid GCM nonce length.");
        }

        try {
            Cipher cipher = Cipher.getInstance(CIPHER_TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, nonce));
            if (associatedData != null && !associatedData.isEmpty()) {
                cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
            }
            return cipher.doFinal(cipherBytes);
        } catch (AEADBadTagException e) {
            throw new CryptoException("Authentication failed: invalid credentials or tampered data.", e);
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Decryption failed.", e);
        } finally {
            Arrays.fill(nonce, (byte) 0);
        }
    }

    /**
     * Creates a destroyable AES {@link SecretKey} whose {@code destroy()} method zeros the raw key bytes.
     */
    public static SecretKey createAesKey(byte[] keyBytes) {
        Objects.requireNonNull(keyBytes, "Key bytes must not be null");
        if (keyBytes.length == 0) {
            throw new IllegalArgumentException("Key bytes must not be empty");
        }
        return new DestroyableAesKey(keyBytes);
    }

    /**
     * Best-effort wipe for raw key bytes if exposed.
     */
    public static void wipeSecretKey(SecretKey key) {
        if (key == null) {
            return;
        }
        try {
            key.destroy();
        } catch (Exception ignored) {
            // Non-destroyable SecretKey implementations (e.g., SecretKeySpec) do not support destroy()
        }
    }

    /**
     * Destroyable AES {@link SecretKey} wrapper that explicitly zeros its backing byte array on {@link #destroy()}.
     */
    private static final class DestroyableAesKey implements SecretKey {
        private final byte[] keyBytes;
        private volatile boolean destroyed;

        private DestroyableAesKey(byte[] rawKey) {
            this.keyBytes = rawKey.clone();
        }

        @Override
        public String getAlgorithm() {
            return "AES";
        }

        @Override
        public String getFormat() {
            return "RAW";
        }

        @Override
        public byte[] getEncoded() {
            if (destroyed) {
                throw new IllegalStateException("SecretKey has been destroyed.");
            }
            return keyBytes.clone();
        }

        @Override
        public void destroy() {
            if (!destroyed) {
                Arrays.fill(keyBytes, (byte) 0);
                destroyed = true;
            }
        }

        @Override
        public boolean isDestroyed() {
            return destroyed;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof SecretKey other) || destroyed || other.isDestroyed()) {
                return false;
            }
            if (!"AES".equalsIgnoreCase(other.getAlgorithm())) {
                return false;
            }
            byte[] otherBytes = other.getEncoded();
            if (otherBytes == null) {
                return false;
            }
            try {
                return MessageDigest.isEqual(keyBytes, otherBytes);
            } finally {
                Arrays.fill(otherBytes, (byte) 0);
            }
        }

        @Override
        public int hashCode() {
            if (destroyed) {
                return 0;
            }
            return Arrays.hashCode(keyBytes) ^ "AES".hashCode();
        }
    }
}
