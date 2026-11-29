package com.quorix.passwordmanager;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.AuditReport;
import com.quorix.passwordmanager.models.BackupPayload;
import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.security.CryptoException;
import com.quorix.passwordmanager.services.BackupService.RestoreMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SecurityAuditAndBackupTest {

    @TempDir
    Path tempDir;

    @Test
    void auditDetectsWeakReusedAndDuplicateCredentials() {
        Path dbPath = tempDir.resolve("audit.db");
        AppContext ctx = new AppContext(dbPath);
        ctx.getVaultService().createVault("audit@quorix.local", "AuditMaster#2026".toCharArray(), "");

        long workId = ctx.getVaultService().listCategories().stream()
                .filter(c -> c.getName().equals("Work")).findFirst().orElseThrow().getId();

        ctx.getVaultService().addCredential("Amazon", "amazon.com", "alex@me.com", "123456", workId, false, "");
        ctx.getVaultService().addCredential("Figma", "figma.com", "alex@me.com", "Shared$StrongPass99!", workId, false, "");
        ctx.getVaultService().addCredential("Netflix", "netflix.com", "alex@me.com", "Shared$StrongPass99!", workId, false, "");
        ctx.getVaultService().addCredential("Netflix", "netflix.com", "alex@me.com", "Unique$StrongPass88!", workId, false, "");

        List<Credential> all = ctx.getVaultService().listAllCredentials();
        AuditReport report = ctx.getSecurityAuditService().analyze(all);

        assertEquals(4, report.getTotalCredentials());
        assertEquals(1, report.getWeakCount());
        assertEquals(1, report.getReusedCount());
        assertEquals(2, report.getReusedSiteCount());
        assertEquals(1, report.getDuplicateCount());
        assertTrue(report.getHealthScore() < 100);
    }

    @Test
    void encryptedBackupExportValidateAndRestoreModes() throws Exception {
        Path db1 = tempDir.resolve("source.db");
        AppContext srcCtx = new AppContext(db1);
        char[] masterPw = "BackupMaster#2026!".toCharArray();
        srcCtx.getVaultService().createVault("backup@quorix.local", masterPw, "");

        Category custom = srcCtx.getVaultService().createCategory("Cloud", "Cloud infra", "folder_open");
        srcCtx.getVaultService().addCredential("AWS", "aws.amazon.com", "root@acme.io", "Aws!99#VaultSecret", custom.getId(), true, "Prod");
        srcCtx.getVaultService().addCredential("Cloudflare", "dash.cloudflare.com", "dns@acme.io", "Cf!88#VaultSecret", custom.getId(), false, "");

        Path archiveFile = tempDir.resolve("vault.quorixvault");
        int exported = srcCtx.getBackupService().exportEncryptedBackup(archiveFile, masterPw);
        assertEquals(2, exported);
        assertTrue(Files.exists(archiveFile));

        // Ensure archive on disk does NOT contain plaintext secrets
        String rawArchive = Files.readString(archiveFile);
        assertFalse(rawArchive.contains("Aws!99#VaultSecret"));
        assertFalse(rawArchive.contains("Cf!88#VaultSecret"));
        assertTrue(rawArchive.contains("QUORIX_VAULT_BACKUP"));

        // Wrong password rejected
        assertThrows(CryptoException.class, () ->
                srcCtx.getBackupService().decryptAndValidateBackup(archiveFile, "WrongPassword!".toCharArray()));

        // Tampered archive rejected
        Path tampered = tempDir.resolve("tampered.quorixvault");
        Files.writeString(tampered, rawArchive.replace("\"version\" : 1", "\"version\" : 99"));
        assertThrows(IllegalArgumentException.class, () ->
                srcCtx.getBackupService().decryptAndValidateBackup(tampered, masterPw));

        // Restore into a fresh vault
        Path db2 = tempDir.resolve("target.db");
        AppContext dstCtx = new AppContext(db2);
        dstCtx.getVaultService().createVault("new@quorix.local", "TargetMaster#2026!".toCharArray(), "");

        BackupPayload payload = dstCtx.getBackupService().decryptAndValidateBackup(archiveFile, masterPw);
        assertEquals(2, payload.getCredentials().size());

        int merged = dstCtx.getBackupService().restoreBackup(payload, RestoreMode.MERGE);
        assertEquals(2, merged);
        assertEquals(2, dstCtx.getVaultService().listAllCredentials().size());

        // Merging same archive again skips duplicates
        int mergedAgain = dstCtx.getBackupService().restoreBackup(payload, RestoreMode.MERGE);
        assertEquals(0, mergedAgain);

        // Replace mode cleanly replaces
        int replaced = dstCtx.getBackupService().restoreBackup(payload, RestoreMode.REPLACE);
        assertEquals(2, replaced);
        assertEquals(2, dstCtx.getVaultService().listAllCredentials().size());
    }
}
