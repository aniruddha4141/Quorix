package com.quorix.passwordmanager;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.navigation.NavigationManager;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.scene.image.Image;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.InputStream;
import java.time.Instant;

/**
 * Primary JavaFX entry point for Quorix – Password Manager.
 */
public class QuorixApplication extends Application {

    private AppContext appContext;
    private NavigationManager navigationManager;
    private Timeline autoLockMonitor;

    @Override
    public void start(Stage primaryStage) {
        loadBundledFonts();

        this.appContext = new AppContext();
        this.navigationManager = new NavigationManager(primaryStage, appContext);

        primaryStage.setTitle("Quorix – Password Manager");
        loadWindowIcon(primaryStage);
        javafx.geometry.Rectangle2D visualBounds = javafx.stage.Screen.getPrimary().getVisualBounds();
        primaryStage.setMinWidth(Math.min(1080, Math.max(820, visualBounds.getWidth() * 0.80)));
        primaryStage.setMinHeight(Math.min(720, Math.max(580, visualBounds.getHeight() * 0.80)));
        primaryStage.setScene(navigationManager.getScene());
        primaryStage.centerOnScreen();

        // Lock on minimize preference
        primaryStage.iconifiedProperty().addListener((obs, wasMin, isMin) -> {
            AppContext activeCtx = navigationManager.getContext();
            if (isMin && activeCtx.getVaultSession().isUnlocked()) {
                AppSettings settings = activeCtx.getSettingsService().getSettings();
                if (settings.isLockOnMinimize()) {
                    navigationManager.lockAndShowUnlock();
                }
            }
        });

        startAutoLockMonitor();
        navigationManager.showInitialScreen();
        primaryStage.show();
    }

    @Override
    public void stop() {
        if (autoLockMonitor != null) {
            autoLockMonitor.stop();
        }
        AppContext activeCtx = navigationManager != null ? navigationManager.getContext() : appContext;
        if (activeCtx != null) {
            activeCtx.getClipboardService().clearImmediately();
            activeCtx.getVaultSession().lock();
        }
    }

    private void startAutoLockMonitor() {
        autoLockMonitor = new Timeline(new KeyFrame(Duration.seconds(10), e -> {
            AppContext activeCtx = navigationManager != null ? navigationManager.getContext() : appContext;
            if (activeCtx == null || !activeCtx.getVaultSession().isUnlocked()) {
                return;
            }
            int timeoutMinutes = activeCtx.getSettingsService().getSettings().getAutoLockMinutes();
            if (timeoutMinutes <= 0) {
                return;
            }
            Instant lastActivity = activeCtx.getVaultSession().getLastActivityAt();
            if (lastActivity != null) {
                long elapsedSeconds = java.time.Duration.between(lastActivity, Instant.now()).toSeconds();
                if (elapsedSeconds >= timeoutMinutes * 60L) {
                    navigationManager.lockAndShowUnlock();
                }
            }
        }));
        autoLockMonitor.setCycleCount(Timeline.INDEFINITE);
        autoLockMonitor.play();
    }

    private void loadWindowIcon(Stage stage) {
        try (InputStream is = getClass().getResourceAsStream("/images/quorix-icon.png")) {
            if (is != null) {
                stage.getIcons().add(new Image(is));
            }
        } catch (Exception ignored) {
            // Optional window icon
        }
    }

    private void loadBundledFonts() {
        loadFont("/fonts/Inter.ttf");
        loadFont("/fonts/JetBrainsMono.ttf");
    }

    private void loadFont(String resourcePath) {
        try (InputStream is = getClass().getResourceAsStream(resourcePath)) {
            if (is != null) {
                Font.loadFont(is, 14);
            }
        } catch (Exception ignored) {
            // Fall back to system sans-serif/monospace if font resource is unavailable
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
