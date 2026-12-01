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
                javafx.scene.Parent welcomeRoot = nav.getScene().getRoot();
                javafx.scene.control.Label stepPill = (javafx.scene.control.Label) welcomeRoot.lookup("#stepPillLabel");
                assertNotNull(stepPill, "#stepPillLabel should exist on Welcome screen");
                assertEquals("Step 1 of 3", stepPill.getText(), "Initial Welcome screen must start on Step 1");
                javafx.scene.Node step1Pane = welcomeRoot.lookup("#step1Pane");
                javafx.scene.Node step2Pane = welcomeRoot.lookup("#step2Pane");
                assertNotNull(step1Pane);
                assertNotNull(step2Pane);
                assertTrue(step1Pane.isVisible(), "Step 1 pane should be visible initially");
                assertFalse(step2Pane.isVisible(), "Step 2 pane should be hidden initially");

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
                        AppRoute.AUTHENTICATOR,
                        AppRoute.SECURITY_AUDIT,
                        AppRoute.SETTINGS,
                        AppRoute.BACKUP_RESTORE
                }) {
                    nav.navigateTo(route);
                }

                nav.navigateTo(AppRoute.PASSWORD_GENERATOR);
                javafx.scene.Parent root = nav.getScene().getRoot();
                root.applyCss();
                root.layout();

                javafx.scene.Node slider = root.lookup("#lengthSlider");
                assertNotNull(slider, "#lengthSlider should exist on Password Generator view");
                double sliderWidth = slider.getLayoutBounds().getWidth();
                assertTrue(sliderWidth > 200 && sliderWidth <= 840,
                        "Expected #lengthSlider width within card (<= 840px), got " + sliderWidth);

                javafx.scene.Node track = slider.lookup(".track");
                assertNotNull(track, ".track should exist inside #lengthSlider");
                double trackWidth = track.getLayoutBounds().getWidth();
                assertTrue(trackWidth > 200 && trackWidth <= 840,
                        "Expected slider .track width within card (<= 840px), got " + trackWidth);

                javafx.scene.Node strengthHost = root.lookup("#strengthBarHost");
                assertNotNull(strengthHost, "#strengthBarHost should exist on Password Generator view");
                javafx.scene.layout.Pane hostPane = (javafx.scene.layout.Pane) strengthHost;
                assertFalse(hostPane.getChildren().isEmpty(), "#strengthBarHost should contain strength segments");
                javafx.scene.Node innerBar = hostPane.getChildren().get(0);
                assertTrue(innerBar.getLayoutBounds().getWidth() > 100,
                        "Expected strength bar width > 100px, got " + innerBar.getLayoutBounds().getWidth());
                assertTrue(innerBar.getLayoutBounds().getHeight() >= 6,
                        "Expected strength bar height >= 6px, got " + innerBar.getLayoutBounds().getHeight());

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
