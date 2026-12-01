package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.configuration.AppTheme;
import com.quorix.passwordmanager.configuration.VaultProfileManager;
import com.quorix.passwordmanager.configuration.VaultProfileManager.VaultProfile;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/**
 * First-run vault onboarding and Master Password creation screen matching welcome_setup/code.html.
 */
public class WelcomeSetupController {

    @FXML private StackPane brandIconBox;
    @FXML private StackPane warningIconHolder;
    @FXML private StackPane keyIconHolder;
    @FXML private StackPane confirmIconHolder;
    @FXML private StackPane errorIconHolder;

    @FXML private StackPane step1Badge;
    @FXML private StackPane step2Badge;
    @FXML private StackPane step3Badge;
    @FXML private Label step1Label;
    @FXML private Label step2Label;
    @FXML private Label step3Label;

    @FXML private Label stepHeadingLabel;
    @FXML private Label stepSubheadingLabel;
    @FXML private Label stepPillLabel;

    @FXML private VBox step1Pane;
    @FXML private VBox step2Pane;
    @FXML private VBox step3Pane;

    @FXML private TextField ownerEmailField;
    @FXML private PasswordField masterPwField;
    @FXML private TextField masterPwVisibleField;
    @FXML private Button toggleMasterPwBtn;
    @FXML private HBox strengthBarHost;
    @FXML private Label strengthFeedbackLabel;

    @FXML private PasswordField confirmPwField;
    @FXML private TextField confirmPwVisibleField;
    @FXML private TextField hintField;
    @FXML private CheckBox ackCheckBox;

    @FXML private ComboBox<AppTheme> themeCombo;
    @FXML private ComboBox<String> autoLockCombo;
    @FXML private ComboBox<String> clipboardCombo;
    @FXML private CheckBox lockOnMinimizeCheck;

    @FXML private HBox errorBanner;
    @FXML private Label errorLabel;
    @FXML private Button unlockLinkBtn;
    @FXML private Button backBtn;
    @FXML private Button primaryBtn;

    private NavigationManager navigation;
    private AppContext context;
    private final List<Region> strengthSegments = new ArrayList<>();
    private boolean pwVisible = false;
    private boolean creatingAdditionalProfile = false;
    private int currentStep = 1;

    public void init(NavigationManager navigation, AppContext context) {
        init(navigation, context, false);
    }

    public void init(NavigationManager navigation, AppContext context, boolean creatingAdditionalProfile) {
        this.navigation = navigation;
        this.context = context;
        this.creatingAdditionalProfile = creatingAdditionalProfile;

        brandIconBox.getChildren().setAll(IconFactory.createThemed("shield_lock", 24, "-pv-on-primary-container"));
        warningIconHolder.getChildren().setAll(IconFactory.createThemed("gpp_maybe", 20, "-pv-warning"));
        keyIconHolder.getChildren().setAll(IconFactory.createThemed("key", 18, "-pv-outline"));
        confirmIconHolder.getChildren().setAll(IconFactory.createThemed("verified_user", 18, "-pv-outline"));
        errorIconHolder.getChildren().setAll(IconFactory.createThemed("warning", 16, "-pv-error"));

        toggleMasterPwBtn.setGraphic(IconFactory.createThemed("visibility", 18, "-pv-text-muted"));
        toggleMasterPwBtn.setOnAction(e -> togglePasswordVisibility());

        strengthBarHost.getChildren().setAll(UiComponents.createStrengthBarRow(strengthSegments));

        masterPwField.textProperty().bindBidirectional(masterPwVisibleField.textProperty());
        confirmPwField.textProperty().bindBidirectional(confirmPwVisibleField.textProperty());
        bindInputGroupFocus(masterPwField, masterPwVisibleField, confirmPwField, confirmPwVisibleField);

        masterPwField.textProperty().addListener((obs, oldV, newV) -> updateStrengthMeter(newV));

        themeCombo.getItems().setAll(AppTheme.values());
        themeCombo.setValue(context.getSettingsService().getSettings().getTheme());
        themeCombo.setOnAction(e -> {
            if (themeCombo.getValue() != null) {
                navigation.applyTheme(themeCombo.getValue());
            }
        });

        autoLockCombo.getItems().setAll("5 minutes", "15 minutes", "30 minutes", "Never");
        autoLockCombo.setValue("15 minutes");

        clipboardCombo.getItems().setAll("15 seconds", "30 seconds", "60 seconds", "Never");
        clipboardCombo.setValue("30 seconds");

        boolean vaultExists = context.getVaultService().isVaultInitialized();
        boolean showBackToExisting = creatingAdditionalProfile || vaultExists;
        unlockLinkBtn.setVisible(showBackToExisting);
        unlockLinkBtn.setManaged(showBackToExisting);
        if (creatingAdditionalProfile) {
            unlockLinkBtn.setText("Back to existing vaults");
        }
        unlockLinkBtn.setOnAction(e -> {
            navigation.applyTheme(context.getSettingsService().getSettings().getTheme());
            navigation.showUnlockVault();
        });

        backBtn.setOnAction(e -> handleBack());
        primaryBtn.setOnAction(e -> handleNextOrCreate());
        primaryBtn.setGraphic(IconFactory.createThemed("arrow_forward", 16, "-pv-on-primary-container"));
        primaryBtn.setGraphicTextGap(8);
        primaryBtn.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);

