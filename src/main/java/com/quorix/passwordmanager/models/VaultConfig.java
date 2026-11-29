package com.quorix.passwordmanager.models;

import java.time.Instant;

/**
 * Persisted vault cryptographic configuration and owner metadata.
 */
public class VaultConfig {

    private String ownerEmail;
    private String passwordHint;
    private String kdfAlgorithm;
    private int kdfIterations;
    private String kdfSaltBase64;
    private String wrappedDek;
    private Instant createdAt;
    private Instant updatedAt;

    public VaultConfig() {
    }

    public VaultConfig(String ownerEmail, String passwordHint, String kdfAlgorithm,
                       int kdfIterations, String kdfSaltBase64, String wrappedDek,
                       Instant createdAt, Instant updatedAt) {
        this.ownerEmail = ownerEmail;
        this.passwordHint = passwordHint;
        this.kdfAlgorithm = kdfAlgorithm;
        this.kdfIterations = kdfIterations;
        this.kdfSaltBase64 = kdfSaltBase64;
        this.wrappedDek = wrappedDek;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getOwnerEmail() {
        return ownerEmail;
    }

    public void setOwnerEmail(String ownerEmail) {
        this.ownerEmail = ownerEmail;
    }

    public String getPasswordHint() {
        return passwordHint;
    }

    public void setPasswordHint(String passwordHint) {
        this.passwordHint = passwordHint;
    }

    public String getKdfAlgorithm() {
        return kdfAlgorithm;
    }

    public void setKdfAlgorithm(String kdfAlgorithm) {
        this.kdfAlgorithm = kdfAlgorithm;
    }

    public int getKdfIterations() {
        return kdfIterations;
    }

    public void setKdfIterations(int kdfIterations) {
        this.kdfIterations = kdfIterations;
    }

    public String getKdfSaltBase64() {
        return kdfSaltBase64;
    }

    public void setKdfSaltBase64(String kdfSaltBase64) {
        this.kdfSaltBase64 = kdfSaltBase64;
    }

    public String getWrappedDek() {
        return wrappedDek;
    }

    public void setWrappedDek(String wrappedDek) {
        this.wrappedDek = wrappedDek;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
