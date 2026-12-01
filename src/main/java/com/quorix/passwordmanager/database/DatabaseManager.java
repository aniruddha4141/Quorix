package com.quorix.passwordmanager.database;

import com.quorix.passwordmanager.configuration.AppPaths;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;

/**
 * Manages SQLite JDBC connections, automatic schema initialization, and default category seeding.
 */
public class DatabaseManager {

    public static final int CURRENT_SCHEMA_VERSION = 3;

    private final Path databasePath;
    private final String jdbcUrl;

    public DatabaseManager() {
        this(AppPaths.resolveDatabasePath());
    }

    public DatabaseManager(Path databasePath) {
        this.databasePath = databasePath.toAbsolutePath();
        AppPaths.ensureParentExists(this.databasePath);
        this.jdbcUrl = "jdbc:sqlite:" + this.databasePath;
    }

    public Path getDatabasePath() {
        return databasePath;
    }

    public Connection openConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
            stmt.execute("PRAGMA busy_timeout = 5000;");
            stmt.execute("PRAGMA synchronous = NORMAL;");
        } catch (SQLException e) {
            try {
                conn.close();
            } catch (SQLException closeEx) {
                e.addSuppressed(closeEx);
            }
            throw e;
        }
        return conn;
    }

    public void initialize() {
        try (Connection conn = openConnection()) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("PRAGMA journal_mode = WAL;");
            }
            conn.setAutoCommit(false);
            try {
                createSchema(conn);
                migrateSchema(conn);
                recordSchemaVersion(conn);
                seedDefaultCategories(conn);
                seedDefaultSettings(conn);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to initialize SQLite database at " + databasePath, e);
        }
    }

    private void createSchema(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS schema_version (
                        version INTEGER PRIMARY KEY,
                        applied_at TEXT NOT NULL
                    )
                    """);

            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS vault_config (
                        id INTEGER PRIMARY KEY CHECK (id = 1),
                        owner_email TEXT NOT NULL,
                        password_hint TEXT,
                        kdf_algorithm TEXT NOT NULL,
                        kdf_iterations INTEGER NOT NULL,
                        kdf_salt TEXT NOT NULL,
                        wrapped_dek TEXT NOT NULL,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                    """);

            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS categories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL UNIQUE,
                        description TEXT NOT NULL,
                        icon_name TEXT NOT NULL,
                        is_default INTEGER NOT NULL DEFAULT 0,
                        created_at TEXT NOT NULL
                    )
                    """);

            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS credentials (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        encrypted_website_name TEXT NOT NULL,
                        encrypted_website_url TEXT NOT NULL,
                        encrypted_username TEXT NOT NULL,
                        encrypted_password TEXT NOT NULL,
                        encrypted_notes TEXT NOT NULL,
                        encrypted_totp_secret TEXT NOT NULL DEFAULT '',
                        category_id INTEGER NOT NULL,
                        is_favorite INTEGER NOT NULL DEFAULT 0,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL,
                        last_accessed_at TEXT,
                        FOREIGN KEY (category_id) REFERENCES categories(id) ON UPDATE CASCADE
                    )
                    """);

            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS totp_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        encrypted_issuer TEXT NOT NULL,
                        encrypted_account TEXT NOT NULL,
                        encrypted_secret TEXT NOT NULL,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                    """);

            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS app_settings (
                        setting_key TEXT PRIMARY KEY,
                        setting_value TEXT NOT NULL
                    )
                    """);
        }
    }

    private void migrateSchema(Connection conn) throws SQLException {
        boolean hasTotpColumn = false;
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("PRAGMA table_info(credentials)")) {
            while (rs.next()) {
                if ("encrypted_totp_secret".equalsIgnoreCase(rs.getString("name"))) {
                    hasTotpColumn = true;
                    break;
                }
            }
        }
        if (!hasTotpColumn) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("ALTER TABLE credentials ADD COLUMN encrypted_totp_secret TEXT NOT NULL DEFAULT ''");
            }
        }
    }

    private void recordSchemaVersion(Connection conn) throws SQLException {
        String checkSql = "SELECT COUNT(*) FROM schema_version WHERE version = ?";
        try (PreparedStatement check = conn.prepareStatement(checkSql)) {
            check.setInt(1, CURRENT_SCHEMA_VERSION);
            try (ResultSet rs = check.executeQuery()) {
                if (rs.next() && rs.getInt(1) == 0) {
                    String insertSql = "INSERT INTO schema_version (version, applied_at) VALUES (?, ?)";
                    try (PreparedStatement insert = conn.prepareStatement(insertSql)) {
                        insert.setInt(1, CURRENT_SCHEMA_VERSION);
                        insert.setString(2, Instant.now().toString());
                        insert.executeUpdate();
                    }
                }
            }
        }
    }

    private void seedDefaultCategories(Connection conn) throws SQLException {
        List<String[]> defaults = List.of(
                new String[]{"Work", "Developer tools, cloud & SaaS", "work"},
                new String[]{"Banking", "Checking, cards & brokerage", "account_balance"},
                new String[]{"Email", "Personal & recovery inboxes", "mail"},
                new String[]{"Social Media", "Communities & social profiles", "forum"},
                new String[]{"Shopping", "Retailers & subscriptions", "shopping_bag"},
                new String[]{"Entertainment", "Streaming, music & gaming", "movie"},
                new String[]{"Other", "Utilities & miscellaneous", "inventory_2"}
        );

        String checkSql = "SELECT COUNT(*) FROM categories WHERE LOWER(name) = LOWER(?)";
        String insertSql = """
                INSERT INTO categories (name, description, icon_name, is_default, created_at)
                VALUES (?, ?, ?, 1, ?)
                """;
        String now = Instant.now().toString();

        for (String[] cat : defaults) {
            try (PreparedStatement check = conn.prepareStatement(checkSql)) {
                check.setString(1, cat[0]);
                try (ResultSet rs = check.executeQuery()) {
                    if (rs.next() && rs.getInt(1) == 0) {
                        try (PreparedStatement insert = conn.prepareStatement(insertSql)) {
                            insert.setString(1, cat[0]);
                            insert.setString(2, cat[1]);
                            insert.setString(3, cat[2]);
                            insert.setString(4, now);
                            insert.executeUpdate();
                        }
                    }
                }
            }
        }
    }

    private void seedDefaultSettings(Connection conn) throws SQLException {
        List<String[]> defaults = List.of(
                new String[]{"theme", "QUORIX_DARK"},
                new String[]{"auto_lock_minutes", "15"},
                new String[]{"clipboard_clear_seconds", "30"},
                new String[]{"lock_on_minimize", "true"},
                new String[]{"quick_unlock_enabled", "false"},
                new String[]{"check_for_updates", "true"}
        );
        String sql = "INSERT OR IGNORE INTO app_settings (setting_key, setting_value) VALUES (?, ?)";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (String[] entry : defaults) {
                stmt.setString(1, entry[0]);
                stmt.setString(2, entry[1]);
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }
}