        setStep(1);
    }

    private void togglePasswordVisibility() {
        pwVisible = !pwVisible;
        masterPwField.setVisible(!pwVisible);
        masterPwField.setManaged(!pwVisible);
        masterPwVisibleField.setVisible(pwVisible);
        masterPwVisibleField.setManaged(pwVisible);

        confirmPwField.setVisible(!pwVisible);
        confirmPwField.setManaged(!pwVisible);
        confirmPwVisibleField.setVisible(pwVisible);
        confirmPwVisibleField.setManaged(pwVisible);

        toggleMasterPwBtn.setGraphic(IconFactory.createThemed(
                pwVisible ? "visibility_off" : "visibility", 18, "-pv-text-muted"));
    }

    private void updateStrengthMeter(String pw) {
        if (pw == null || pw.isEmpty()) {
            for (Region seg : strengthSegments) {
                seg.getStyleClass().setAll("strength-seg-empty");
            }
            strengthFeedbackLabel.getStyleClass().removeAll("text-error", "text-warning", "text-success");
            strengthFeedbackLabel.setText("Enter at least 8 characters (12+ recommended)");
            return;
        }
        PasswordStrengthAnalyzer.Assessment assessment = PasswordStrengthAnalyzer.analyze(pw);
        UiComponents.updateStrengthSegments(strengthSegments, strengthFeedbackLabel, assessment);
    }

    private void handleBack() {
        hideError();
        if (currentStep > 1) {
            setStep(currentStep - 1);
        }
    }

    private void handleNextOrCreate() {
        hideError();
        if (currentStep == 1) {
            setStep(2);
            return;
        }
        if (currentStep == 2) {
            if (!validateStep2()) {
                return;
            }
            setStep(3);
            return;
        }
        // Step 3: Create vault & save preferences
        createVaultAndEnter();
    }

    private boolean validateStep2() {
        String ownerName = ownerEmailField.getText() == null ? "" : ownerEmailField.getText().trim();
        if (ownerName.isEmpty()) {
            showError("Please enter your name.");
            return false;
        }
        String pw = masterPwField.getText();
        if (pw == null || pw.length() < 8) {
            showError("Master password must be at least 8 characters.");
            return false;
        }
        String confirm = confirmPwField.getText();
        if (!pw.equals(confirm)) {
            showError("Master password confirmation does not match.");
            return false;
        }
        if (!ackCheckBox.isSelected()) {
            showError("Please acknowledge that Quorix cannot recover a lost Master Password.");
            return false;
        }
        return true;
    }

    private void createVaultAndEnter() {
        char[] passwordChars = masterPwField.getText().toCharArray();
        String ownerName = ownerEmailField.getText() == null ? "" : ownerEmailField.getText().trim();
        try {
            VaultProfileManager profileManager = context.getProfileManager();
            AppContext targetContext = context;

            if (creatingAdditionalProfile && profileManager != null) {
                VaultProfile newProfile = profileManager.prepareNewProfile(ownerName);
                targetContext = new AppContext(java.nio.file.Path.of(newProfile.getDbPath()), profileManager);
            }

            AppSettings settings = targetContext.getSettingsService().getSettings();
            settings.setTheme(themeCombo.getValue() != null ? themeCombo.getValue() : AppTheme.QUORIX_DARK);
            settings.setAutoLockMinutes(parseMinutes(autoLockCombo.getValue()));
            settings.setClipboardClearSeconds(parseSeconds(clipboardCombo.getValue()));
            settings.setLockOnMinimize(lockOnMinimizeCheck.isSelected());
            targetContext.getSettingsService().save(settings);

            targetContext.getVaultService().createVault(ownerName, passwordChars, hintField.getText());
            if (profileManager != null) {
                profileManager.registerOrUpdateProfile(ownerName, targetContext.getDatabaseManager().getDatabasePath());
            }
            if (targetContext != context) {
                navigation.switchContext(targetContext);
            }
            navigation.navigateTo(AppRoute.DASHBOARD);
        } catch (Exception ex) {
            showError(ex.getMessage());
        } finally {
            java.util.Arrays.fill(passwordChars, '\0');
        }
    }

    private void setStep(int step) {
        this.currentStep = step;
        step1Pane.setVisible(step == 1);
        step1Pane.setManaged(step == 1);
        step2Pane.setVisible(step == 2);
        step2Pane.setManaged(step == 2);
        step3Pane.setVisible(step == 3);
        step3Pane.setManaged(step == 3);

        stepPillLabel.setText("Step " + step + " of 3");
        backBtn.setDisable(step == 1);

        if (step == 1) {
            stepHeadingLabel.setText("Welcome to Quorix");
            stepSubheadingLabel.setText("Zero-knowledge local password management for desktop.");
            primaryBtn.setText("Continue");
        } else if (step == 2) {
            stepHeadingLabel.setText("Set your Master Password");
            stepSubheadingLabel.setText("Choose a memorable passphrase of at least 12 characters.");
            primaryBtn.setText("Continue to Preferences");
        } else {
            stepHeadingLabel.setText("Security Preferences");
            stepSubheadingLabel.setText("Customize your vault theme, auto-lock timer, and clipboard protection.");
            primaryBtn.setText("Create Encrypted Vault");
        }

        styleStepIndicator(step1Badge, step1Label, 1, step);
        styleStepIndicator(step2Badge, step2Label, 2, step);
        styleStepIndicator(step3Badge, step3Label, 3, step);
    }

    private void styleStepIndicator(StackPane badge, Label label, int stepNum, int activeStep) {
        badge.getChildren().clear();
        label.getStyleClass().removeAll("text-primary", "text-muted");
        if (stepNum < activeStep) {
            badge.setStyle("-fx-background-color: -pv-success-container; -fx-min-width: 28; -fx-min-height: 28; -fx-max-width: 28; -fx-max-height: 28; -fx-background-radius: 9999;");
            badge.getChildren().add(IconFactory.createThemed("check", 15, "-pv-on-success-container"));
        } else if (stepNum == activeStep) {
            badge.setStyle("-fx-background-color: -pv-primary-container; -fx-min-width: 28; -fx-min-height: 28; -fx-max-width: 28; -fx-max-height: 28; -fx-background-radius: 9999;");
            Label num = new Label(Integer.toString(stepNum));
            num.setStyle("-fx-text-fill: -pv-on-primary-container; -fx-font-size: 12px; -fx-font-weight: 600;");
            badge.getChildren().add(num);
            label.getStyleClass().add("text-primary");
        } else {
            badge.setStyle("-fx-background-color: -pv-surface-high; -fx-border-color: -pv-outline-variant; -fx-border-width: 1; -fx-border-radius: 9999; -fx-min-width: 28; -fx-min-height: 28; -fx-max-width: 28; -fx-max-height: 28; -fx-background-radius: 9999;");
            Label num = new Label(Integer.toString(stepNum));
            num.setStyle("-fx-text-fill: -pv-text-muted; -fx-font-size: 12px; -fx-font-weight: 600;");
            badge.getChildren().add(num);
            label.getStyleClass().add("text-muted");
        }
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorBanner.setVisible(true);
        errorBanner.setManaged(true);
    }

    private void hideError() {
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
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

    private static int parseMinutes(String val) {
        if (val == null || val.equalsIgnoreCase("Never")) return 0;
        return Integer.parseInt(val.split("\\s+")[0]);
    }

    private static int parseSeconds(String val) {
        if (val == null || val.equalsIgnoreCase("Never")) return 0;
        return Integer.parseInt(val.split("\\s+")[0]);
    }
}
