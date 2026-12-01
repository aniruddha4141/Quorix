package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.configuration.VaultProfileManager;
import com.quorix.passwordmanager.configuration.VaultProfileManager.VaultProfile;
import com.quorix.passwordmanager.models.VaultConfig;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.security.CryptoException;
import com.quorix.passwordmanager.utilities.IconFactory;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.Arrays;

/**
 * Vault unlock screen matching unlock_lock_vault/code.html.
 */
public class UnlockVaultController {

    @FXML private StackPane lockBrandIconBox;
    @FXML private Label ownerEmailLabel;
    @FXML private HBox profileSwitcherBox;
    @FXML private ComboBox<VaultProfile> profileCombo;
    @FXML private Button newUserBtn;
    @FXML private Label itemCountLabel;
    @FXML private StackPane keyIconHolder;
    @FXML private PasswordField passwordField;
    @FXML private TextField visiblePasswordField;
    @FXML private Button toggleVisibilityBtn;
    @FXML private HBox errorBanner;
    @FXML private StackPane errorIconHolder;
    @FXML private Label errorLabel;
    @FXML private Button unlockBtn;
    @FXML private Button quickUnlockBtn;
    @FXML private Button forgotBtn;
    @FXML private Button exitBtn;
    @FXML private StackPane modalOverlay;

    private NavigationManager navigation;
    private AppContext context;
    private boolean revealed = false;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        lockBrandIconBox.getChildren().setAll(IconFactory.createThemed("lock", 28, "-pv-on-primary-container"));
        keyIconHolder.getChildren().setAll(IconFactory.createThemed("key", 18, "-pv-outline"));
        errorIconHolder.getChildren().setAll(IconFactory.createThemed("warning", 16, "-pv-error"));

        toggleVisibilityBtn.setGraphic(IconFactory.createThemed("visibility", 18, "-pv-text-muted"));
        toggleVisibilityBtn.setOnAction(e -> togglePassword());

        unlockBtn.setGraphic(IconFactory.createThemed("lock_open", 18, "-pv-on-primary-container"));
        unlockBtn.setGraphicTextGap(8);
        unlockBtn.setOnAction(e -> attemptUnlock());

        AppSettings settings = context.getSettingsService().getSettings();
        boolean canQuickUnlock = settings.isQuickUnlockEnabled()
                && settings.getDpapiWrappedDek() != null
                && !settings.getDpapiWrappedDek().isBlank()
                && context.getWindowsHelloService().isSupportedPlatform();
        quickUnlockBtn.setVisible(canQuickUnlock);
        quickUnlockBtn.setManaged(canQuickUnlock);
        if (canQuickUnlock) {
            quickUnlockBtn.setGraphic(IconFactory.createThemed("verified_user", 18, "-pv-primary"));
            quickUnlockBtn.setGraphicTextGap(8);
            quickUnlockBtn.setOnAction(e -> attemptQuickUnlock(settings.getDpapiWrappedDek()));
        }

        exitBtn.setGraphic(IconFactory.createThemed("power_settings_new", 16, "-pv-text-muted"));
        exitBtn.setGraphicTextGap(6);
        exitBtn.setContentDisplay(ContentDisplay.LEFT);
        exitBtn.setOnAction(e -> Platform.exit());

        forgotBtn.setOnAction(e -> showForgotModal());

        passwordField.textProperty().bindBidirectional(visiblePasswordField.textProperty());
        passwordField.setOnAction(e -> attemptUnlock());
        visiblePasswordField.setOnAction(e -> attemptUnlock());
        bindInputGroupFocus(passwordField, visiblePasswordField);

        VaultConfig config = context.getVaultService().getVaultConfig().orElse(null);
        if (config != null) {
            ownerEmailLabel.setText(config.getOwnerEmail());
        }
        int count = context.getVaultService().getCredentialCountLockedSafe();
        itemCountLabel.setText(count + (count == 1 ? " item" : " items"));

        setupProfileSwitcher(config);

        modalOverlay.setOnMouseClicked(e -> {
            if (e.getTarget() == modalOverlay) {
                closeModal();
            }
        });

