package com.quorix.passwordmanager.repositories;

import com.quorix.passwordmanager.database.DatabaseManager;
import com.quorix.passwordmanager.models.TotpEntry;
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

/**
 * JDBC repository for AES-256-GCM encrypted standalone 2FA authenticator keys.
 */
public class TotpEntryRepository {

    private static final String AAD_ISSUER = "totp:issuer";
    private static final String AAD_ACCOUNT = "totp:account";
    private static final String AAD_SECRET = "totp:secret";

    private final DatabaseManager db;
    private final CryptoService crypto;

    public TotpEntryRepository(DatabaseManager db, CryptoService crypto) {
        this.db = db;
        this.crypto = crypto;
    }

    public TotpEntry insert(TotpEntry entry, SecretKey dek) {
        Instant now = Instant.now();
        Instant created = entry.getCreatedAt() != null ? entry.getCreatedAt() : now;
        Instant updated = entry.getUpdatedAt() != null ? entry.getUpdatedAt() : now;

        String sql = """
                INSERT INTO totp_entries (
                    encrypted_issuer, encrypted_account, encrypted_secret, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?)
                """;
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, crypto.encrypt(entry.getIssuer(), dek, AAD_ISSUER));
            stmt.setString(2, crypto.encrypt(entry.getAccountName(), dek, AAD_ACCOUNT));
            stmt.setString(3, crypto.encrypt(entry.getSecret(), dek, AAD_SECRET));
            stmt.setString(4, created.toString());
            stmt.setString(5, updated.toString());
            stmt.executeUpdate();
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    entry.setId(keys.getLong(1));
                    entry.setCreatedAt(created);
                    entry.setUpdatedAt(updated);
                    return entry;
                }
            }
            throw new IllegalStateException("TOTP entry insert did not return generated ID.");
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to insert 2FA entry.", e);
        }
    }

    public void update(TotpEntry entry, SecretKey dek) {
        Instant updated = Instant.now();
        String sql = """
                UPDATE totp_entries
                SET encrypted_issuer = ?, encrypted_account = ?, encrypted_secret = ?, updated_at = ?
                WHERE id = ?
                """;
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, crypto.encrypt(entry.getIssuer(), dek, AAD_ISSUER));
            stmt.setString(2, crypto.encrypt(entry.getAccountName(), dek, AAD_ACCOUNT));
            stmt.setString(3, crypto.encrypt(entry.getSecret(), dek, AAD_SECRET));
            stmt.setString(4, updated.toString());
            stmt.setLong(5, entry.getId());
            if (stmt.executeUpdate() == 0) {
                throw new IllegalStateException("2FA entry not found: " + entry.getId());
            }
            entry.setUpdatedAt(updated);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update 2FA entry " + entry.getId(), e);
        }
    }

    public void deleteById(long id) {
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement("DELETE FROM totp_entries WHERE id = ?")) {
            stmt.setLong(1, id);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete 2FA entry " + id, e);
        }
    }

    public List<TotpEntry> findAll(SecretKey dek) {
        List<TotpEntry> list = new ArrayList<>();
        String sql = "SELECT * FROM totp_entries ORDER BY updated_at DESC, id DESC";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                list.add(new TotpEntry(
                        rs.getLong("id"),
                        crypto.decrypt(rs.getString("encrypted_issuer"), dek, AAD_ISSUER),
                        crypto.decrypt(rs.getString("encrypted_account"), dek, AAD_ACCOUNT),
                        crypto.decrypt(rs.getString("encrypted_secret"), dek, AAD_SECRET),
                        Instant.parse(rs.getString("created_at")),
                        Instant.parse(rs.getString("updated_at"))
                ));
            }
            return list;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load 2FA entries.", e);
        }
    }
}
