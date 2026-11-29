package com.quorix.passwordmanager.models;

import java.time.Instant;

/**
 * Vault credential folder/category (default or user-created).
 */
public class Category {

    private long id;
    private String name;
    private String description;
    private String iconName;
    private boolean defaultCategory;
    private Instant createdAt;
    private int credentialCount;

    public Category() {
    }

    public Category(long id, String name, String description, String iconName,
                    boolean defaultCategory, Instant createdAt) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.iconName = iconName;
        this.defaultCategory = defaultCategory;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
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

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public int getCredentialCount() {
        return credentialCount;
    }

    public void setCredentialCount(int credentialCount) {
        this.credentialCount = credentialCount;
    }

    @Override
    public String toString() {
        return name;
    }
}
