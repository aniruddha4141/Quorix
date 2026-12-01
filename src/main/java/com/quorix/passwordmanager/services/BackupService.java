package com.quorix.passwordmanager.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.database.DatabaseManager;
import com.quorix.passwordmanager.models.BackupPayload;
import com.quorix.passwordmanager.models.BackupPayload.BackupCategory;
import com.quorix.passwordmanager.models.BackupPayload.BackupCredential;
import com.quorix.passwordmanager.models.BackupPayload.BackupTotpEntry;
import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.models.TotpEntry;
import com.quorix.passwordmanager.repositories.CategoryRepository;
import com.quorix.passwordmanager.repositories.CredentialRepository;
import com.quorix.passwordmanager.repositories.TotpEntryRepository;
import com.quorix.passwordmanager.security.CryptoException;
import com.quorix.passwordmanager.security.CryptoService;
import com.quorix.passwordmanager.security.VaultSession;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Exports and restores versioned, AES-256-GCM encrypted {@code .quorixvault} vault archives.
 */
public class BackupService {

    public enum RestoreMode {
        MERGE,
        REPLACE
    }

    public static final String ENVELOPE_FORMAT = "QUORIX_VAULT_BACKUP";
    public static final int ENVELOPE_VERSION = 1;
    private static final int MAX_KDF_ITERATIONS = 5_000_000;
    private static final String BACKUP_AAD = "quorix:backup:v1";

    public static class BackupEnvelope {
        private String format = ENVELOPE_FORMAT;
        private int version = ENVELOPE_VERSION;
        private String kdfAlgorithm = CryptoService.KDF_ALGORITHM;
        private int kdfIterations = CryptoService.DEFAULT_PBKDF2_ITERATIONS;
        private String kdfSalt;
        private String encryptedPayload;

        public BackupEnvelope() {
        }

        public String getFormat() {
            return format;
        }

        public void setFormat(String format) {
            this.format = format;
        }

        public int getVersion() {
            return version;
        }

        public void setVersion(int version) {
            this.version = version;
        }

        public String getKdfAlgorithm() {
            return kdfAlgorithm;
        }

        public void setKdfAlgorithm(String kdfAlgorithm) {
            this.kdfAlgorithm = kdfAlgorithm;
        }

        public int getKdfIterations() {
            return kdfIterations;
        }

        public void setKdfIterations(int kdfIterations) {
            this.kdfIterations = kdfIterations;
        }

        public String getKdfSalt() {
            return kdfSalt;
        }

        public void setKdfSalt(String kdfSalt) {
            this.kdfSalt = kdfSalt;
        }

        public String getEncryptedPayload() {
            return encryptedPayload;
        }

        public void setEncryptedPayload(String encryptedPayload) {
            this.encryptedPayload = encryptedPayload;
        }
    }

    private final DatabaseManager db;
    private final CryptoService crypto;
    private final VaultSession session;
    private final VaultService vaultService;
    private final CategoryRepository categoryRepo;
    private final CredentialRepository credentialRepo;
    private final SettingsService settingsService;
    private final ObjectMapper objectMapper;

