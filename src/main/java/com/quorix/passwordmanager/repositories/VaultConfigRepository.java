package com.quorix.passwordmanager.repositories;

import com.quorix.passwordmanager.database.DatabaseManager;
import com.quorix.passwordmanager.models.VaultConfig;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;

/**
 * JDBC repository for single-row {@code vault_config} persistence.
 */
public class VaultConfigRepository {

    private final DatabaseManager db;

    public VaultConfigRepository(DatabaseManager db) {
        this.db = db;
    }

    public boolean vaultExists() {
        String sql = "SELECT COUNT(*) FROM vault_config WHERE id = 1";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() && rs.getInt(1) > 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to check vault existence.", e);
        }
    }

    public Optional<VaultConfig> find() {
        String sql = """
                SELECT owner_email, password_hint, kdf_algorithm, kdf_iterations,
                       kdf_salt, wrapped_dek, created_at, updated_at
                FROM vault_config WHERE id = 1
                """;
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            if (!rs.next()) {
                return Optional.empty();
            }
            VaultConfig config = new VaultConfig(
                    rs.getString("owner_email"),
                    rs.getString("password_hint"),
                    rs.getString("kdf_algorithm"),
                    rs.getInt("kdf_iterations"),
                    rs.getString("kdf_salt"),
                    rs.getString("wrapped_dek"),
                    Instant.parse(rs.getString("created_at")),
                    Instant.parse(rs.getString("updated_at"))
            );
            return Optional.of(config);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load vault configuration.", e);
        }
    }

    public void saveInitial(VaultConfig config) {
        String sql = """
                INSERT INTO vault_config (
                    id, owner_email, password_hint, kdf_algorithm, kdf_iterations,
                    kdf_salt, wrapped_dek, created_at, updated_at
                ) VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, config.getOwnerEmail());
            stmt.setString(2, config.getPasswordHint());
            stmt.setString(3, config.getKdfAlgorithm());
            stmt.setInt(4, config.getKdfIterations());
            stmt.setString(5, config.getKdfSaltBase64());
            stmt.setString(6, config.getWrappedDek());
            stmt.setString(7, config.getCreatedAt().toString());
            stmt.setString(8, config.getUpdatedAt().toString());
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save vault configuration.", e);
        }
    }

    public void updateWrappedKey(String newSaltBase64, int newIterations, String newWrappedDek, String newHint) {
        String sql = """
                UPDATE vault_config
                SET kdf_salt = ?, kdf_iterations = ?, wrapped_dek = ?, password_hint = ?, updated_at = ?
                WHERE id = 1
                """;
        try (Connection conn = db.openConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, newSaltBase64);
                stmt.setInt(2, newIterations);
                stmt.setString(3, newWrappedDek);
                stmt.setString(4, newHint);
                stmt.setString(5, Instant.now().toString());
                int updated = stmt.executeUpdate();
                if (updated != 1) {
                    throw new IllegalStateException("Vault configuration record not found.");
                }
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update master key metadata.", e);
        }
    }

    public void resetVault() {
        try (Connection conn = db.openConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement delCreds = conn.prepareStatement("DELETE FROM credentials");
                 PreparedStatement delTotps = conn.prepareStatement("DELETE FROM totp_entries");
                 PreparedStatement delCustomCats = conn.prepareStatement("DELETE FROM categories WHERE is_default = 0");
                 PreparedStatement delConfig = conn.prepareStatement("DELETE FROM vault_config");
                 PreparedStatement delVaultSettings = conn.prepareStatement(
                         "DELETE FROM app_settings WHERE setting_key IN (" +
                                 "'dpapi_wrapped_dek', 'quick_unlock_enabled', 'audit_skipped_ids', " +
                                 "'audit_skip_all', 'last_backup_at', 'last_backup_filename')")) {
                delCreds.executeUpdate();
                delTotps.executeUpdate();
                delCustomCats.executeUpdate();
                delConfig.executeUpdate();
                delVaultSettings.executeUpdate();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to reset vault.", e);
        }
    }
}
