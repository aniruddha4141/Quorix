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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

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

    private static final Set<String> WINDOWS_RESERVED_NAMES = Set.of(
            "con", "prn", "aux", "nul",
            "com1", "com2", "com3", "com4", "com5", "com6", "com7", "com8", "com9",
            "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6", "lpt7", "lpt8", "lpt9"
    );
    private static final boolean IS_WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

    private final Path rootDir;
    private final Path registryFile;
    private final ObjectMapper mapper;

    public VaultProfileManager() {
        this(Path.of(System.getProperty("user.home"), ".quorix"));
    }

    public VaultProfileManager(Path rootDir) {
        this.rootDir = rootDir.toAbsolutePath().normalize();
        this.registryFile = this.rootDir.resolve("profiles.json");
        this.mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    public Path resolveInitialDatabasePath() {
        String override = System.getProperty(AppPaths.DB_PATH_PROPERTY);
        if (override != null && !override.isBlank()) {
            Path dbPath = normalizePath(Path.of(override));
            AppPaths.ensureParentExists(dbPath);
            return dbPath;
        }
        Optional<VaultProfile> active = getActiveProfile();
        if (active.isPresent()) {
            String rawPath = active.get().getDbPath();
            if (rawPath != null && !rawPath.isBlank()) {
                Path dbPath = normalizePath(Path.of(rawPath));
                AppPaths.ensureParentExists(dbPath);
                return dbPath;
            }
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
            if (p != null && p.getId() != null && Objects.equals(p.getId(), reg.getActiveProfileId())) {
                return Optional.of(p);
            }
        }
        for (VaultProfile p : reg.getProfiles()) {
            if (p != null && p.getDbPath() != null && !p.getDbPath().isBlank()) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    public synchronized void setActiveProfile(String profileId) {
        ProfileRegistry reg = loadOrMigrateRegistry();
        boolean found = profileId != null && reg.getProfiles().stream()
                .anyMatch(p -> p != null && Objects.equals(p.getId(), profileId));
        if (!found) {
            throw new IllegalArgumentException("Profile not found: " + profileId);
        }
        reg.setActiveProfileId(profileId);
        saveRegistry(reg);
    }

    public synchronized VaultProfile registerOrUpdateProfile(String displayName, Path dbPath) {
        ProfileRegistry reg = loadOrMigrateRegistry();
        Path normalizedPath = normalizePath(dbPath);
        String normalizedDb = normalizedPath.toString();
        String cleanName = sanitizeName(displayName);
        for (VaultProfile existing : reg.getProfiles()) {
            if (existing != null && isSameDbPath(existing.getDbPath(), normalizedPath)) {
                existing.setDisplayName(cleanName);
                existing.setDbPath(normalizedDb);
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

    /**
     * Allocates a new profile ID and database path without persisting it to {@code profiles.json} yet.
     * Callers should invoke {@link #registerOrUpdateProfile(String, Path)} once vault creation succeeds.
     */
    public synchronized VaultProfile prepareNewProfile(String displayName) {
        ProfileRegistry reg = loadOrMigrateRegistry();
        String cleanName = sanitizeName(displayName);
        String id = generateUniqueId(cleanName, reg.getProfiles());
        Path dbPath = reg.getProfiles().isEmpty()
                ? rootDir.resolve(AppPaths.DB_FILENAME)
                : rootDir.resolve("profiles").resolve(id).resolve(AppPaths.DB_FILENAME);
        AppPaths.ensureParentExists(dbPath);
        return new VaultProfile(id, cleanName, normalizePath(dbPath).toString(), Instant.now());
    }

    public synchronized VaultProfile createNewProfile(String displayName) {
        ProfileRegistry reg = loadOrMigrateRegistry();
        VaultProfile created = prepareNewProfile(displayName);
        reg.getProfiles().add(created);
        reg.setActiveProfileId(created.getId());
        saveRegistry(reg);
        return created;
    }

    public synchronized void removeProfileByDbPath(Path dbPath) {
        ProfileRegistry reg = loadOrMigrateRegistry();
        Path target = normalizePath(dbPath);
        reg.getProfiles().removeIf(p -> p == null || isSameDbPath(p.getDbPath(), target));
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
                if (reg == null) {
                    reg = new ProfileRegistry();
                }
                if (reg.getProfiles() == null) {
                    reg.setProfiles(new ArrayList<>());
                } else {
                    reg.getProfiles().removeIf(p -> p == null || p.getId() == null || p.getDbPath() == null || p.getDbPath().isBlank());
                }
                return reg;
            } catch (IOException e) {
                throw new IllegalStateException("Failed to read Quorix profile registry: " + registryFile, e);
            }
        }
        ProfileRegistry reg = new ProfileRegistry();
        Path legacyDb = rootDir.resolve(AppPaths.DB_FILENAME);
        if (Files.exists(legacyDb)) {
            String owner = readOwnerNameFromDb(legacyDb).orElse("Primary Vault");
            VaultProfile legacyProfile = new VaultProfile("default", owner, normalizePath(legacyDb).toString(), Instant.now());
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

    private static Path normalizePath(Path path) {
        return path.toAbsolutePath().normalize();
    }

    private static boolean isSameDbPath(String existingDbPath, Path targetNormalized) {
        if (existingDbPath == null || existingDbPath.isBlank()) {
            return false;
        }
        Path existing = normalizePath(Path.of(existingDbPath));
        try {
            if (Files.exists(existing) && Files.exists(targetNormalized)) {
                return Files.isSameFile(existing, targetNormalized);
            }
        } catch (IOException ignored) {
        }
        if (IS_WINDOWS) {
            return existing.toString().equalsIgnoreCase(targetNormalized.toString());
        }
        return existing.equals(targetNormalized);
    }

    private static String sanitizeName(String displayName) {
        return (displayName == null || displayName.isBlank()) ? "Quorix User" : displayName.trim();
    }

    private static String generateUniqueId(String displayName, List<VaultProfile> existing) {
        String base = displayName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        if (base.isEmpty()) {
            base = "user";
        } else if (WINDOWS_RESERVED_NAMES.contains(base)) {
            base = "profile-" + base;
        }
        String candidate = base;
        int suffix = 2;
        while (idExists(candidate, existing)) {
            candidate = base + "-" + suffix++;
        }
        return candidate;
    }

    private static boolean idExists(String id, List<VaultProfile> existing) {
        for (VaultProfile p : existing) {
            if (p != null && id.equals(p.getId())) {
                return true;
            }
        }
        return false;
    }
}
