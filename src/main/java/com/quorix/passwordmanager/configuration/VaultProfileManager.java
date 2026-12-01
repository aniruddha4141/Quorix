package com.quorix.passwordmanager.configuration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages multiple isolated user vault profiles on a single device.
 * Each profile has its own encrypted SQLite database and Master Password.
 */
public class VaultProfileManager {

    public static class VaultProfile {
        private String id;
        private String displayName;
        private String dbPath;
        private Instant createdAt;

        public VaultProfile() {
        }

        public VaultProfile(String id, String displayName, String dbPath, Instant createdAt) {
            this.id = id;
            this.displayName = displayName;
            this.dbPath = dbPath;
            this.createdAt = createdAt;
        }

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getDisplayName() {
            return displayName;
        }

        public void setDisplayName(String displayName) {
            this.displayName = displayName;
        }

        public String getDbPath() {
            return dbPath;
        }

        public void setDbPath(String dbPath) {
            this.dbPath = dbPath;
        }

        public Instant getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(Instant createdAt) {
            this.createdAt = createdAt;
        }

        @Override
        public String toString() {
            return displayName != null && !displayName.isBlank() ? displayName : "Quorix User";
        }
    }

    public static class ProfileRegistry {
        private String activeProfileId;
        private List<VaultProfile> profiles = new ArrayList<>();

        public ProfileRegistry() {
        }

        public String getActiveProfileId() {
            return activeProfileId;
        }

        public void setActiveProfileId(String activeProfileId) {
            this.activeProfileId = activeProfileId;
        }

        public List<VaultProfile> getProfiles() {
            return profiles;
        }

        public void setProfiles(List<VaultProfile> profiles) {
            this.profiles = profiles != null ? profiles : new ArrayList<>();
        }
    }

    private final Path rootDir;
    private final Path registryFile;
    private final ObjectMapper mapper;

    public VaultProfileManager() {
        this(Path.of(System.getProperty("user.home"), ".quorix"));
    }

