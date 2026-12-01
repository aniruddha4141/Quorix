package com.quorix.passwordmanager.configuration;

import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Persisted user preferences for appearance, auto-lock, clipboard clearing, and backup metadata.
 */
public class AppSettings {

    private AppTheme theme = AppTheme.QUORIX_DARK;
    private int autoLockMinutes = 15;
    private int clipboardClearSeconds = 30;
    private boolean lockOnMinimize = true;
    private Instant lastBackupAt;
    private String lastBackupFilename;
    private boolean quickUnlockEnabled = false;
    private String dpapiWrappedDek = "";
    private boolean checkForUpdates = true;
    private boolean auditSkipAll = false;
    private Set<Long> auditSkippedIds = new HashSet<>();

    public AppSettings() {
    }

    public AppSettings(AppTheme theme, int autoLockMinutes, int clipboardClearSeconds,
                       boolean lockOnMinimize, Instant lastBackupAt, String lastBackupFilename) {
        this.theme = theme != null ? theme : AppTheme.QUORIX_DARK;
        this.autoLockMinutes = autoLockMinutes;
        this.clipboardClearSeconds = clipboardClearSeconds;
        this.lockOnMinimize = lockOnMinimize;
        this.lastBackupAt = lastBackupAt;
        this.lastBackupFilename = lastBackupFilename;
    }

    public AppTheme getTheme() {
        return theme;
    }

    public void setTheme(AppTheme theme) {
        this.theme = theme != null ? theme : AppTheme.QUORIX_DARK;
    }

    public int getAutoLockMinutes() {
        return autoLockMinutes;
    }

    public void setAutoLockMinutes(int autoLockMinutes) {
        this.autoLockMinutes = autoLockMinutes;
    }

    public int getClipboardClearSeconds() {
        return clipboardClearSeconds;
    }

    public void setClipboardClearSeconds(int clipboardClearSeconds) {
        this.clipboardClearSeconds = clipboardClearSeconds;
    }

    public boolean isLockOnMinimize() {
        return lockOnMinimize;
    }

    public void setLockOnMinimize(boolean lockOnMinimize) {
        this.lockOnMinimize = lockOnMinimize;
    }

    public Instant getLastBackupAt() {
        return lastBackupAt;
    }

    public void setLastBackupAt(Instant lastBackupAt) {
        this.lastBackupAt = lastBackupAt;
    }

    public String getLastBackupFilename() {
        return lastBackupFilename;
    }

    public void setLastBackupFilename(String lastBackupFilename) {
        this.lastBackupFilename = lastBackupFilename;
    }

    public boolean isQuickUnlockEnabled() {
        return quickUnlockEnabled;
    }

    public void setQuickUnlockEnabled(boolean quickUnlockEnabled) {
        this.quickUnlockEnabled = quickUnlockEnabled;
    }

    public String getDpapiWrappedDek() {
        return dpapiWrappedDek;
    }

    public void setDpapiWrappedDek(String dpapiWrappedDek) {
        this.dpapiWrappedDek = dpapiWrappedDek != null ? dpapiWrappedDek : "";
    }

    public boolean isCheckForUpdates() {
        return checkForUpdates;
    }

    public void setCheckForUpdates(boolean checkForUpdates) {
        this.checkForUpdates = checkForUpdates;
    }

    public boolean isAuditSkipAll() {
        return auditSkipAll;
    }

    public void setAuditSkipAll(boolean auditSkipAll) {
        this.auditSkipAll = auditSkipAll;
    }

    public Set<Long> getAuditSkippedIds() {
        return Collections.unmodifiableSet(auditSkippedIds);
    }

    public void setAuditSkippedIds(Set<Long> auditSkippedIds) {
        this.auditSkippedIds = auditSkippedIds != null ? new HashSet<>(auditSkippedIds) : new HashSet<>();
    }
}
