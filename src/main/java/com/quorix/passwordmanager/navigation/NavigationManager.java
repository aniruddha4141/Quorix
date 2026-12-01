package com.quorix.passwordmanager.navigation;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.configuration.AppTheme;
import com.quorix.passwordmanager.controllers.AddEditPasswordController;
import com.quorix.passwordmanager.controllers.AllPasswordsController;
import com.quorix.passwordmanager.controllers.AppShellController;
import com.quorix.passwordmanager.controllers.AuthenticatorController;
import com.quorix.passwordmanager.controllers.BackupRestoreController;
import com.quorix.passwordmanager.controllers.CategoriesController;
import com.quorix.passwordmanager.controllers.DashboardController;
import com.quorix.passwordmanager.controllers.FavoritesController;
import com.quorix.passwordmanager.controllers.PasswordDetailsController;
import com.quorix.passwordmanager.controllers.PasswordGeneratorController;
import com.quorix.passwordmanager.controllers.SecurityAuditController;
import com.quorix.passwordmanager.controllers.SettingsController;
import com.quorix.passwordmanager.controllers.UnlockVaultController;
import com.quorix.passwordmanager.controllers.WelcomeSetupController;
import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Coordinates scene switching, FXML view loading, theme application, modals, and toasts.
 */
public class NavigationManager {

    private final Stage primaryStage;
    private AppContext context;
    private final StackPane rootContainer;
    private final Scene scene;
    private final Consumer<AppSettings> settingsListener = this::onSettingsChanged;

    private AppShellController shellController;
    private Parent shellRoot;

