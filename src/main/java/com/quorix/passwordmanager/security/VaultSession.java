package com.quorix.passwordmanager.security;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Objects;

/**
 * Holds the active unlocked vault encryption key in memory and enforces locking cleanup.
 */
public class VaultSession {

    private SecretKey dataEncryptionKey;
    private String ownerEmail;
    private String passwordHint;
    private Instant unlockedAt;
    private Instant lastActivityAt;

    public synchronized boolean isUnlocked() {
        return dataEncryptionKey != null;
    }

    public synchronized void unlock(SecretKey dek, String ownerEmail, String passwordHint) {
        SecretKey nextDek = Objects.requireNonNull(dek, "DEK must not be null");
        if (this.dataEncryptionKey != null && this.dataEncryptionKey != nextDek) {
            CryptoService.wipeSecretKey(this.dataEncryptionKey);
        }
        this.dataEncryptionKey = nextDek;
        this.ownerEmail = ownerEmail;
        this.passwordHint = passwordHint;
        Instant now = Instant.now();
        this.unlockedAt = now;
        this.lastActivityAt = now;
    }

    public synchronized void updateKey(SecretKey newDek) {
        SecretKey nextDek = Objects.requireNonNull(newDek, "DEK must not be null");
        if (this.dataEncryptionKey != null && this.dataEncryptionKey != nextDek) {
            CryptoService.wipeSecretKey(this.dataEncryptionKey);
        }
        this.dataEncryptionKey = nextDek;
        this.lastActivityAt = Instant.now();
    }

    public synchronized SecretKey requireKey() {
        if (dataEncryptionKey == null) {
            throw new IllegalStateException("Vault is locked.");
        }
        return dataEncryptionKey;
    }

    public synchronized void touch() {
        if (dataEncryptionKey != null) {
            this.lastActivityAt = Instant.now();
        }
    }

    public synchronized Instant getLastActivityAt() {
        return lastActivityAt;
    }

    public synchronized Instant getUnlockedAt() {
        return unlockedAt;
    }

    public synchronized String getOwnerEmail() {
        return ownerEmail;
    }

    public synchronized String getPasswordHint() {
        return passwordHint;
    }

    public synchronized void lock() {
        if (dataEncryptionKey != null) {
            CryptoService.wipeSecretKey(dataEncryptionKey);
            dataEncryptionKey = null;
        }
        unlockedAt = null;
        lastActivityAt = null;
    }
}
