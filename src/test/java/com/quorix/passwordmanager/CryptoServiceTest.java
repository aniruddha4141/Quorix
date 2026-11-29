package com.quorix.passwordmanager;

import com.quorix.passwordmanager.security.CryptoException;
import com.quorix.passwordmanager.security.CryptoService;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class CryptoServiceTest {

    private final CryptoService crypto = new CryptoService();

    @Test
    void encryptAndDecryptRoundTripWithUniqueNonces() {
        SecretKey key = crypto.generateDataEncryptionKey();
        String secret = "Correct-Horse-Battery-Staple-92!";

        String c1 = crypto.encrypt(secret, key, "cred:password");
        String c2 = crypto.encrypt(secret, key, "cred:password");

        assertNotEquals(c1, c2, "Each encryption must use a fresh unique nonce");
        assertTrue(c1.startsWith("v1:"));
        assertEquals(secret, crypto.decrypt(c1, key, "cred:password"));
        assertEquals(secret, crypto.decrypt(c2, key, "cred:password"));
    }

    @Test
    void tamperedCiphertextIsRejected() {
        SecretKey key = crypto.generateDataEncryptionKey();
        String encrypted = crypto.encrypt("TopSecret!99", key, "cred:password");
        String[] parts = encrypted.split(":");
        assertEquals(3, parts.length);

        byte[] cipherBytes = Base64.getDecoder().decode(parts[2]);
        cipherBytes[0] ^= 0x01; // flip 1 bit
        String tampered = parts[0] + ":" + parts[1] + ":" + Base64.getEncoder().encodeToString(cipherBytes);

        assertThrows(CryptoException.class, () -> crypto.decrypt(tampered, key, "cred:password"));
    }

    @Test
    void wrongAssociatedDataOrWrongKeyIsRejected() {
        SecretKey key1 = crypto.generateDataEncryptionKey();
        SecretKey key2 = crypto.generateDataEncryptionKey();
        String encrypted = crypto.encrypt("MySecretPass", key1, "cred:password");

        assertThrows(CryptoException.class, () -> crypto.decrypt(encrypted, key1, "cred:notes"));
        assertThrows(CryptoException.class, () -> crypto.decrypt(encrypted, key2, "cred:password"));
    }

    @Test
    void pbkdf2KeyWrapAndUnwrapAuthentication() {
        byte[] salt = crypto.generateSalt();
        char[] master = "Obsidian-Vault-Master-2026".toCharArray();
        char[] wrong = "Wrong-Master-Password".toCharArray();

        SecretKey kek = crypto.deriveKey(master, salt, 50_000);
        SecretKey wrongKek = crypto.deriveKey(wrong, salt, 50_000);
        SecretKey dek = crypto.generateDataEncryptionKey();

        String wrapped = crypto.wrapDataKey(dek, kek);
        SecretKey unwrapped = crypto.unwrapDataKey(wrapped, kek);
        assertArrayEquals(dek.getEncoded(), unwrapped.getEncoded());

        assertThrows(CryptoException.class, () -> crypto.unwrapDataKey(wrapped, wrongKek));
    }
}
