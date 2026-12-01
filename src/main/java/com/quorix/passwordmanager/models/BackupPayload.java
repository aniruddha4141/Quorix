package com.quorix.passwordmanager.models;

import java.time.Instant;
import java.util.List;

/**
 * Plaintext structure serialized inside an AES-256-GCM encrypted {@code .quorixvault} backup envelope.
 */
public class BackupPayload {

    public static final int CURRENT_BACKUP_VERSION = 1;

    private int formatVersion = CURRENT_BACKUP_VERSION;
    private Instant exportedAt;
    private String ownerEmail;
    private List<BackupCategory> categories;
    private List<BackupCredential> credentials;
    private List<BackupTotpEntry> totpEntries;

    public BackupPayload() {
    }

    public int getFormatVersion() {
        return formatVersion;
    }

    public void setFormatVersion(int formatVersion) {
        this.formatVersion = formatVersion;
    }

    public Instant getExportedAt() {
        return exportedAt;
    }

    public void setExportedAt(Instant exportedAt) {
        this.exportedAt = exportedAt;
    }

    public String getOwnerEmail() {
        return ownerEmail;
    }

    public void setOwnerEmail(String ownerEmail) {
        this.ownerEmail = ownerEmail;
    }

    public List<BackupCategory> getCategories() {
        return categories;
    }

    public void setCategories(List<BackupCategory> categories) {
        this.categories = categories;
    }

    public List<BackupCredential> getCredentials() {
        return credentials;
    }

    public void setCredentials(List<BackupCredential> credentials) {
        this.credentials = credentials;
    }

    public List<BackupTotpEntry> getTotpEntries() {
        return totpEntries;
    }

    public void setTotpEntries(List<BackupTotpEntry> totpEntries) {
        this.totpEntries = totpEntries;
    }

    public static class BackupCategory {
        private String name;
        private String description;
        private String iconName;
        private boolean defaultCategory;

        public BackupCategory() {
        }

        public BackupCategory(String name, String description, String iconName, boolean defaultCategory) {
            this.name = name;
            this.description = description;
            this.iconName = iconName;
            this.defaultCategory = defaultCategory;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public String getIconName() {
            return iconName;
        }

        public void setIconName(String iconName) {
            this.iconName = iconName;
        }

        public boolean isDefaultCategory() {
            return defaultCategory;
        }

        public void setDefaultCategory(boolean defaultCategory) {
            this.defaultCategory = defaultCategory;
        }
    }

    public static class BackupCredential {
        private String websiteName;
        private String websiteUrl;
        private String username;
        private String password;
        private String notes;
        private String totpSecret;
        private String categoryName;
        private boolean favorite;
        private Instant createdAt;
        private Instant updatedAt;
        private Instant lastAccessedAt;

        public BackupCredential() {
        }

        public String getWebsiteName() {
            return websiteName;
        }

        public void setWebsiteName(String websiteName) {
            this.websiteName = websiteName;
        }

        public String getWebsiteUrl() {
            return websiteUrl;
        }

        public void setWebsiteUrl(String websiteUrl) {
            this.websiteUrl = websiteUrl;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getNotes() {
            return notes;
        }

        public void setNotes(String notes) {
            this.notes = notes;
        }

        public String getTotpSecret() {
            return totpSecret;
        }

        public void setTotpSecret(String totpSecret) {
            this.totpSecret = totpSecret;
        }

        public String getCategoryName() {
            return categoryName;
        }

        public void setCategoryName(String categoryName) {
            this.categoryName = categoryName;
        }

        public boolean isFavorite() {
            return favorite;
        }

        public void setFavorite(boolean favorite) {
            this.favorite = favorite;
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

        public Instant getLastAccessedAt() {
            return lastAccessedAt;
        }

        public void setLastAccessedAt(Instant lastAccessedAt) {
            this.lastAccessedAt = lastAccessedAt;
        }
    }

    public static class BackupTotpEntry {
        private String issuer;
        private String accountName;
        private String secret;
        private Instant createdAt;
        private Instant updatedAt;

        public BackupTotpEntry() {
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
}