    public BackupService(DatabaseManager db, CryptoService crypto, VaultSession session,
                         VaultService vaultService, CategoryRepository categoryRepo,
                         CredentialRepository credentialRepo, SettingsService settingsService) {
        this.db = db;
        this.crypto = crypto;
        this.session = session;
        this.vaultService = vaultService;
        this.categoryRepo = categoryRepo;
        this.credentialRepo = credentialRepo;
        this.settingsService = settingsService;
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    /**
     * Exports all categories and credentials into an encrypted {@code .quorixvault} file.
     * Requires the vault's master password to confirm identity and derive the archive encryption key.
     */
    public int exportEncryptedBackup(Path destinationFile, char[] masterPassword) {
        if (!session.isUnlocked()) {
            throw new IllegalStateException("Vault must be unlocked to export a backup.");
        }
        if (!vaultService.verifyMasterPassword(masterPassword)) {
            throw new CryptoException("Master password verification failed. Backup aborted.");
        }

        List<Category> categories = categoryRepo.findAllWithCounts();
        List<Credential> credentials = credentialRepo.findAll(session.requireKey());
        List<TotpEntry> totpEntries = new TotpEntryRepository(db, crypto).findAll(session.requireKey());

        BackupPayload payload = new BackupPayload();
        payload.setFormatVersion(BackupPayload.CURRENT_BACKUP_VERSION);
        payload.setExportedAt(Instant.now());
        payload.setOwnerEmail(session.getOwnerEmail());
        payload.setCategories(categories.stream()
                .map(c -> new BackupCategory(c.getName(), c.getDescription(), c.getIconName(), c.isDefaultCategory()))
                .toList());
        payload.setCredentials(credentials.stream().map(c -> {
            BackupCredential bc = new BackupCredential();
            bc.setWebsiteName(c.getWebsiteName());
            bc.setWebsiteUrl(c.getWebsiteUrl());
            bc.setUsername(c.getUsername());
            bc.setPassword(c.getPassword());
            bc.setNotes(c.getNotes());
            bc.setTotpSecret(c.getTotpSecret());
            bc.setCategoryName(c.getCategoryName());
            bc.setFavorite(c.isFavorite());
            bc.setCreatedAt(c.getCreatedAt());
            bc.setUpdatedAt(c.getUpdatedAt());
            bc.setLastAccessedAt(c.getLastAccessedAt());
            return bc;
        }).toList());
        payload.setTotpEntries(totpEntries.stream().map(t -> {
            BackupTotpEntry bt = new BackupTotpEntry();
            bt.setIssuer(t.getIssuer());
            bt.setAccountName(t.getAccountName());
            bt.setSecret(t.getSecret());
            bt.setCreatedAt(t.getCreatedAt());
            bt.setUpdatedAt(t.getUpdatedAt());
            return bt;
        }).toList());

        byte[] salt = crypto.generateSalt();
        SecretKey backupKey = crypto.deriveKey(masterPassword, salt, CryptoService.DEFAULT_PBKDF2_ITERATIONS);
        try {
            String jsonPayload = objectMapper.writeValueAsString(payload);
            String encryptedPayload = crypto.encrypt(jsonPayload, backupKey, BACKUP_AAD);

            BackupEnvelope envelope = new BackupEnvelope();
            envelope.setKdfSalt(Base64.getEncoder().encodeToString(salt));
            envelope.setEncryptedPayload(encryptedPayload);

            if (destinationFile.getParent() != null) {
                Files.createDirectories(destinationFile.getParent());
            }
            objectMapper.writeValue(destinationFile.toFile(), envelope);

            AppSettings settings = settingsService.getSettings();
            settings.setLastBackupAt(Instant.now());
            settings.setLastBackupFilename(destinationFile.getFileName().toString());
            settingsService.save(settings);

            return credentials.size();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to write backup file: " + e.getMessage(), e);
        } finally {
            CryptoService.wipeSecretKey(backupKey);
        }
    }

    /**
     * Validates and decrypts an encrypted {@code .quorixvault} archive without mutating the database.
     */
    public BackupPayload decryptAndValidateBackup(Path sourceFile, char[] backupPassword) {
        if (sourceFile == null || !Files.exists(sourceFile)) {
            throw new IllegalArgumentException("Selected backup file does not exist.");
        }
        if (backupPassword == null || backupPassword.length == 0) {
            throw new CryptoException("Please enter the backup password.");
        }

        BackupEnvelope envelope;
        try {
            envelope = objectMapper.readValue(sourceFile.toFile(), BackupEnvelope.class);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid or corrupted .quorixvault backup file.", e);
        }

        if (!ENVELOPE_FORMAT.equals(envelope.getFormat())) {
            throw new IllegalArgumentException("Unrecognized backup file format.");
        }
        if (envelope.getVersion() < 1 || envelope.getVersion() > ENVELOPE_VERSION) {
            throw new IllegalArgumentException("Unsupported backup version: " + envelope.getVersion());
        }
        if (envelope.getKdfSalt() == null || envelope.getEncryptedPayload() == null) {
            throw new IllegalArgumentException("Backup archive is missing cryptographic metadata.");
        }
        if (!CryptoService.KDF_ALGORITHM.equals(envelope.getKdfAlgorithm())) {
            throw new IllegalArgumentException("Unsupported KDF algorithm: " + envelope.getKdfAlgorithm());
        }
        if (envelope.getKdfIterations() < 10_000 || envelope.getKdfIterations() > MAX_KDF_ITERATIONS) {
            throw new IllegalArgumentException("Unsupported PBKDF2 iteration count: " + envelope.getKdfIterations());
        }

        byte[] salt;
        try {
            salt = Base64.getDecoder().decode(envelope.getKdfSalt());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Backup archive contains malformed KDF salt.", e);
        }
        SecretKey backupKey = crypto.deriveKey(backupPassword, salt, envelope.getKdfIterations());
        try {
            String json = crypto.decrypt(envelope.getEncryptedPayload(), backupKey, BACKUP_AAD);
            BackupPayload payload = objectMapper.readValue(json, BackupPayload.class);
            if (payload.getFormatVersion() < 1 || payload.getFormatVersion() > BackupPayload.CURRENT_BACKUP_VERSION) {
                throw new IllegalArgumentException("Unsupported payload schema version.");
            }
            if (payload.getCredentials() == null) {
                payload.setCredentials(List.of());
            }
            if (payload.getCategories() == null) {
                payload.setCategories(List.of());
            }
            if (payload.getTotpEntries() == null) {
                payload.setTotpEntries(List.of());
            }
            return payload;
        } catch (CryptoException e) {
            throw new CryptoException("Incorrect backup password or archive integrity check failed.", e);
        } catch (IOException e) {
            throw new IllegalArgumentException("Decrypted backup contents are malformed.", e);
        } finally {
            CryptoService.wipeSecretKey(backupKey);
        }
    }

    /**
     * Applies a previously validated {@link BackupPayload} into the unlocked vault transactionally.
     */
    public int restoreBackup(BackupPayload payload, RestoreMode mode) {
        if (!session.isUnlocked()) {
            throw new IllegalStateException("Vault must be unlocked to restore credentials.");
        }
        SecretKey dek = session.requireKey();

        try (Connection conn = db.openConnection()) {
            conn.setAutoCommit(false);
            try {
                if (mode == RestoreMode.REPLACE) {
                    try (PreparedStatement del = conn.prepareStatement("DELETE FROM credentials")) {
                        del.executeUpdate();
                    }
                    try (PreparedStatement delTotp = conn.prepareStatement("DELETE FROM totp_entries")) {
                        delTotp.executeUpdate();
                    }
                }

                // Load existing categories map
                Map<String, Long> categoryMap = loadCategoryMap(conn);
                if (payload.getCategories() != null) {
                    for (BackupCategory bc : payload.getCategories()) {
                        if (bc.getName() == null || bc.getName().isBlank()) {
                            continue;
                        }
                        String key = bc.getName().trim().toLowerCase(Locale.ROOT);
                        if (!categoryMap.containsKey(key)) {
                            long newCatId = insertCategory(conn, bc);
                            categoryMap.put(key, newCatId);
                        }
                    }
                }

                long fallbackCatId;
                if (categoryMap.containsKey("other")) {
                    fallbackCatId = categoryMap.get("other");
                } else if (!categoryMap.isEmpty()) {
                    fallbackCatId = categoryMap.values().iterator().next();
                } else {
                    fallbackCatId = insertCategory(conn, new BackupCategory("Other", "General credentials", "folder", true));
                    categoryMap.put("other", fallbackCatId);
                }

                // Track existing and newly restored credentials when merging to avoid duplicate inserts
                java.util.Set<String> seenCredentials = new java.util.HashSet<>();
                if (mode == RestoreMode.MERGE) {
                    for (Credential c : credentialRepo.findAll(dek)) {
                        seenCredentials.add(credentialDedupKey(c.getWebsiteName(), c.getUsername(), c.getPassword()));
                    }
                }

                int restoredCount = 0;
                String insertSql = """
                        INSERT INTO credentials (
                            encrypted_website_name, encrypted_website_url, encrypted_username,
                            encrypted_password, encrypted_notes, encrypted_totp_secret,
                            category_id, is_favorite, created_at, updated_at, last_accessed_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """;

                List<BackupCredential> backupCredentials = payload.getCredentials() != null ? payload.getCredentials() : List.of();
                try (PreparedStatement insert = conn.prepareStatement(insertSql)) {
                    for (BackupCredential bc : backupCredentials) {
                        String credKey = credentialDedupKey(bc.getWebsiteName(), bc.getUsername(), bc.getPassword());
                        if (mode == RestoreMode.MERGE && !seenCredentials.add(credKey)) {
                            continue;
                        }
                        long catId = fallbackCatId;
                        if (bc.getCategoryName() != null) {
                            Long mapped = categoryMap.get(bc.getCategoryName().trim().toLowerCase(Locale.ROOT));
                            if (mapped != null) {
                                catId = mapped;
                            }
                        }
                        Instant now = Instant.now();
                        Instant created = bc.getCreatedAt() != null ? bc.getCreatedAt() : now;
                        Instant updated = bc.getUpdatedAt() != null ? bc.getUpdatedAt() : now;

                        insert.setString(1, crypto.encrypt(bc.getWebsiteName(), dek, "cred:website_name"));
                        insert.setString(2, crypto.encrypt(bc.getWebsiteUrl(), dek, "cred:website_url"));
                        insert.setString(3, crypto.encrypt(bc.getUsername(), dek, "cred:username"));
                        insert.setString(4, crypto.encrypt(bc.getPassword(), dek, "cred:password"));
                        insert.setString(5, crypto.encrypt(bc.getNotes(), dek, "cred:notes"));
                        insert.setString(6, crypto.encrypt(bc.getTotpSecret() != null ? bc.getTotpSecret() : "", dek, "cred:totp_secret"));
                        insert.setLong(7, catId);
                        insert.setInt(8, bc.isFavorite() ? 1 : 0);
                        insert.setString(9, created.toString());
                        insert.setString(10, updated.toString());
                        insert.setString(11, bc.getLastAccessedAt() != null ? bc.getLastAccessedAt().toString() : null);
                        insert.addBatch();
                        restoredCount++;
                    }
                    insert.executeBatch();
                }

                List<BackupTotpEntry> backupTotps = payload.getTotpEntries() != null ? payload.getTotpEntries() : List.of();
                if (!backupTotps.isEmpty()) {
                    java.util.Set<String> seenTotps = new java.util.HashSet<>();
                    if (mode == RestoreMode.MERGE) {
                        for (TotpEntry t : new TotpEntryRepository(db, crypto).findAll(dek)) {
                            seenTotps.add(totpDedupKey(t.getIssuer(), t.getAccountName(), t.getSecret()));
                        }
                    }
                    String insertTotpSql = """
                            INSERT INTO totp_entries (
                                encrypted_issuer, encrypted_account, encrypted_secret, created_at, updated_at
                            ) VALUES (?, ?, ?, ?, ?)
                            """;
                    try (PreparedStatement insertTotp = conn.prepareStatement(insertTotpSql)) {
                        for (BackupTotpEntry bt : backupTotps) {
                            String totpKey = totpDedupKey(bt.getIssuer(), bt.getAccountName(), bt.getSecret());
                            if (mode == RestoreMode.MERGE && !seenTotps.add(totpKey)) {
                                continue;
                            }
                            Instant now = Instant.now();
                            Instant created = bt.getCreatedAt() != null ? bt.getCreatedAt() : now;
                            Instant updated = bt.getUpdatedAt() != null ? bt.getUpdatedAt() : now;

                            insertTotp.setString(1, crypto.encrypt(bt.getIssuer(), dek, "totp:issuer"));
                            insertTotp.setString(2, crypto.encrypt(bt.getAccountName(), dek, "totp:account"));
                            insertTotp.setString(3, crypto.encrypt(bt.getSecret(), dek, "totp:secret"));
                            insertTotp.setString(4, created.toString());
                            insertTotp.setString(5, updated.toString());
                            insertTotp.addBatch();
                        }
                        insertTotp.executeBatch();
                    }
                }

                conn.commit();
                return restoredCount;
            } catch (Exception e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    e.addSuppressed(rollbackEx);
                }
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to restore backup into vault database.", e);
        }
    }

    private Map<String, Long> loadCategoryMap(Connection conn) throws SQLException {
        Map<String, Long> map = new HashMap<>();
        try (PreparedStatement stmt = conn.prepareStatement("SELECT id, name FROM categories");
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getString("name").trim().toLowerCase(Locale.ROOT), rs.getLong("id"));
            }
        }
        return map;
    }

    private long insertCategory(Connection conn, BackupCategory bc) throws SQLException {
        String sql = "INSERT INTO categories (name, description, icon_name, is_default, created_at) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, bc.getName().trim());
            stmt.setString(2, bc.getDescription() != null ? bc.getDescription() : "Restored folder");
            stmt.setString(3, bc.getIconName() != null ? bc.getIconName() : "folder_open");
            stmt.setInt(4, bc.isDefaultCategory() ? 1 : 0);
            stmt.setString(5, Instant.now().toString());
            stmt.executeUpdate();
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        }
        throw new SQLException("Failed to insert restored category: " + bc.getName());
    }

    private static String credentialDedupKey(String websiteName, String username, String password) {
        return safeLower(websiteName) + "\0" + safeLower(username) + "\0" + (password == null ? "" : password);
    }

    private static String totpDedupKey(String issuer, String accountName, String secret) {
        return safeLower(issuer) + "\0" + safeLower(accountName) + "\0" + (secret == null ? "" : secret.trim());
    }

    private static String safeLower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
