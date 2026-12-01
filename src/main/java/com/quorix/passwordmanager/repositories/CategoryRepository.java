package com.quorix.passwordmanager.repositories;

import com.quorix.passwordmanager.database.DatabaseManager;
import com.quorix.passwordmanager.models.Category;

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
 * JDBC repository for default and custom vault categories.
 */
public class CategoryRepository {

    private final DatabaseManager db;

    public CategoryRepository(DatabaseManager db) {
        this.db = db;
    }

    public List<Category> findAllWithCounts() {
        String sql = """
                SELECT c.id, c.name, c.description, c.icon_name, c.is_default, c.created_at,
                       COUNT(cr.id) AS credential_count
                FROM categories c
                LEFT JOIN credentials cr ON cr.category_id = c.id
                GROUP BY c.id
                ORDER BY c.is_default DESC, c.id ASC
                """;
        List<Category> list = new ArrayList<>();
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                Category category = mapRow(rs);
                category.setCredentialCount(rs.getInt("credential_count"));
                list.add(category);
            }
            return list;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to list categories.", e);
        }
    }

    public Optional<Category> findById(long id) {
        String sql = "SELECT id, name, description, icon_name, is_default, created_at FROM categories WHERE id = ?";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find category " + id, e);
        }
    }

    public Optional<Category> findByName(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        String sql = "SELECT id, name, description, icon_name, is_default, created_at FROM categories WHERE LOWER(name) = LOWER(?)";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, name.trim());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find category by name.", e);
        }
    }

    public Category create(String name, String description, String iconName) {
        return create(name, description, iconName, false);
    }

    public Category create(String name, String description, String iconName, boolean isDefault) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name must not be blank.");
        }
        String sql = """
                INSERT INTO categories (name, description, icon_name, is_default, created_at)
                VALUES (?, ?, ?, ?, ?)
                """;
        Instant now = Instant.now();
        String safeDesc = (description == null || description.isBlank()) ? "Custom credential folder" : description.trim();
        String safeIcon = (iconName == null || iconName.isBlank()) ? "folder_open" : iconName.trim();
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, name.trim());
            stmt.setString(2, safeDesc);
            stmt.setString(3, safeIcon);
            stmt.setInt(4, isDefault ? 1 : 0);
            stmt.setString(5, now.toString());
            stmt.executeUpdate();
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return new Category(keys.getLong(1), name.trim(), safeDesc, safeIcon, isDefault, now);
                }
            }
            throw new IllegalStateException("Category insert did not yield an ID.");
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to create category: " + e.getMessage(), e);
        }
    }

    public void rename(long categoryId, String newName, String newDescription) {
        if (newName == null || newName.isBlank()) {
            throw new IllegalArgumentException("Category name must not be blank.");
        }
        String sql = "UPDATE categories SET name = ?, description = ? WHERE id = ?";
        try (Connection conn = db.openConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, newName.trim());
            stmt.setString(2, newDescription == null ? "" : newDescription.trim());
            stmt.setLong(3, categoryId);
            if (stmt.executeUpdate() == 0) {
                throw new IllegalStateException("Category not found: " + categoryId);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to rename category: " + e.getMessage(), e);
        }
    }

    /**
     * Deletes a custom category and reassigns any credentials inside it to the fallback category ("Other").
     */
    public void deleteAndReassign(long categoryId, long fallbackCategoryId) {
        if (categoryId == fallbackCategoryId) {
            throw new IllegalArgumentException("Fallback category must differ from deleted category.");
        }
        try (Connection conn = db.openConnection()) {
            conn.setAutoCommit(false);
            try {
                String reassignSql = "UPDATE credentials SET category_id = ?, updated_at = ? WHERE category_id = ?";
                try (PreparedStatement reassign = conn.prepareStatement(reassignSql)) {
                    reassign.setLong(1, fallbackCategoryId);
                    reassign.setString(2, Instant.now().toString());
                    reassign.setLong(3, categoryId);
                    reassign.executeUpdate();
                }

                String deleteSql = "DELETE FROM categories WHERE id = ? AND is_default = 0";
                try (PreparedStatement del = conn.prepareStatement(deleteSql)) {
                    del.setLong(1, categoryId);
                    int deleted = del.executeUpdate();
                    if (deleted == 0) {
                        throw new IllegalArgumentException("Default categories cannot be deleted.");
                    }
                }
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete category.", e);
        }
    }

    private Category mapRow(ResultSet rs) throws SQLException {
        return new Category(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getString("icon_name"),
                rs.getInt("is_default") == 1,
                Instant.parse(rs.getString("created_at"))
        );
    }
}
