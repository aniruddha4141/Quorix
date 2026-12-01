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
        assertEquals("Google Passwords / Browser CSV", chromePreview.detectedFormat());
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

    @Test
    void googleAuthenticatorMigrationAndAegisJsonImportIntoAuthenticatorVault() throws Exception {
        Path db = tempDir.resolve("auth-2fa.db");
        AppContext ctx = new AppContext(db);
        ctx.getVaultService().createVault("Alex Chen", "MasterPass#2026!".toCharArray(), "");

        // Build a valid Google Authenticator protobuf MigrationPayload:
        // OtpParameters (field 1, wire 2): secret="12345678901234567890" (field 1), name="GitHub:alex" (field 2),
        // issuer="GitHub" (field 3), algorithm=SHA1 (field 4=1), digits=6 (field 5=1), type=TOTP (field 6=2)
        byte[] secret = "12345678901234567890".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        byte[] nameBytes = "GitHub:alex".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] issuerBytes = "GitHub".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        java.io.ByteArrayOutputStream inner = new java.io.ByteArrayOutputStream();
        inner.write(0x0A); inner.write(secret.length); inner.writeBytes(secret);
        inner.write(0x12); inner.write(nameBytes.length); inner.writeBytes(nameBytes);
        inner.write(0x1A); inner.write(issuerBytes.length); inner.writeBytes(issuerBytes);
        inner.write(0x20); inner.write(1);
        inner.write(0x28); inner.write(1);
        inner.write(0x30); inner.write(2);
        byte[] innerBytes = inner.toByteArray();
        java.io.ByteArrayOutputStream outer = new java.io.ByteArrayOutputStream();
        outer.write(0x0A); outer.write(innerBytes.length); outer.writeBytes(innerBytes);
        String b64 = Base64.getEncoder().encodeToString(outer.toByteArray());
        String migrationUri = "otpauth-migration://offline?data="
                + java.net.URLEncoder.encode(b64, java.nio.charset.StandardCharsets.UTF_8);

        var migPreview = ctx.getTotpImportService().parseText(migrationUri);
        assertEquals("Google Authenticator Migration", migPreview.detectedSource());
        assertEquals(1, migPreview.keys().size());
        assertEquals("GitHub", migPreview.keys().get(0).issuer());
        assertEquals("alex", migPreview.keys().get(0).accountName());
        assertEquals(1, ctx.getTotpImportService().importKeys(migPreview));

        String aegisJson = """
                {
                  "db": {
                    "entries": [
                      {
                        "type": "totp",
                        "name": "alex@proton.me",
                        "issuer": "Proton",
                        "info": { "secret": "JBSWY3DPEHPK3PXP", "algo": "SHA1", "digits": 6, "period": 30 }
                      }
                    ]
                  }
                }
                """;
        var aegisPreview = ctx.getTotpImportService().parseText(aegisJson);
        assertEquals("Aegis Authenticator JSON", aegisPreview.detectedSource());
        assertEquals(1, ctx.getTotpImportService().importKeys(aegisPreview));

        // Also verify direct QR PNG image decoding for Google Authenticator migration URI
        var matrix = new com.google.zxing.qrcode.QRCodeWriter().encode(
                migrationUri, com.google.zxing.BarcodeFormat.QR_CODE, 320, 320);
        java.awt.image.BufferedImage qrImg = com.google.zxing.client.j2se.MatrixToImageWriter.toBufferedImage(matrix);
        Path qrFile = tempDir.resolve("google-auth-export.png");
        javax.imageio.ImageIO.write(qrImg, "png", qrFile.toFile());
        var qrPreview = ctx.getTotpImportService().parseFile(qrFile);
        assertEquals("Google Authenticator Migration", qrPreview.detectedSource());
        assertEquals(1, qrPreview.keys().size());
        assertEquals("GitHub", qrPreview.keys().get(0).issuer());

        assertEquals(2, ctx.getVaultService().listTotpEntries().size());
    }

    @Test
    void skipAuditSupportsIndividualMultiSelectAndSkipAllPersistence() {
        Path db = tempDir.resolve("skip-audit.db");
        AppContext ctx = new AppContext(db);
        ctx.getVaultService().createVault("Alex", "MasterPass#2026!".toCharArray(), "");
        long catId = ctx.getVaultService().listCategories().get(0).getId();

        Credential c1 = ctx.getVaultService().addCredential("SiteA", "https://a.com", "u1", "weak1", catId, false, "");
        Credential c2 = ctx.getVaultService().addCredential("SiteB", "https://b.com", "u2", "weak2", catId, false, "");
        Credential c3 = ctx.getVaultService().addCredential("SiteC", "https://c.com", "u3", "weak3", catId, false, "");

        var all = ctx.getVaultService().listAllCredentials();
        assertEquals(3, ctx.getSecurityAuditService().analyze(all).getTotalIssueCount());

        // Skip individual & multiple
        var settings = ctx.getSettingsService().getSettings();
        settings.setAuditSkippedIds(java.util.Set.of(c1.getId(), c2.getId()));
        ctx.getSettingsService().save(settings);

        AppContext reloaded = new AppContext(db);
        var loadedSettings = reloaded.getSettingsService().getSettings();
        assertEquals(2, loadedSettings.getAuditSkippedIds().size());
        var filteredReport = reloaded.getSecurityAuditService().analyze(
                all, loadedSettings.getAuditSkippedIds(), loadedSettings.isAuditSkipAll());
        assertEquals(1, filteredReport.getTotalIssueCount());
        assertEquals(c3.getId(), filteredReport.getIssues().get(0).credential().getId());

        // Skip all clears all remaining audit alerts
        loadedSettings.setAuditSkipAll(true);
        reloaded.getSettingsService().save(loadedSettings);
        var skipAllReport = reloaded.getSecurityAuditService().analyze(all, java.util.Set.of(), true);
        assertEquals(0, skipAllReport.getTotalIssueCount());
        assertEquals(100, skipAllReport.getHealthScore());
    }

    @Test
    void faviconDomainResolverAndInitialsHandleWwwAndKnownIssuers() {
        assertEquals("boot.dev", com.quorix.passwordmanager.services.FaviconService.resolveDomain("https://www.boot.dev/learn"));
        assertEquals("boot.dev", com.quorix.passwordmanager.services.FaviconService.resolveDomain("www.boot.dev"));
        assertEquals("github.com", com.quorix.passwordmanager.services.FaviconService.resolveDomain("GitHub"));
        assertEquals("", com.quorix.passwordmanager.services.FaviconService.resolveDomain("Internal Lab"));

        Credential c = new Credential();
        c.setWebsiteName("www.boot.dev");
        assertEquals("BO", c.getInitials());
    }

    @Test
    void autoCategorizeSortsUncategorizedCredentialsIntoBuiltInCategories() {
        Path db = tempDir.resolve("autosort.db");
        AppContext ctx = new AppContext(db);
        ctx.getVaultService().createVault("autosort@quorix.dev", "MasterPass#2026!".toCharArray(), "Test");

        var categories = ctx.getVaultService().listCategories();
        long otherId = categories.stream()
                .filter(c -> "Other".equalsIgnoreCase(c.getName()))
                .findFirst().orElseThrow().getId();

        ctx.getVaultService().addCredential("GitHub", "https://github.com", "dev", "Pw#1234567890!", otherId, false, "", "");
        ctx.getVaultService().addCredential("com.facebook.katana", "https://android://xyz", "user", "Pw#1234567890!", otherId, false, "", "");
        ctx.getVaultService().addCredential("HDFC NetBanking", "https://netbanking.hdfcbank.com", "cust", "Pw#1234567890!", otherId, false, "", "");
        ctx.getVaultService().addCredential("Amazon", "https://www.amazon.in", "shop", "Pw#1234567890!", otherId, false, "", "");
        ctx.getVaultService().addCredential("Netflix", "https://netflix.com", "watch", "Pw#1234567890!", otherId, false, "", "");
        ctx.getVaultService().addCredential("Gmail", "https://mail.google.com", "me", "Pw#1234567890!", otherId, false, "", "");

        var res = ctx.getVaultService().autoCategorizeCredentials(true);
        assertEquals(6, res.scanned());
        assertEquals(6, res.updated());

        var updated = ctx.getVaultService().listAllCredentials();
        assertTrue(updated.stream().anyMatch(c -> "GitHub".equals(c.getWebsiteName()) && "Work".equals(c.getCategoryName())));
        assertTrue(updated.stream().anyMatch(c -> "com.facebook.katana".equals(c.getWebsiteName()) && "Social Media".equals(c.getCategoryName())));
        assertTrue(updated.stream().anyMatch(c -> "HDFC NetBanking".equals(c.getWebsiteName()) && "Banking".equals(c.getCategoryName())));
        assertTrue(updated.stream().anyMatch(c -> "Amazon".equals(c.getWebsiteName()) && "Shopping".equals(c.getCategoryName())));
        assertTrue(updated.stream().anyMatch(c -> "Netflix".equals(c.getWebsiteName()) && "Entertainment".equals(c.getCategoryName())));
        assertTrue(updated.stream().anyMatch(c -> "Gmail".equals(c.getWebsiteName()) && "Email".equals(c.getCategoryName())));
    }
}
