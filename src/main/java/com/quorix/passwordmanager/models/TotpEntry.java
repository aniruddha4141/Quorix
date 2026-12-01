package com.quorix.passwordmanager.models;

import java.time.Instant;

/**
 * Standalone encrypted 2FA / TOTP authenticator entry stored in {@code totp_entries}.
 */
public class TotpEntry {

    private long id;
    private String issuer;
    private String accountName;
    private String secret;
    private Instant createdAt;
    private Instant updatedAt;

    public TotpEntry() {
    }

    public TotpEntry(long id, String issuer, String accountName, String secret,
                     Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.issuer = issuer;
        this.accountName = accountName;
        this.secret = secret;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getAccountName() {
        return accountName;
    }

    public void setAccountName(String accountName) {
        this.accountName = accountName;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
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
