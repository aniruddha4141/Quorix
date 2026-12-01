package com.quorix.passwordmanager.repositories;

import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.configuration.AppTheme;
import com.quorix.passwordmanager.database.DatabaseManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * JDBC repository for persistent key-value application settings.
 */
public class SettingsRepository {

    private final DatabaseManager db;

    public SettingsRepository(DatabaseManager db) {
        this.db = db;
    }

    public AppSettings load() {
        Map<String, String> map = new HashMap<>();
        String sql = "SELECT setting_key, setting_value FROM app_settings";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getString("setting_key"), rs.getString("setting_value"));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load application settings.", e);
        }

        AppTheme theme = AppTheme.fromId(map.getOrDefault("theme", AppTheme.QUORIX_DARK.getId()));
        int autoLock = parseIntOrDefault(map.get("auto_lock_minutes"), 15);
        int clipboard = parseIntOrDefault(map.get("clipboard_clear_seconds"), 30);
        boolean lockOnMin = Boolean.parseBoolean(map.getOrDefault("lock_on_minimize", "true"));
        Instant lastBackupAt = null;
        String rawBackupAt = map.get("last_backup_at");
        if (rawBackupAt != null && !rawBackupAt.isBlank()) {
            try {
                lastBackupAt = Instant.parse(rawBackupAt);
            } catch (DateTimeParseException ignored) {
            }
        }
        String lastBackupFile = map.get("last_backup_filename");

        AppSettings settings = new AppSettings(theme, autoLock, clipboard, lockOnMin, lastBackupAt, lastBackupFile);
        settings.setQuickUnlockEnabled(Boolean.parseBoolean(map.getOrDefault("quick_unlock_enabled", "false")));
        settings.setDpapiWrappedDek(map.getOrDefault("dpapi_wrapped_dek", ""));
        settings.setCheckForUpdates(Boolean.parseBoolean(map.getOrDefault("check_for_updates", "true")));
        settings.setAuditSkipAll(Boolean.parseBoolean(map.getOrDefault("audit_skip_all", "false")));
        settings.setAuditSkippedIds(parseLongSet(map.get("audit_skipped_ids")));
        return settings;
    }

    public void save(AppSettings settings) {
        if (settings == null) {
            throw new IllegalArgumentException("Settings must not be null.");
        }
        try (Connection conn = db.openConnection()) {
            conn.setAutoCommit(false);
            try {
                upsert(conn, "theme", settings.getTheme().getId());
                upsert(conn, "auto_lock_minutes", Integer.toString(settings.getAutoLockMinutes()));
                upsert(conn, "clipboard_clear_seconds", Integer.toString(settings.getClipboardClearSeconds()));
                upsert(conn, "lock_on_minimize", Boolean.toString(settings.isLockOnMinimize()));
                upsert(conn, "quick_unlock_enabled", Boolean.toString(settings.isQuickUnlockEnabled()));
                upsert(conn, "dpapi_wrapped_dek", settings.getDpapiWrappedDek() != null ? settings.getDpapiWrappedDek() : "");
                upsert(conn, "check_for_updates", Boolean.toString(settings.isCheckForUpdates()));
                upsert(conn, "audit_skip_all", Boolean.toString(settings.isAuditSkipAll()));
                String skippedCsv = settings.getAuditSkippedIds().stream()
                        .sorted()
                        .map(String::valueOf)
                        .collect(Collectors.joining(","));
                upsert(conn, "audit_skipped_ids", skippedCsv);
                if (settings.getLastBackupAt() != null) {
                    upsert(conn, "last_backup_at", settings.getLastBackupAt().toString());
                } else {
                    deleteSetting(conn, "last_backup_at");
                }
                if (settings.getLastBackupFilename() != null) {
                    upsert(conn, "last_backup_filename", settings.getLastBackupFilename());
                } else {
                    deleteSetting(conn, "last_backup_filename");
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save application settings.", e);
        }
    }

    private void deleteSetting(Connection conn, String key) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM app_settings WHERE setting_key = ?")) {
            stmt.setString(1, key);
            stmt.executeUpdate();
        }
    }

    private void upsert(Connection conn, String key, String value) throws SQLException {
        String sql = """
                INSERT INTO app_settings (setting_key, setting_value) VALUES (?, ?)
                ON CONFLICT(setting_key) DO UPDATE SET setting_value = excluded.setting_value
                """;
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, key);
            stmt.setString(2, value);
            stmt.executeUpdate();
        }
    }

    private static int parseIntOrDefault(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static Set<Long> parseLongSet(String raw) {
        Set<Long> ids = new HashSet<>();
        if (raw == null || raw.isBlank()) {
            return ids;
        }
        for (String part : raw.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                try {
                    ids.add(Long.parseLong(trimmed));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return ids;
    }
}