        Platform.runLater(() -> passwordField.requestFocus());
    }

    private void setupProfileSwitcher(VaultConfig config) {
        VaultProfileManager profileManager = context.getProfileManager();
        if (profileManager == null) {
            profileSwitcherBox.setVisible(false);
            profileSwitcherBox.setManaged(false);
            return;
        }
        String currentOwner = config != null ? config.getOwnerEmail() : "Quorix User";
        profileManager.registerOrUpdateProfile(currentOwner, context.getDatabaseManager().getDatabasePath());

        java.util.List<VaultProfile> profiles = profileManager.listProfiles();
        profileSwitcherBox.setVisible(true);
        profileSwitcherBox.setManaged(true);
        profileCombo.getItems().setAll(profiles);
        profileManager.getActiveProfile().ifPresent(active ->
                profiles.stream()
                        .filter(p -> p.getId().equals(active.getId()))
                        .findFirst()
                        .ifPresent(profileCombo::setValue));

        profileCombo.setOnAction(e -> {
            VaultProfile selected = profileCombo.getValue();
            if (selected == null) {
                return;
            }
            java.nio.file.Path selectedPath = java.nio.file.Path.of(selected.getDbPath()).toAbsolutePath();
            java.nio.file.Path currentPath = context.getDatabaseManager().getDatabasePath().toAbsolutePath();
            if (!selectedPath.equals(currentPath)) {
                profileManager.setActiveProfile(selected.getId());
                AppContext nextCtx = new AppContext(selectedPath, profileManager);
                navigation.switchContext(nextCtx);
                navigation.showUnlockVault();
            }
        });

        newUserBtn.setOnAction(e -> navigation.showWelcomeSetup(true));
    }

    private void togglePassword() {
        revealed = !revealed;
        passwordField.setVisible(!revealed);
        passwordField.setManaged(!revealed);
        visiblePasswordField.setVisible(revealed);
        visiblePasswordField.setManaged(revealed);
        toggleVisibilityBtn.setGraphic(IconFactory.createThemed(
                revealed ? "visibility_off" : "visibility", 18, "-pv-text-muted"));
    }

    private void attemptUnlock() {
        hideError();
        String raw = passwordField.getText();
        if (raw == null || raw.isEmpty()) {
            showError("Please enter your master password.");
            return;
        }
        char[] chars = raw.toCharArray();
        try {
            context.getVaultService().unlockVault(chars);
            passwordField.clear();
            navigation.navigateTo(AppRoute.DASHBOARD);
        } catch (CryptoException ex) {
            showError(ex.getMessage());
            passwordField.selectAll();
            passwordField.requestFocus();
        } finally {
            Arrays.fill(chars, '\0');
        }
    }

    private void attemptQuickUnlock(String dpapiWrappedDek) {
        hideError();
        setQuickUnlockBusy(true);
        quickUnlockBtn.setText("Waiting for Windows Hello...");

        final AppContext expectedContext = context;
        Thread worker = new Thread(() -> {
            try {
                expectedContext.getVaultService().unlockWithQuickUnlock(
                        expectedContext.getWindowsHelloService(), dpapiWrappedDek);
                Platform.runLater(() -> {
                    if (navigation.getContext() == expectedContext) {
                        navigation.navigateTo(AppRoute.DASHBOARD);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    setQuickUnlockBusy(false);
                    quickUnlockBtn.setText("Unlock with Windows Hello");
                    if (navigation.getContext() == expectedContext) {
                        showError(ex.getMessage());
                    }
                });
            }
        }, "quorix-hello-unlock");
        worker.setDaemon(true);
        worker.start();
    }

    private void setQuickUnlockBusy(boolean busy) {
        quickUnlockBtn.setDisable(busy);
        unlockBtn.setDisable(busy);
        passwordField.setDisable(busy);
        visiblePasswordField.setDisable(busy);
        toggleVisibilityBtn.setDisable(busy);
        forgotBtn.setDisable(busy);
        profileCombo.setDisable(busy);
        newUserBtn.setDisable(busy);
    }

    private static void bindInputGroupFocus(javafx.scene.control.TextInputControl... fields) {
        for (javafx.scene.control.TextInputControl field : fields) {
            field.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                javafx.scene.Parent group = field.getParent() != null ? field.getParent().getParent() : null;
                if (group != null) {
                    group.getStyleClass().remove("input-group-focused");
                    if (Boolean.TRUE.equals(isFocused)) {
                        group.getStyleClass().add("input-group-focused");
                    }
                }
            });
        }
    }

    private void showForgotModal() {
        VaultConfig config = context.getVaultService().getVaultConfig().orElse(null);
        String hint = (config != null && config.getPasswordHint() != null && !config.getPasswordHint().isBlank())
                ? "\"" + config.getPasswordHint() + "\""
                : "No password hint was saved for this vault.";

        VBox card = new VBox(16);
        card.getStyleClass().add("modal-card");
        card.setMaxWidth(440);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Master Password Recovery");
        title.getStyleClass().add("title-lg");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.getStyleClass().add("btn-ghost-icon");
        closeBtn.setGraphic(IconFactory.createThemed("close", 18, "-pv-text-muted"));
        closeBtn.setOnAction(e -> closeModal());
        header.getChildren().addAll(IconFactory.createThemed("info", 22, "-pv-warning"), title, spacer, closeBtn);

        Label p1 = new Label("Because Quorix uses zero-knowledge local encryption, your Master Password cannot be recovered or reset by Quorix support.");
        p1.getStyleClass().add("body-md");
        p1.getStyleClass().add("text-muted");
        p1.setWrapText(true);

        VBox hintBox = new VBox(4);
        hintBox.getStyleClass().add("surface-low-box");
        hintBox.setPadding(new Insets(12));
        Label hintLabel = new Label("Your saved hint");
        hintLabel.getStyleClass().addAll("label-md", "text-secondary");
        Label hintVal = new Label(hint);
        hintVal.getStyleClass().add("body-md");
        hintVal.setWrapText(true);
        hintBox.getChildren().addAll(hintLabel, hintVal);

        Label p2 = new Label("If you still cannot unlock your vault, you can create a new vault (which permanently erases existing encrypted data) or restore from a .quorixvault backup after creating a vault.");
        p2.getStyleClass().add("body-sm");
        p2.setWrapText(true);

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button resetBtn = new Button("Reset & Create New Vault");
        resetBtn.getStyleClass().add("btn-destructive");
        resetBtn.setOnAction(e -> showResetConfirmModal());
        Button okBtn = new Button("Got it");
        okBtn.getStyleClass().add("btn-primary");
        okBtn.setOnAction(e -> closeModal());
        footer.getChildren().addAll(resetBtn, okBtn);

        card.getChildren().addAll(header, p1, hintBox, p2, footer);
        modalOverlay.getChildren().setAll(card);
        modalOverlay.setManaged(true);
        modalOverlay.setVisible(true);
    }

    private void showResetConfirmModal() {
        VBox card = new VBox(16);
        card.getStyleClass().add("modal-card");
        card.setMaxWidth(420);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Permanently erase current vault?");
        title.getStyleClass().add("title-lg");
        header.getChildren().addAll(IconFactory.createThemed("delete_forever", 22, "-pv-error"), title);

        Label msg = new Label("This deletes all encrypted credentials in quorix.db and lets you set up a brand-new vault. This action cannot be undone.");
        msg.getStyleClass().addAll("body-md", "text-muted");
        msg.setWrapText(true);

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("btn-secondary");
        cancel.setOnAction(e -> closeModal());
        Button confirm = new Button("Erase & Start Over");
        confirm.getStyleClass().add("btn-destructive");
        confirm.setOnAction(e -> {
            context.getVaultService().resetVaultCompletely();
            closeModal();
            VaultProfileManager pm = context.getProfileManager();
            if (pm != null) {
                pm.removeProfileByDbPath(context.getDatabaseManager().getDatabasePath());
                java.util.Optional<VaultProfile> next = pm.getActiveProfile();
                if (next.isPresent()) {
                    AppContext nextCtx = new AppContext(java.nio.file.Path.of(next.get().getDbPath()), pm);
                    navigation.switchContext(nextCtx);
                    navigation.showUnlockVault();
                    return;
                }
            }
            navigation.showWelcomeSetup();
        });
        footer.getChildren().addAll(cancel, confirm);

        card.getChildren().addAll(header, msg, footer);
        modalOverlay.getChildren().setAll(card);
    }

    private void closeModal() {
        modalOverlay.setVisible(false);
        modalOverlay.setManaged(false);
        modalOverlay.getChildren().clear();
    }

    private void showError(String msg) {
        errorLabel.setText(msg);
        errorBanner.setVisible(true);
        errorBanner.setManaged(true);
    }

    private void hideError() {
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
    }
}
