package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppPaths;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.configuration.AppTheme;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;
import com.quorix.passwordmanager.services.UpdateCheckService.UpdateInfo;
import com.quorix.passwordmanager.utilities.DateFormatter;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Application preferences, 4-theme switcher, security timers, master password update, and app info.
 */
public class SettingsController {

    private static final Map<AppTheme, String[]> THEME_SWATCHES = Map.of(
            AppTheme.QUORIX_DARK, new String[]{"#0B0E17", "#1B1F2B", "#603CE2", "#CABEFF"},
            AppTheme.DAYLIGHT_PORCELAIN, new String[]{"#F8F9FF", "#FFFFFF", "#3B4CCA", "#1E30B2"},
            AppTheme.EMERALD_CIPHER, new String[]{"#0B1612", "#17221E", "#006C4A", "#68DBA9"},
            AppTheme.NORDIC_FROST, new String[]{"#0E141C", "#1A2029", "#006398", "#93CCFF"}
    );

    @FXML private Label themeDescLabel;
    @FXML private ComboBox<AppTheme> themeCombo;
    @FXML private GridPane themeCardsGrid;
    @FXML private ComboBox<String> autoLockCombo;
    @FXML private ComboBox<String> clipboardCombo;
    @FXML private HBox lockMinimizeRow;
    @FXML private CheckBox lockOnMinimizeCheck;
    @FXML private HBox quickUnlockRow;
    @FXML private Label quickUnlockDescLabel;
    @FXML private CheckBox quickUnlockCheck;
    @FXML private Button changeMasterPwBtn;
    @FXML private Label lastBackupInfoLabel;
    @FXML private Button manageBackupsBtn;
    @FXML private Label appVersionLabel;
    @FXML private Label dbPathLabel;
    @FXML private HBox checkUpdatesRow;
    @FXML private Label updateStatusLabel;
    @FXML private CheckBox checkUpdatesCheck;
    @FXML private Button checkUpdatesBtn;

    private NavigationManager navigation;
    private AppContext context;
    private boolean suppressQuickUnlockListener = false;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        AppSettings settings = context.getSettingsService().getSettings();

        themeCombo.getItems().setAll(AppTheme.values());
        themeCombo.setValue(settings.getTheme());
        updateThemeDescription(settings.getTheme());
        themeCombo.setOnAction(e -> {
            AppTheme selected = themeCombo.getValue();
            if (selected != null) {
                selectTheme(selected);
            }
        });
        renderThemeCards(settings.getTheme());

        autoLockCombo.getItems().setAll("1 minute", "5 minutes", "15 minutes", "30 minutes", "Never");
        autoLockCombo.setValue(formatMinutes(settings.getAutoLockMinutes()));
        autoLockCombo.setOnAction(e -> {
            AppSettings current = context.getSettingsService().getSettings();
            current.setAutoLockMinutes(parseMinutes(autoLockCombo.getValue()));
            context.getSettingsService().save(current);
            navigation.showToast("Auto-lock timeout updated", false);
        });

        clipboardCombo.getItems().setAll("15 seconds", "30 seconds", "60 seconds", "Never");
        clipboardCombo.setValue(formatSeconds(settings.getClipboardClearSeconds()));
        clipboardCombo.setOnAction(e -> {
            AppSettings current = context.getSettingsService().getSettings();
            current.setClipboardClearSeconds(parseSeconds(clipboardCombo.getValue()));
            context.getSettingsService().save(current);
            navigation.showToast("Clipboard clear timer updated", false);
        });

        lockOnMinimizeCheck.setSelected(settings.isLockOnMinimize());
        lockMinimizeRow.setOnMouseClicked(e -> {
            if (e.getTarget() != lockOnMinimizeCheck) {
                lockOnMinimizeCheck.setSelected(!lockOnMinimizeCheck.isSelected());
            }
        });
        lockOnMinimizeCheck.selectedProperty().addListener((obs, o, n) -> {
            AppSettings current = context.getSettingsService().getSettings();
            current.setLockOnMinimize(n);
            context.getSettingsService().save(current);
        });

        setupQuickUnlockPreference(settings);
        setupUpdatePreferences(settings);

        changeMasterPwBtn.setOnAction(e -> openChangeMasterPasswordModal());
        manageBackupsBtn.setOnAction(e -> navigation.navigateTo(AppRoute.BACKUP_RESTORE));

        if (settings.getLastBackupAt() != null) {
            lastBackupInfoLabel.setText("Last encrypted backup: " + DateFormatter.formatDateTime(settings.getLastBackupAt()));
        } else {
            lastBackupInfoLabel.setText("Last encrypted backup: No backup created yet");
        }

