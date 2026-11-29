package com.quorix.passwordmanager;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.security.CryptoException;
import com.quorix.passwordmanager.services.VaultService.SortMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VaultAndDatabaseIntegrationTest {

    @TempDir
    Path tempDir;

    @Test
    void authenticationLifecycleAndChangeMasterPassword() {
        Path dbPath = tempDir.resolve("quorix.db");
        AppContext ctx = new AppContext(dbPath);
        assertFalse(ctx.getVaultService().isVaultInitialized());

        ctx.getVaultService().createVault("alex@quorix.local", "MasterPass#2026!".toCharArray(), "Obsidian");
        assertTrue(ctx.getVaultService().isVaultInitialized());
        assertTrue(ctx.getVaultSession().isUnlocked());

        long workCatId = ctx.getVaultService().listCategories().stream()
                .filter(c -> c.getName().equals("Work")).findFirst().orElseThrow().getId();
        Credential saved = ctx.getVaultService().addCredential(
                "GitHub", "github.com", "alex.dev", "Super$ecretPass99", workCatId, true, "2FA enabled");

        ctx.getVaultService().lockVault();
        assertFalse(ctx.getVaultSession().isUnlocked());
        assertThrows(IllegalStateException.class, () -> ctx.getVaultService().listAllCredentials());

        assertThrows(CryptoException.class, () -> ctx.getVaultService().unlockVault("WrongPass!".toCharArray()));
        ctx.getVaultService().unlockVault("MasterPass#2026!".toCharArray());
        assertTrue(ctx.getVaultSession().isUnlocked());

        // Change master password and re-unlock
        ctx.getVaultService().changeMasterPassword(
                "MasterPass#2026!".toCharArray(),
                "NewMasterPass#2027!".toCharArray(),
                "Updated hint");
        ctx.getVaultService().lockVault();
        assertThrows(CryptoException.class, () -> ctx.getVaultService().unlockVault("MasterPass#2026!".toCharArray()));
        ctx.getVaultService().unlockVault("NewMasterPass#2027!".toCharArray());

        Credential loaded = ctx.getVaultService().getCredential(saved.getId()).orElseThrow();
        assertEquals("Super$ecretPass99", loaded.getPassword());
    }

    @Test
    void crudCategoriesFavoritesSearchAndEncryptedAtRestVerification() throws Exception {
        Path dbPath = tempDir.resolve("quorix-crud.db");
        AppContext ctx = new AppContext(dbPath);
        ctx.getVaultService().createVault("user@quorix.local", "StrongVaultKey#88".toCharArray(), "");

        List<Category> cats = ctx.getVaultService().listCategories();
        assertEquals(7, cats.size());
        long workId = cats.stream().filter(c -> c.getName().equals("Work")).findFirst().orElseThrow().getId();

        // Create custom category, rename, and later delete with reassignment
        Category travel = ctx.getVaultService().createCategory("Travel", "Airlines & hotels", "folder_open");
        ctx.getVaultService().renameCategory(travel.getId(), "Travel & Passports", "Flights");

        Credential c1 = ctx.getVaultService().addCredential(
                "GitHub", "github.com", "dev@acme.io", "Gh!Strong#2026Pass", workId, true, "Org admin");
        Credential c2 = ctx.getVaultService().addCredential(
                "Delta Air", "delta.com", "traveler@acme.io", "Fl!ght99#SafePass", travel.getId(), false, "");

        // Verify SQLite never stores plaintext secrets
        try (Connection conn = ctx.getDatabaseManager().openConnection();
             PreparedStatement stmt = conn.prepareStatement("SELECT encrypted_website_name, encrypted_password, encrypted_username FROM credentials");
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                String encSite = rs.getString("encrypted_website_name");
                String encPw = rs.getString("encrypted_password");
                String encUser = rs.getString("encrypted_username");
                assertTrue(encPw.startsWith("v1:"));
                assertFalse(encPw.contains("Gh!Strong#2026Pass"));
                assertFalse(encSite.contains("GitHub"));
                assertFalse(encUser.contains("dev@acme.io"));
            }
        }

        // Favorites & search
        assertEquals(1, ctx.getVaultService().listFavorites().size());
        ctx.getVaultService().toggleFavorite(c2.getId(), true);
        assertEquals(2, ctx.getVaultService().listFavorites().size());

        List<Credential> search = ctx.getVaultService().searchAndFilter("delta", null, SortMode.NAME_ASC);
        assertEquals(1, search.size());
        assertEquals("https://delta.com", search.get(0).getWebsiteUrl());

        // Delete custom category -> c2 reassigned to "Other"
        ctx.getVaultService().deleteCategory(travel.getId());
        Credential c2After = ctx.getVaultService().getCredential(c2.getId()).orElseThrow();
        assertEquals("Other", c2After.getCategoryName());

        // Update & Delete
        ctx.getVaultService().updateCredential(c1.getId(), "GitHub Enterprise", "github.com", "dev2@acme.io",
                "Updated$99StrongPass", workId, false, "Updated note");
        Credential updated = ctx.getVaultService().getCredentialAndRecordAccess(c1.getId()).orElseThrow();
        assertEquals("GitHub Enterprise", updated.getWebsiteName());
        assertNotNull(updated.getLastAccessedAt());

        ctx.getVaultService().deleteCredential(c1.getId());
        assertEquals(1, ctx.getVaultService().listAllCredentials().size());
    }
}
