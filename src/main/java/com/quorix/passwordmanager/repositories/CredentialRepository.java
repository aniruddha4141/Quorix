package com.quorix.passwordmanager.repositories;

import com.quorix.passwordmanager.database.DatabaseManager;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.security.CryptoService;

import javax.crypto.SecretKey;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * JDBC repository for AES-256-GCM encrypted credentials.
 */
public class CredentialRepository {

    private static final String AAD_WEBSITE = "cred:website_name";
    private static final String AAD_URL = "cred:website_url";
    private static final String AAD_USERNAME = "cred:username";
    private static final String AAD_PASSWORD = "cred:password";
    private static final String AAD_NOTES = "cred:notes";
    private static final String AAD_TOTP = "cred:totp_secret";

    private final DatabaseManager db;
    private final CryptoService crypto;

    public CredentialRepository(DatabaseManager db, CryptoService crypto) {
        this.db = db;
        this.crypto = crypto;
    }

    public int countAll() {
        String sql = "SELECT COUNT(*) FROM credentials";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to count credentials.", e);
        }
    }

    public Credential insert(Credential credential, SecretKey dek) {
        Instant now = Instant.now();
        Instant created = credential.getCreatedAt() != null ? credential.getCreatedAt() : now;
        Instant updated = credential.getUpdatedAt() != null ? credential.getUpdatedAt() : now;

        String sql = """
                INSERT INTO credentials (
                    encrypted_website_name, encrypted_website_url, encrypted_username,
                    encrypted_password, encrypted_notes, encrypted_totp_secret,
                    category_id, is_favorite, created_at, updated_at, last_accessed_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, crypto.encrypt(credential.getWebsiteName(), dek, AAD_WEBSITE));
            stmt.setString(2, crypto.encrypt(credential.getWebsiteUrl(), dek, AAD_URL));
            stmt.setString(3, crypto.encrypt(credential.getUsername(), dek, AAD_USERNAME));
            stmt.setString(4, crypto.encrypt(credential.getPassword(), dek, AAD_PASSWORD));
            stmt.setString(5, crypto.encrypt(credential.getNotes(), dek, AAD_NOTES));
            stmt.setString(6, crypto.encrypt(credential.getTotpSecret() != null ? credential.getTotpSecret() : "", dek, AAD_TOTP));
            stmt.setLong(7, credential.getCategoryId());
            stmt.setInt(8, credential.isFavorite() ? 1 : 0);
            stmt.setString(9, created.toString());
            stmt.setString(10, updated.toString());
            stmt.setString(11, credential.getLastAccessedAt() != null ? credential.getLastAccessedAt().toString() : null);
            stmt.executeUpdate();
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    credential.setId(keys.getLong(1));
                    credential.setCreatedAt(created);
                    credential.setUpdatedAt(updated);
                    return credential;
                }
            }
            throw new IllegalStateException("Credential insert did not return generated ID.");
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to insert credential.", e);
        }
    }

    public void update(Credential credential, SecretKey dek) {
        Instant updated = Instant.now();
        String sql = """
                UPDATE credentials
                SET encrypted_website_name = ?, encrypted_website_url = ?, encrypted_username = ?,
                    encrypted_password = ?, encrypted_notes = ?, encrypted_totp_secret = ?,
                    category_id = ?, is_favorite = ?, updated_at = ?
                WHERE id = ?
                """;
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, crypto.encrypt(credential.getWebsiteName(), dek, AAD_WEBSITE));
            stmt.setString(2, crypto.encrypt(credential.getWebsiteUrl(), dek, AAD_URL));
            stmt.setString(3, crypto.encrypt(credential.getUsername(), dek, AAD_USERNAME));
            stmt.setString(4, crypto.encrypt(credential.getPassword(), dek, AAD_PASSWORD));
            stmt.setString(5, crypto.encrypt(credential.getNotes(), dek, AAD_NOTES));
            stmt.setString(6, crypto.encrypt(credential.getTotpSecret() != null ? credential.getTotpSecret() : "", dek, AAD_TOTP));
            stmt.setLong(7, credential.getCategoryId());
            stmt.setInt(8, credential.isFavorite() ? 1 : 0);
            stmt.setString(9, updated.toString());
            stmt.setLong(10, credential.getId());
            if (stmt.executeUpdate() == 0) {
                throw new IllegalStateException("Credential not found: " + credential.getId());
            }
            credential.setUpdatedAt(updated);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update credential " + credential.getId(), e);
        }
    }

    public void updateCategoriesBatch(java.util.Map<Long, Long> credentialToCategoryId) {
        if (credentialToCategoryId == null || credentialToCategoryId.isEmpty()) {
            return;
        }
        String sql = "UPDATE credentials SET category_id = ?, updated_at = ? WHERE id = ?";
        String now = Instant.now().toString();
        try (Connection conn = db.openConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                for (var entry : credentialToCategoryId.entrySet()) {
                    stmt.setLong(1, entry.getValue());
                    stmt.setString(2, now);
                    stmt.setLong(3, entry.getKey());
                    stmt.addBatch();
                }
                stmt.executeBatch();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to batch-update credential categories.", e);
        }
    }

    public void setFavorite(long id, boolean favorite) {
        String sql = "UPDATE credentials SET is_favorite = ?, updated_at = ? WHERE id = ?";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, favorite ? 1 : 0);
            stmt.setString(2, Instant.now().toString());
            stmt.setLong(3, id);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update favorite status.", e);
        }
    }

    public void recordAccess(long id) {
        String sql = "UPDATE credentials SET last_accessed_at = ? WHERE id = ?";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, Instant.now().toString());
            stmt.setLong(2, id);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to record credential access.", e);
        }
    }

    public void deleteById(long id) {
        String sql = "DELETE FROM credentials WHERE id = ?";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, id);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete credential " + id, e);
        }
    }

    public void deleteAll() {
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement("DELETE FROM credentials")) {
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to clear credentials.", e);
        }
    }

    public Optional<Credential> findById(long id, SecretKey dek) {
        String sql = """
                SELECT cr.*, c.name AS category_name
                FROM credentials cr
                JOIN categories c ON c.id = cr.category_id
                WHERE cr.id = ?
                """;
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(decryptRow(rs, dek)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load credential " + id, e);
        }
    }

    public List<Credential> findAll(SecretKey dek) {
        String sql = """
                SELECT cr.*, c.name AS category_name
                FROM credentials cr
                JOIN categories c ON c.id = cr.category_id
                ORDER BY cr.updated_at DESC, cr.id DESC
                """;
        List<Credential> list = new ArrayList<>();
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                list.add(decryptRow(rs, dek));
            }
            return list;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load credentials.", e);
        }
    }

    private Credential decryptRow(ResultSet rs, SecretKey dek) throws SQLException {
        String lastAccessRaw = rs.getString("last_accessed_at");
        String encryptedTotp = rs.getString("encrypted_totp_secret");
        String totpSecret = (encryptedTotp == null || encryptedTotp.isBlank())
                ? ""
                : crypto.decrypt(encryptedTotp, dek, AAD_TOTP);
        Credential cred = new Credential(
                rs.getLong("id"),
                crypto.decrypt(rs.getString("encrypted_website_name"), dek, AAD_WEBSITE),
                crypto.decrypt(rs.getString("encrypted_website_url"), dek, AAD_URL),
                crypto.decrypt(rs.getString("encrypted_username"), dek, AAD_USERNAME),
                crypto.decrypt(rs.getString("encrypted_password"), dek, AAD_PASSWORD),
                crypto.decrypt(rs.getString("encrypted_notes"), dek, AAD_NOTES),
                rs.getLong("category_id"),
                rs.getString("category_name"),
                rs.getInt("is_favorite") == 1,
                Instant.parse(rs.getString("created_at")),
                Instant.parse(rs.getString("updated_at")),
                lastAccessRaw != null && !lastAccessRaw.isBlank() ? Instant.parse(lastAccessRaw) : null
        );
        cred.setTotpSecret(totpSecret);
        return cred;
    }
}