        appVersionLabel.setText(AppPaths.APP_NAME + " – Desktop Password Manager v" + AppPaths.APP_VERSION);
        dbPathLabel.setText(context.getDatabaseManager().getDatabasePath().toString());
    }

    private void setupQuickUnlockPreference(AppSettings settings) {
        boolean supported = context.getWindowsHelloService().isSupportedPlatform();
        quickUnlockCheck.setDisable(!supported);
        quickUnlockCheck.setSelected(supported && settings.isQuickUnlockEnabled());
        if (!supported) {
            quickUnlockDescLabel.setText("Windows Hello / DPAPI Quick Unlock is only available on Windows.");
            return;
        }
        quickUnlockRow.setOnMouseClicked(e -> {
            if (e.getTarget() != quickUnlockCheck) {
                quickUnlockCheck.setSelected(!quickUnlockCheck.isSelected());
            }
        });
        quickUnlockCheck.selectedProperty().addListener((obs, oldVal, newVal) -> {
            if (suppressQuickUnlockListener) {
                return;
            }
            AppSettings current = context.getSettingsService().getSettings();
            if (Boolean.TRUE.equals(newVal)) {
                try {
                    String wrapped = context.getWindowsHelloService()
                            .protectDek(context.getVaultSession().requireKey());
                    current.setQuickUnlockEnabled(true);
                    current.setDpapiWrappedDek(wrapped);
                    context.getSettingsService().save(current);
                    navigation.showToast("Windows Hello / Quick Unlock enabled", false);
                } catch (Exception ex) {
                    suppressQuickUnlockListener = true;
                    try {
                        quickUnlockCheck.setSelected(false);
                    } finally {
                        suppressQuickUnlockListener = false;
                    }
                    navigation.showToast("Unable to enable Quick Unlock: " + ex.getMessage(), true);
                }
            } else {
                current.setQuickUnlockEnabled(false);
                current.setDpapiWrappedDek("");
                context.getSettingsService().save(current);
                navigation.showToast("Windows Hello / Quick Unlock disabled", false);
            }
        });
    }

    private void setupUpdatePreferences(AppSettings settings) {
        checkUpdatesCheck.setSelected(settings.isCheckForUpdates());
        checkUpdatesRow.setOnMouseClicked(e -> {
            if (e.getTarget() != checkUpdatesCheck && e.getTarget() != checkUpdatesBtn) {
                checkUpdatesCheck.setSelected(!checkUpdatesCheck.isSelected());
            }
        });
        checkUpdatesCheck.selectedProperty().addListener((obs, oldVal, newVal) -> {
            AppSettings current = context.getSettingsService().getSettings();
            current.setCheckForUpdates(Boolean.TRUE.equals(newVal));
            context.getSettingsService().save(current);
        });

        context.getUpdateCheckService().getAvailableUpdate().ifPresent(info ->
                updateStatusLabel.setText("Update available: Quorix v" + info.latestVersion()
                        + " (open Notifications to download)"));

        checkUpdatesBtn.setOnAction(e -> {
            checkUpdatesBtn.setDisable(true);
            updateStatusLabel.setText("Checking GitHub Releases...");
            context.getUpdateCheckService().checkForUpdatesAsync().thenAccept(opt ->
                    Platform.runLater(() -> {
                        checkUpdatesBtn.setDisable(false);
                        if (opt.isPresent()) {
                            UpdateInfo info = opt.get();
                            updateStatusLabel.setText("Update available: Quorix v" + info.latestVersion());
                            navigation.refreshSidebarStats();
                            navigation.showToast("New version available: Quorix v" + info.latestVersion(), false);
                        } else {
                            updateStatusLabel.setText("You are up to date (v" + AppPaths.APP_VERSION + ")");
                            navigation.showToast("Quorix v" + AppPaths.APP_VERSION + " is up to date", false);
                        }
                    }));
        });
    }

    private void selectTheme(AppTheme theme) {
        context.getSettingsService().updateTheme(theme);
        themeCombo.setValue(theme);
        updateThemeDescription(theme);
        renderThemeCards(theme);
        navigation.showToast("Theme changed to " + theme.getDisplayName(), false);
    }

    private void updateThemeDescription(AppTheme theme) {
        themeDescLabel.setText(theme.getDisplayName() + " — " + theme.getDescription());
    }

    private void renderThemeCards(AppTheme active) {
        themeCardsGrid.getChildren().clear();
        AppTheme[] themes = AppTheme.values();
        for (int i = 0; i < themes.length; i++) {
            AppTheme theme = themes[i];
            boolean isSelected = theme == active;
            String[] palette = THEME_SWATCHES.get(theme);

            VBox card = new VBox(10);
            card.setPadding(new Insets(12));
            card.setStyle("-fx-background-color: " + palette[1] + ";"
                    + "-fx-border-color: " + (isSelected ? palette[3] : "-pv-outline-variant") + ";"
                    + "-fx-border-width: " + (isSelected ? "2" : "1") + ";"
                    + "-fx-border-radius: 12; -fx-background-radius: 12; -fx-cursor: hand;");

            HBox swatchRow = new HBox(6);
            swatchRow.setAlignment(Pos.CENTER_LEFT);
            for (String hex : palette) {
                Region dot = new Region();
                dot.setStyle("-fx-background-color: " + hex + "; -fx-border-color: rgba(128,128,128,0.35); -fx-border-radius: 9999; -fx-background-radius: 9999; -fx-min-width: 14; -fx-min-height: 14; -fx-max-width: 14; -fx-max-height: 14;");
                swatchRow.getChildren().add(dot);
            }

            Label name = new Label(theme.getDisplayName().replace(" (Default)", ""));
            String textHex = theme == AppTheme.DAYLIGHT_PORCELAIN ? "#0B1C30" : "#E6E9F5";
            name.setStyle("-fx-text-fill: " + textHex + "; -fx-font-size: 13px; -fx-font-weight: 600;");

            card.getChildren().addAll(swatchRow, name);
            card.setOnMouseClicked(e -> selectTheme(theme));
            themeCardsGrid.add(card, i, 0);
        }
    }

    private void openChangeMasterPasswordModal() {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(460);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Update Master Password");
        title.getStyleClass().add("title-lg");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.getStyleClass().add("btn-ghost-icon");
        closeBtn.setGraphic(IconFactory.createThemed("close", 18, "-pv-text-muted"));
        closeBtn.setOnAction(e -> navigation.closeModal());
        header.getChildren().addAll(IconFactory.createThemed("key", 20, "-pv-primary"), title, sp, closeBtn);

        PasswordField currentPwField = new PasswordField();
        currentPwField.setPromptText("Enter current master password");
        currentPwField.getStyleClass().addAll("field-input", "field-input-mono");

        PasswordField newPwField = new PasswordField();
        newPwField.setPromptText("Enter new master password (min 8 chars)");
        newPwField.getStyleClass().addAll("field-input", "field-input-mono");

        List<Region> segs = new ArrayList<>();
        HBox bar = UiComponents.createStrengthBarRow(segs);
        Label strengthLbl = new Label("Enter a new password");
        strengthLbl.getStyleClass().add("body-sm");
        newPwField.textProperty().addListener((obs, o, n) -> {
            if (n == null || n.isEmpty()) {
                segs.forEach(s -> s.getStyleClass().setAll("strength-seg-empty"));
                strengthLbl.setText("Enter a new password");
            } else {
                UiComponents.updateStrengthSegments(segs, strengthLbl, PasswordStrengthAnalyzer.analyze(n));
            }
        });

        PasswordField confirmPwField = new PasswordField();
        confirmPwField.setPromptText("Confirm new master password");
        confirmPwField.getStyleClass().addAll("field-input", "field-input-mono");

        String currentHint = context.getVaultSession().getPasswordHint();
        TextField hintField = new TextField(currentHint != null ? currentHint : "");
        hintField.setPromptText("Optional hint (never include password)");
        hintField.getStyleClass().add("field-input");

        Label errLbl = new Label();
        errLbl.getStyleClass().addAll("body-sm", "text-error");
        errLbl.setWrapText(true);
        errLbl.setVisible(false);
        errLbl.setManaged(false);

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("btn-secondary");
        cancel.setOnAction(e -> navigation.closeModal());
        Button save = new Button("Update Password");
        save.getStyleClass().add("btn-primary");
        save.setOnAction(e -> {
            char[] cur = currentPwField.getText().toCharArray();
            char[] next = newPwField.getText().toCharArray();
            try {
                if (!newPwField.getText().equals(confirmPwField.getText())) {
                    throw new IllegalArgumentException("New password confirmation does not match.");
                }
                context.getVaultService().changeMasterPassword(cur, next, hintField.getText());
                navigation.closeModal();
                navigation.showToast("Master password updated and encryption key re-wrapped", false);
            } catch (Exception ex) {
                errLbl.setText(ex.getMessage());
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            } finally {
                Arrays.fill(cur, '\0');
                Arrays.fill(next, '\0');
            }
        });
        footer.getChildren().addAll(cancel, save);

        modal.getChildren().addAll(
                header,
                labeled("Current master password", currentPwField),
                labeled("New master password", new VBox(6, newPwField, bar, strengthLbl)),
                labeled("Confirm new password", confirmPwField),
                labeled("Password hint (optional)", hintField),
                errLbl,
                footer
        );
        navigation.showModal(modal);
    }

    private VBox labeled(String text, javafx.scene.Node control) {
        Label lbl = new Label(text);
        lbl.getStyleClass().add("label-md");
        return new VBox(5, lbl, control);
    }

    private static String formatMinutes(int mins) {
        if (mins <= 0) return "Never";
        return mins == 1 ? "1 minute" : mins + " minutes";
    }

    private static int parseMinutes(String val) {
        if (val == null || val.equalsIgnoreCase("Never")) return 0;
        return Integer.parseInt(val.split("\\s+")[0]);
    }

    private static String formatSeconds(int secs) {
        if (secs <= 0) return "Never";
        return secs + " seconds";
    }

    private static int parseSeconds(String val) {
        if (val == null || val.equalsIgnoreCase("Never")) return 0;
        return Integer.parseInt(val.split("\\s+")[0]);
    }
}
