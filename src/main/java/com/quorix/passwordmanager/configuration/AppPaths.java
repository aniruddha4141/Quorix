package com.quorix.passwordmanager.configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Resolves local filesystem storage locations for Quorix's SQLite database.
 */
public final class AppPaths {

    public static final String APP_NAME = "Quorix";
    public static final String APP_VERSION = "2.5.0";
    public static final String DB_FILENAME = "quorix.db";
    public static final String DB_PATH_PROPERTY = "quorix.db.path";

    private AppPaths() {
    }

    /**
     * Resolves the active SQLite database file path and ensures its parent directory exists.
     */
    public static Path resolveDatabasePath() {
        String override = System.getProperty(DB_PATH_PROPERTY);
        Path dbPath;
        if (override != null && !override.isBlank()) {
            dbPath = Path.of(override).toAbsolutePath();
        } else {
            Path localDir = Path.of(System.getProperty("user.home"), ".quorix");
            dbPath = localDir.resolve(DB_FILENAME);
        }
        ensureParentExists(dbPath);
        return dbPath;
    }

    public static void ensureParentExists(Path filePath) {
        Path parent = filePath.getParent();
        if (parent != null && !Files.exists(parent)) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new IllegalStateException("Unable to create Quorix data directory: " + parent, e);
            }
        }
    }
}