    public NavigationManager(Stage primaryStage, AppContext context) {
        this.primaryStage = primaryStage;
        this.context = context;
        this.rootContainer = new StackPane();
        javafx.geometry.Rectangle2D visualBounds = javafx.stage.Screen.getPrimary().getVisualBounds();
        double initWidth = Math.min(1440, Math.max(920, visualBounds.getWidth() - 48));
        double initHeight = Math.min(900, Math.max(620, visualBounds.getHeight() - 48));
        this.scene = new Scene(rootContainer, initWidth, initHeight);

        applyTheme(context.getSettingsService().getSettings().getTheme());
        context.getSettingsService().addListener(settingsListener);

        // Global Ctrl+K shortcut to focus search bar when unlocked
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.K, KeyCombination.SHORTCUT_DOWN),
                () -> {
                    if (context.getVaultSession().isUnlocked() && shellController != null) {
                        shellController.focusSearch();
                    }
                }
        );

        // Track user activity to reset auto-lock inactivity timer
        scene.setOnMouseMoved(e -> context.getVaultSession().touch());
        scene.setOnKeyPressed(e -> context.getVaultSession().touch());
    }

    public Scene getScene() {
        return scene;
    }

    public Stage getPrimaryStage() {
        return primaryStage;
    }

    public AppContext getContext() {
        return context;
    }

    public void switchContext(AppContext newContext) {
        if (newContext == null || newContext == this.context) {
            return;
        }
        this.context.getSettingsService().removeListener(settingsListener);
        this.context.getClipboardService().clearImmediately();
        this.context.getVaultSession().lock();
        this.shellController = null;
        this.shellRoot = null;
        this.context = newContext;
        this.context.getSettingsService().addListener(settingsListener);
        applyTheme(this.context.getSettingsService().getSettings().getTheme());
    }

    public void applyTheme(AppTheme theme) {
        AppTheme effective = theme != null ? theme : AppTheme.QUORIX_DARK;
        scene.getStylesheets().clear();
        String baseCss = Objects.requireNonNull(getClass().getResource("/css/base.css")).toExternalForm();
        String themeCss = Objects.requireNonNull(getClass().getResource(effective.getStylesheetPath())).toExternalForm();
        scene.getStylesheets().addAll(themeCss, baseCss);
    }

    private void onSettingsChanged(AppSettings settings) {
        Runnable apply = () -> {
            applyTheme(settings != null ? settings.getTheme() : AppTheme.QUORIX_DARK);
            if (shellController != null && context.getVaultSession().isUnlocked()) {
                shellController.refreshStatusFooter();
            }
        };
        if (Platform.isFxApplicationThread()) {
            apply.run();
        } else {
            Platform.runLater(apply);
        }
    }

    public void showInitialScreen() {
        if (context.getVaultService().isVaultInitialized()) {
            showUnlockVault();
        } else {
            showWelcomeSetup();
        }
    }

    public void showWelcomeSetup() {
        showWelcomeSetup(false);
    }

    public void showWelcomeSetup(boolean creatingAdditionalProfile) {
        shellController = null;
        shellRoot = null;
        LoadedView<WelcomeSetupController> loaded = loadFxml("/views/WelcomeSetup.fxml");
        loaded.controller().init(this, context, creatingAdditionalProfile);
        setRootContent(loaded.root());
    }

    public void showUnlockVault() {
        shellController = null;
        shellRoot = null;
        LoadedView<UnlockVaultController> loaded = loadFxml("/views/UnlockVault.fxml");
        loaded.controller().init(this, context);
        setRootContent(loaded.root());
    }

    public void lockAndShowUnlock() {
        context.getClipboardService().clearImmediately();
        context.getVaultService().lockVault();
        showUnlockVault();
    }

    public void navigateTo(AppRoute route) {
        switch (route) {
            case WELCOME_SETUP -> showWelcomeSetup();
            case UNLOCK_VAULT -> lockAndShowUnlock();
            case DASHBOARD -> {
                ensureShell();
                LoadedView<DashboardController> view = loadFxml("/views/Dashboard.fxml");
                view.controller().init(this, context);
                shellController.setActiveRoute(AppRoute.DASHBOARD, view.root());
            }
            case ALL_PASSWORDS -> openAllPasswords(null, null);
            case FAVORITES -> {
                ensureShell();
                LoadedView<FavoritesController> view = loadFxml("/views/Favorites.fxml");
                view.controller().init(this, context);
                shellController.setActiveRoute(AppRoute.FAVORITES, view.root());
            }
            case CATEGORIES -> {
                ensureShell();
                LoadedView<CategoriesController> view = loadFxml("/views/Categories.fxml");
                view.controller().init(this, context);
                shellController.setActiveRoute(AppRoute.CATEGORIES, view.root());
            }
            case ADD_PASSWORD -> openAddPassword(null, null);
            case PASSWORD_GENERATOR -> {
                ensureShell();
                LoadedView<PasswordGeneratorController> view = loadFxml("/views/PasswordGenerator.fxml");
                view.controller().init(this, context);
                shellController.setActiveRoute(AppRoute.PASSWORD_GENERATOR, view.root());
            }
            case AUTHENTICATOR -> {
                ensureShell();
                LoadedView<AuthenticatorController> view = loadFxml("/views/Authenticator.fxml");
                view.controller().init(this, context);
                shellController.setActiveRoute(AppRoute.AUTHENTICATOR, view.root());
            }
            case SECURITY_AUDIT -> {
                ensureShell();
                LoadedView<SecurityAuditController> view = loadFxml("/views/SecurityAudit.fxml");
                view.controller().init(this, context);
                shellController.setActiveRoute(AppRoute.SECURITY_AUDIT, view.root());
            }
            case SETTINGS -> {
                ensureShell();
                LoadedView<SettingsController> view = loadFxml("/views/Settings.fxml");
                view.controller().init(this, context);
                shellController.setActiveRoute(AppRoute.SETTINGS, view.root());
            }
            case BACKUP_RESTORE -> {
                ensureShell();
                LoadedView<BackupRestoreController> view = loadFxml("/views/BackupRestore.fxml");
                view.controller().init(this, context);
                shellController.setActiveRoute(AppRoute.BACKUP_RESTORE, view.root());
            }
            default -> navigateTo(AppRoute.DASHBOARD);
        }
    }

    public void openAllPasswords(Long categoryId, String searchQuery) {
        ensureShell();
        LoadedView<AllPasswordsController> view = loadFxml("/views/AllPasswords.fxml");
        view.controller().init(this, context, categoryId, searchQuery);
        shellController.setActiveRoute(AppRoute.ALL_PASSWORDS, view.root());
    }

    public void openAddPassword(String prefilledPassword, Long defaultCategoryId) {
        ensureShell();
        LoadedView<AddEditPasswordController> view = loadFxml("/views/AddPassword.fxml");
        view.controller().initForCreate(this, context, prefilledPassword, defaultCategoryId);
        shellController.setActiveRoute(AppRoute.ALL_PASSWORDS, view.root());
    }

    public void openEditPassword(long credentialId) {
        ensureShell();
        LoadedView<AddEditPasswordController> view = loadFxml("/views/AddPassword.fxml");
        view.controller().initForEdit(this, context, credentialId);
        shellController.setActiveRoute(AppRoute.ALL_PASSWORDS, view.root());
    }

    public void openPasswordDetails(long credentialId) {
        ensureShell();
        LoadedView<PasswordDetailsController> view = loadFxml("/views/PasswordDetails.fxml");
        view.controller().init(this, context, credentialId);
        shellController.setActiveRoute(AppRoute.ALL_PASSWORDS, view.root());
    }

    public void refreshSidebarStats() {
        if (shellController != null) {
            shellController.refreshSidebarStats();
        }
    }

    public void showToast(String message, boolean isError) {
        if (shellController != null) {
            shellController.showToast(message, isError);
        }
    }

    public void showModal(Node content) {
        if (shellController != null) {
            shellController.showModal(content);
        }
    }

    public void closeModal() {
        if (shellController != null) {
            shellController.closeModal();
        }
    }

    public void triggerTopSearch(String query) {
        openAllPasswords(null, query);
    }

    private void ensureShell() {
        if (!context.getVaultSession().isUnlocked()) {
            throw new IllegalStateException("Cannot enter vault shell while vault is locked.");
        }
        if (shellRoot == null || shellController == null) {
            LoadedView<AppShellController> loaded = loadFxml("/views/AppShell.fxml");
            this.shellRoot = loaded.root();
            this.shellController = loaded.controller();
            this.shellController.init(this, context);
            setRootContent(shellRoot);
        }
        shellController.refreshSidebarStats();
    }

    private void setRootContent(Parent root) {
        root.setOpacity(0);
        rootContainer.getChildren().setAll(root);
        FadeTransition fade = new FadeTransition(Duration.millis(220), root);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.play();
    }

    private <T> LoadedView<T> loadFxml(String resourcePath) {
        try {
            URL url = getClass().getResource(resourcePath);
            if (url == null) {
                throw new IllegalStateException("FXML resource not found: " + resourcePath);
            }
            FXMLLoader loader = new FXMLLoader(url);
            Parent root = loader.load();
            T controller = loader.getController();
            return new LoadedView<>(root, controller);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load FXML view: " + resourcePath, e);
        }
    }

    private record LoadedView<T>(Parent root, T controller) {
    }
}
