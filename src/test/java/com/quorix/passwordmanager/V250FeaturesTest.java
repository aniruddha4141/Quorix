package com.quorix.passwordmanager;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.security.CryptoException;
import com.quorix.passwordmanager.security.TotpService;
import com.quorix.passwordmanager.security.WindowsHelloService;
import com.quorix.passwordmanager.services.CsvImportService.CsvImportPreview;
import com.quorix.passwordmanager.services.CsvImportService.ImportResult;
import com.quorix.passwordmanager.services.UpdateCheckService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class V250FeaturesTest {

    @TempDir
    Path tempDir;

    @Test
    void totpMatchesRfc6238VectorAndOtpAuthUri() {
        // RFC 6238 SHA-1 test vector for ASCII "12345678901234567890" (Base32: GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ)
        // At t = 59s, TOTP = 94287082 (8 digits) -> 6-digit truncation = 287082
        String uri = "otpauth://totp/Quorix:alex@quorix.dev?secret=GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ&algorithm=SHA1&digits=6&period=30";
        TotpService.TotpSnapshot snap = TotpService.generate(uri, Instant.ofEpochSecond(59));
        assertEquals("287082", snap.code());
        assertEquals("287 082", snap.formattedCode());
        assertEquals(1, snap.remainingSeconds());

        TotpService.TotpSnapshot rawSnap = TotpService.generate("gezd gnbv gy3t qojq gezd gnbv gy3t qojq", Instant.ofEpochSecond(59));
        assertEquals("287082", rawSnap.code());
        assertFalse(TotpService.isValid("not!valid!base32"));
    }

    @Test
    void totpSecretEncryptsAtRestAndSurvivesVaultReload() {
        Path db = tempDir.resolve("totp-vault.db");
        AppContext ctx1 = new AppContext(db);
        ctx1.getVaultService().createVault("totp@quorix.dev", "MasterPass#2026!".toCharArray(), "hint");
        long catId = ctx1.getVaultService().listCategories().get(0).getId();

        Credential saved = ctx1.getVaultService().addCredential(
                "GitHub", "https://github.com", "alex", "Strong#Pass99!", catId, true, "notes", "JBSWY3DPEHPK3PXP");
        assertEquals("JBSWY3DPEHPK3PXP", saved.getTotpSecret());

        // Reload in a fresh AppContext
        AppContext ctx2 = new AppContext(db);
        ctx2.getVaultService().unlockVault("MasterPass#2026!".toCharArray());
        Credential reloaded = ctx2.getVaultService().getCredential(saved.getId()).orElseThrow();
        assertEquals("JBSWY3DPEHPK3PXP", reloaded.getTotpSecret());
        assertTrue(reloaded.hasTotp());
    }

    @Test
    void csvImporterParsesChromeAndBitwardenExportsWithTotp() throws Exception {
        Path db = tempDir.resolve("csv-import.db");
        AppContext ctx = new AppContext(db);
        ctx.getVaultService().createVault("csv@quorix.dev", "MasterPass#2026!".toCharArray(), "");

        Path chromeCsv = tempDir.resolve("chrome.csv");
        Files.writeString(chromeCsv, """
                name,url,username,password,note
                Example Site,https://example.com,user1,Pass#1234,"Line 1
                Line 2"
                "",https://portal.dev,admin,Admin#9999,
                """);

        CsvImportPreview chromePreview = ctx.getCsvImportService().parseCsv(chromeCsv);
        assertEquals("Chrome / Edge CSV", chromePreview.detectedFormat());
        assertEquals(2, chromePreview.entries().size());
        ImportResult chromeRes = ctx.getCsvImportService().importPreview(chromePreview, true);
        assertEquals(2, chromeRes.importedCount());

        // Re-importing the same CSV should skip duplicates
        ImportResult dupRes = ctx.getCsvImportService().importPreview(chromePreview, true);
        assertEquals(0, dupRes.importedCount());
        assertEquals(2, dupRes.skippedDuplicates());

        Path bwCsv = tempDir.resolve("bitwarden.csv");
        Files.writeString(bwCsv, """
                folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp
                Cloud,1,login,AWS Console,prod root,,0,https://console.aws.amazon.com,root@org.dev,Aws$Secret99!,JBSWY3DPEHPK3PXP
                ,0,note,Secure Note,ignore me,,,,,
                """);
        CsvImportPreview bwPreview = ctx.getCsvImportService().parseCsv(bwCsv);
        assertEquals("Bitwarden CSV", bwPreview.detectedFormat());
        assertEquals(1, bwPreview.entries().size());
        ImportResult bwRes = ctx.getCsvImportService().importPreview(bwPreview, true);
        assertEquals(1, bwRes.importedCount());

        List<Credential> all = ctx.getVaultService().listAllCredentials();
        assertEquals(3, all.size());
        Credential aws = all.stream().filter(c -> "AWS Console".equals(c.getWebsiteName())).findFirst().orElseThrow();
        assertTrue(aws.isFavorite());
        assertEquals("Cloud", aws.getCategoryName());
        assertEquals("JBSWY3DPEHPK3PXP", aws.getTotpSecret());
    }

    @Test
    void quickUnlockBridgeWrapsAndUnwrapsDekAndHandlesCancellation() {
        Path db = tempDir.resolve("hello-vault.db");
        AppContext ctx = new AppContext(db);
        ctx.getVaultService().createVault("hello@quorix.dev", "MasterPass#2026!".toCharArray(), "");

        WindowsHelloService mockHello = new WindowsHelloService(new WindowsHelloService.DpapiBridge() {
            @Override
            public String protect(byte[] rawDek) {
                return "DPAPI:" + Base64.getEncoder().encodeToString(rawDek);
            }

            @Override
            public byte[] unprotectWithVerification(String protectedBlob) {
                if ("CANCEL".equals(protectedBlob)) {
                    throw new CryptoException("Windows Hello verification was cancelled.");
                }
                return Base64.getDecoder().decode(protectedBlob.substring("DPAPI:".length()));
            }
        });

        String wrapped = mockHello.protectDek(ctx.getVaultSession().requireKey());
        ctx.getVaultService().lockVault();
        assertFalse(ctx.getVaultSession().isUnlocked());

        assertThrows(CryptoException.class, () -> ctx.getVaultService().unlockWithQuickUnlock(mockHello, "CANCEL"));
        assertFalse(ctx.getVaultSession().isUnlocked());

        ctx.getVaultService().unlockWithQuickUnlock(mockHello, wrapped);
        assertTrue(ctx.getVaultSession().isUnlocked());
        assertEquals("hello@quorix.dev", ctx.getVaultSession().getOwnerEmail());
    }

    @Test
    void updateCheckEvaluatesSemverCorrectly() {
        Optional<UpdateCheckService.UpdateInfo> newer = UpdateCheckService.evaluateRelease(
                "2.5.0", "v2.6.0", "Quorix v2.6.0", "https://github.com/aniruddha4141/Quorix/releases/tag/v2.6.0");
        assertTrue(newer.isPresent());
        assertEquals("2.6.0", newer.get().latestVersion());

        assertTrue(UpdateCheckService.evaluateRelease("2.5.0", "v2.5.0", "Current", "").isEmpty());
        assertTrue(UpdateCheckService.evaluateRelease("2.5.0", "v2.4.0", "Older", "").isEmpty());
    }

    @Test
    void multiUserProfilesAreIsolatedOnSameDevice() {
        Path rootDir = tempDir.resolve("quorix-home");
        com.quorix.passwordmanager.configuration.VaultProfileManager pm =
                new com.quorix.passwordmanager.configuration.VaultProfileManager(rootDir);

        AppContext aliceCtx = new AppContext(pm);
        aliceCtx.getVaultService().createVault("Alice Chen", "AlicePass#2026!".toCharArray(), "");
        pm.registerOrUpdateProfile("Alice Chen", aliceCtx.getDatabaseManager().getDatabasePath());
        long aliceCat = aliceCtx.getVaultService().listCategories().get(0).getId();
        aliceCtx.getVaultService().addCredential("AliceSite", "https://alice.dev", "alice", "Secret#1234", aliceCat, false, "");

        var bobProfile = pm.createNewProfile("Bob Rivera");
        AppContext bobCtx = new AppContext(Path.of(bobProfile.getDbPath()), pm);
        bobCtx.getVaultService().createVault("Bob Rivera", "BobPass#2026!".toCharArray(), "");

        assertEquals(2, pm.listProfiles().size());
        assertEquals(1, aliceCtx.getVaultService().getCredentialCountLockedSafe());
        assertEquals(0, bobCtx.getVaultService().getCredentialCountLockedSafe());
        assertEquals("Bob Rivera", pm.getActiveProfile().orElseThrow().getDisplayName());

        pm.setActiveProfile(pm.listProfiles().get(0).getId());
        assertEquals("Alice Chen", pm.getActiveProfile().orElseThrow().getDisplayName());
    }
}
