package com.quorix.passwordmanager;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppTheme;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class JavaFxViewsAndThemesTest {

    @TempDir
    Path tempDir;

    @BeforeAll
    static void initJavaFxToolkit() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS), "JavaFX toolkit failed to start");
    }

    @Test
    void allTwelveScreensAndFourThemesRenderWithoutErrors() throws Exception {
        Path dbPath = tempDir.resolve("fx-smoke.db");
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                Stage stage = new Stage();
                AppContext ctx = new AppContext(dbPath);
                NavigationManager nav = new NavigationManager(stage, ctx);

                // 1. Welcome & Setup
                nav.showInitialScreen();

                // Create vault & seed 1 credential for details/edit views
                ctx.getVaultService().createVault("smoke@quorix.local", "SmokeMaster#2026!".toCharArray(), "hint");
                long workId = ctx.getVaultService().listCategories().get(0).getId();
                Credential cred = ctx.getVaultService().addCredential(
                        "GitHub", "https://github.com", "smoke@dev.io", "Weak123", workId, true, "Test note");

                // 2. Unlock Vault
                nav.lockAndShowUnlock();
                ctx.getVaultService().unlockVault("SmokeMaster#2026!".toCharArray());

                // 3-12. Every authenticated screen + theme switching across all 4 themes
                for (AppTheme theme : AppTheme.values()) {
                    ctx.getSettingsService().updateTheme(theme);
                    assertFalse(nav.getScene().getStylesheets().isEmpty());
                }

                for (AppRoute route : new AppRoute[]{
                        AppRoute.DASHBOARD,
                        AppRoute.ALL_PASSWORDS,
                        AppRoute.FAVORITES,
                        AppRoute.CATEGORIES,
                        AppRoute.ADD_PASSWORD,
                        AppRoute.PASSWORD_GENERATOR,
                        AppRoute.SECURITY_AUDIT,
                        AppRoute.SETTINGS,
                        AppRoute.BACKUP_RESTORE
                }) {
                    nav.navigateTo(route);
                }

                nav.openPasswordDetails(cred.getId());
                nav.openEditPassword(cred.getId());
                nav.showToast("Smoke check passed", false);
                nav.closeModal();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(30, TimeUnit.SECONDS), "JavaFX UI smoke test timed out");
        if (failure.get() != null) {
            fail("JavaFX UI smoke test failed", failure.get());
        }
    }
}