    public VaultProfileManager(Path rootDir) {
        this.rootDir = rootDir.toAbsolutePath();
        this.registryFile = this.rootDir.resolve("profiles.json");
        this.mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    public Path resolveInitialDatabasePath() {
        String override = System.getProperty(AppPaths.DB_PATH_PROPERTY);
        if (override != null && !override.isBlank()) {
            Path dbPath = Path.of(override).toAbsolutePath();
            AppPaths.ensureParentExists(dbPath);
            return dbPath;
        }
        Optional<VaultProfile> active = getActiveProfile();
        if (active.isPresent()) {
            Path dbPath = Path.of(active.get().getDbPath()).toAbsolutePath();
            AppPaths.ensureParentExists(dbPath);
            return dbPath;
        }
        Path legacyDb = rootDir.resolve(AppPaths.DB_FILENAME);
        AppPaths.ensureParentExists(legacyDb);
        return legacyDb;
    }

    public synchronized List<VaultProfile> listProfiles() {
        ProfileRegistry reg = loadOrMigrateRegistry();
        return List.copyOf(reg.getProfiles());
    }

    public synchronized Optional<VaultProfile> getActiveProfile() {
        ProfileRegistry reg = loadOrMigrateRegistry();
        if (reg.getProfiles().isEmpty()) {
            return Optional.empty();
        }
        for (VaultProfile p : reg.getProfiles()) {
            if (p.getId().equals(reg.getActiveProfileId())) {
                return Optional.of(p);
            }
        }
        return Optional.of(reg.getProfiles().get(0));
    }

    public synchronized void setActiveProfile(String profileId) {
        ProfileRegistry reg = loadOrMigrateRegistry();
        boolean found = reg.getProfiles().stream().anyMatch(p -> p.getId().equals(profileId));
        if (!found) {
            throw new IllegalArgumentException("Profile not found: " + profileId);
        }
        reg.setActiveProfileId(profileId);
        saveRegistry(reg);
    }

    public synchronized VaultProfile registerOrUpdateProfile(String displayName, Path dbPath) {
        ProfileRegistry reg = loadOrMigrateRegistry();
        String normalizedDb = dbPath.toAbsolutePath().toString();
        String cleanName = sanitizeName(displayName);
        for (VaultProfile existing : reg.getProfiles()) {
            if (Path.of(existing.getDbPath()).toAbsolutePath().toString().equalsIgnoreCase(normalizedDb)) {
                existing.setDisplayName(cleanName);
                reg.setActiveProfileId(existing.getId());
                saveRegistry(reg);
                return existing;
            }
        }
        String id = generateUniqueId(cleanName, reg.getProfiles());
        VaultProfile created = new VaultProfile(id, cleanName, normalizedDb, Instant.now());
        reg.getProfiles().add(created);
        reg.setActiveProfileId(created.getId());
        saveRegistry(reg);
        return created;
    }

    public synchronized VaultProfile createNewProfile(String displayName) {
        ProfileRegistry reg = loadOrMigrateRegistry();
        String cleanName = sanitizeName(displayName);
        String id = generateUniqueId(cleanName, reg.getProfiles());
        Path dbPath = reg.getProfiles().isEmpty()
                ? rootDir.resolve(AppPaths.DB_FILENAME)
                : rootDir.resolve("profiles").resolve(id).resolve(AppPaths.DB_FILENAME);
        AppPaths.ensureParentExists(dbPath);
        VaultProfile created = new VaultProfile(id, cleanName, dbPath.toAbsolutePath().toString(), Instant.now());
        reg.getProfiles().add(created);
        reg.setActiveProfileId(created.getId());
        saveRegistry(reg);
        return created;
    }

    public synchronized void removeProfileByDbPath(Path dbPath) {
        ProfileRegistry reg = loadOrMigrateRegistry();
        String target = dbPath.toAbsolutePath().toString();
        reg.getProfiles().removeIf(p -> Path.of(p.getDbPath()).toAbsolutePath().toString().equalsIgnoreCase(target));
        if (!reg.getProfiles().isEmpty()) {
            reg.setActiveProfileId(reg.getProfiles().get(0).getId());
        } else {
            reg.setActiveProfileId(null);
        }
        saveRegistry(reg);
    }

    private ProfileRegistry loadOrMigrateRegistry() {
        if (Files.exists(registryFile)) {
            try {
                ProfileRegistry reg = mapper.readValue(registryFile.toFile(), ProfileRegistry.class);
                if (reg.getProfiles() == null) {
                    reg.setProfiles(new ArrayList<>());
                }
                return reg;
            } catch (IOException ignored) {
            }
        }
        ProfileRegistry reg = new ProfileRegistry();
        Path legacyDb = rootDir.resolve(AppPaths.DB_FILENAME);
        if (Files.exists(legacyDb)) {
            String owner = readOwnerNameFromDb(legacyDb).orElse("Primary Vault");
            VaultProfile legacyProfile = new VaultProfile("default", owner, legacyDb.toAbsolutePath().toString(), Instant.now());
            reg.getProfiles().add(legacyProfile);
            reg.setActiveProfileId(legacyProfile.getId());
            saveRegistry(reg);
        }
        return reg;
    }

    private Optional<String> readOwnerNameFromDb(Path dbPath) {
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath());
             PreparedStatement stmt = conn.prepareStatement("SELECT owner_email FROM vault_config WHERE id = 1");
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                String val = rs.getString("owner_email");
                if (val != null && !val.isBlank()) {
                    return Optional.of(val.trim());
                }
            }
        } catch (Exception ignored) {
        }
        return Optional.empty();
    }

    private void saveRegistry(ProfileRegistry reg) {
        try {
            AppPaths.ensureParentExists(registryFile);
            mapper.writeValue(registryFile.toFile(), reg);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to save Quorix profile registry.", e);
        }
    }

    private static String sanitizeName(String displayName) {
        return (displayName == null || displayName.isBlank()) ? "Quorix User" : displayName.trim();
    }

    private static String generateUniqueId(String displayName, List<VaultProfile> existing) {
        String base = displayName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (base.isEmpty()) {
            base = "user";
        }
        String candidate = base;
        int suffix = 2;
        while (idExists(candidate, existing)) {
            candidate = base + "-" + suffix++;
        }
        if (candidate.isEmpty()) {
            return UUID.randomUUID().toString().substring(0, 8);
        }
        return candidate;
    }

    private static boolean idExists(String id, List<VaultProfile> existing) {
        for (VaultProfile p : existing) {
            if (id.equals(p.getId())) {
                return true;
            }
        }
        return false;
    }
}
