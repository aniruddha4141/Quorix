package com.quorix.passwordmanager.models;

import java.time.Instant;

/**
 * In-memory decrypted credential model. Sensitive fields are always encrypted at rest in SQLite.
 */
public class Credential {

    private long id;
    private String websiteName;
    private String websiteUrl;
    private String username;
    private String password;
    private String notes;
    private String totpSecret;
    private long categoryId;
    private String categoryName;
    private boolean favorite;
    private Instant createdAt;
    private Instant updatedAt;
    private Instant lastAccessedAt;

    public Credential() {
    }

    public Credential(long id, String websiteName, String websiteUrl, String username,
                      String password, String notes, long categoryId, String categoryName,
                      boolean favorite, Instant createdAt, Instant updatedAt, Instant lastAccessedAt) {
        this.id = id;
        this.websiteName = websiteName;
        this.websiteUrl = websiteUrl;
        this.username = username;
        this.password = password;
        this.notes = notes;
        this.categoryId = categoryId;
        this.categoryName = categoryName;
        this.favorite = favorite;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.lastAccessedAt = lastAccessedAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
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

    public boolean hasTotp() {
        return totpSecret != null && !totpSecret.isBlank();
    }

    public long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(long categoryId) {
        this.categoryId = categoryId;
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

    /**
     * Returns two-character initials for avatar badges (e.g. "GH" for GitHub).
     */
    public String getInitials() {
        if (websiteName == null || websiteName.isBlank()) {
            return "QX";
        }
        String trimmed = websiteName.trim();
        if (trimmed.toLowerCase(java.util.Locale.ROOT).startsWith("www.") && trimmed.length() > 4) {
            trimmed = trimmed.substring(4).trim();
        }
        if (trimmed.isEmpty()) {
            return "QX";
        }
        String[] words = trimmed.split("\\s+");
        if (words.length >= 2 && !words[0].isEmpty() && !words[1].isEmpty()) {
            return ("" + Character.toUpperCase(words[0].charAt(0))
                    + Character.toUpperCase(words[1].charAt(0)));
        }
        String clean = words[0].replaceAll("[^A-Za-z0-9]", "");
        if (clean.length() >= 2) {
            return clean.substring(0, 2).toUpperCase();
        }
        return clean.isEmpty() ? "QX" : clean.toUpperCase();
    }

    /**
     * Extracts clean host display from the URL (e.g. "https://github.com/..." -> "github.com").
     */
    public String getDisplayDomain() {
        if (websiteUrl == null || websiteUrl.isBlank()) {
            return "";
        }
        String cleaned = websiteUrl.trim()
                .replaceFirst("^https?://", "")
                .replaceFirst("^www\\.", "");
        int slash = cleaned.indexOf('/');
        return slash > 0 ? cleaned.substring(0, slash) : cleaned;
    }
}
