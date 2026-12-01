package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.security.PasswordGeneratorService;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;
import com.quorix.passwordmanager.security.TotpService;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import java.util.ArrayList;
import java.util.List;

/**
 * Add & Edit Credential form matching add_password/code.html.
 */
public class AddEditPasswordController {

    @FXML private Button backBtn;
    @FXML private Label headerTitleLabel;
    @FXML private Button cancelBtn;
    @FXML private Button saveBtn;

    @FXML private TextField websiteNameField;
    @FXML private TextField websiteUrlField;
    @FXML private StackPane userIconHolder;
    @FXML private TextField usernameField;

    @FXML private Button generateInlineBtn;
    @FXML private StackPane keyIconHolder;
    @FXML private PasswordField passwordField;
    @FXML private TextField passwordVisibleField;
    @FXML private Button togglePwBtn;
    @FXML private HBox strengthBarHost;
    @FXML private Label strengthFeedbackLabel;

    @FXML private ComboBox<Category> categoryCombo;
    @FXML private HBox favoriteBox;
    @FXML private StackPane favStarIconHolder;
    @FXML private CheckBox favoriteCheck;
    @FXML private StackPane totpIconHolder;
    @FXML private TextField totpSecretField;
    @FXML private Label totpPreviewLabel;
    @FXML private TextArea notesArea;

    @FXML private HBox errorBanner;
    @FXML private StackPane errorIconHolder;
    @FXML private Label errorLabel;

    private NavigationManager navigation;
    private AppContext context;
    private Long editingCredentialId;
    private final List<Region> strengthSegments = new ArrayList<>();
    private boolean pwVisible = false;

    public void initForCreate(NavigationManager navigation, AppContext context,
                              String prefilledPassword, Long defaultCategoryId) {
        this.editingCredentialId = null;
        setupCommon(navigation, context);
        headerTitleLabel.setText("Add New Password");

        if (defaultCategoryId != null) {
            categoryCombo.getItems().stream()
                    .filter(c -> c.getId() == defaultCategoryId)
                    .findFirst()
                    .ifPresent(categoryCombo::setValue);
        }
        if (prefilledPassword != null && !prefilledPassword.isBlank()) {
            passwordField.setText(prefilledPassword);
        }
    }

    public void initForEdit(NavigationManager navigation, AppContext context, long credentialId) {
        this.editingCredentialId = credentialId;
        setupCommon(navigation, context);
        headerTitleLabel.setText("Edit Credential");

        Credential existing = context.getVaultService().getCredential(credentialId)
                .orElseThrow(() -> new IllegalArgumentException("Credential not found."));

        websiteNameField.setText(existing.getWebsiteName());
        websiteUrlField.setText(existing.getWebsiteUrl());
        usernameField.setText(existing.getUsername());
        passwordField.setText(existing.getPassword());
        totpSecretField.setText(existing.getTotpSecret() != null ? existing.getTotpSecret() : "");
        notesArea.setText(existing.getNotes());
        favoriteCheck.setSelected(existing.isFavorite());

        categoryCombo.getItems().stream()
                .filter(c -> c.getId() == existing.getCategoryId())
                .findFirst()
                .ifPresent(categoryCombo::setValue);
    }

    private void setupCommon(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        backBtn.setGraphic(IconFactory.createThemed("arrow_back", 18, "-pv-text"));
        userIconHolder.getChildren().setAll(IconFactory.createThemed("alternate_email", 18, "-pv-outline"));
        keyIconHolder.getChildren().setAll(IconFactory.createThemed("key", 18, "-pv-outline"));
        favStarIconHolder.getChildren().setAll(IconFactory.createThemed("star", 18, "-pv-warning"));
        totpIconHolder.getChildren().setAll(IconFactory.createThemed("verified_user", 18, "-pv-outline"));
        errorIconHolder.getChildren().setAll(IconFactory.createThemed("warning", 16, "-pv-error"));

        totpSecretField.textProperty().addListener((obs, o, n) -> updateTotpPreview(n));
        com.quorix.passwordmanager.utilities.UiComponents.bindContainerFocusClass(
                "input-group", "input-group-focused",
                usernameField, passwordField, passwordVisibleField, totpSecretField);

        togglePwBtn.setGraphic(IconFactory.createThemed("visibility", 18, "-pv-text-muted"));
        togglePwBtn.setOnAction(e -> togglePassword());

        generateInlineBtn.setGraphic(IconFactory.createThemed("autorenew", 15, "-pv-primary"));
        generateInlineBtn.setGraphicTextGap(6);
        generateInlineBtn.setOnAction(e -> {
            String generated = context.getPasswordGeneratorService()
                    .generate(PasswordGeneratorService.Options.defaults());
            passwordField.setText(generated);
            if (!pwVisible) {
                togglePassword();
            }
            navigation.showToast("Generated strong 20-character password", false);
        });

        strengthBarHost.getChildren().setAll(UiComponents.createStrengthBarRow(strengthSegments));
        passwordField.textProperty().bindBidirectional(passwordVisibleField.textProperty());
        passwordField.textProperty().addListener((obs, o, n) -> updateStrength(n));

        List<Category> categories = context.getVaultService().listCategories();
        categoryCombo.getItems().setAll(categories);
        if (!categories.isEmpty()) {
            categoryCombo.setValue(categories.get(0));
        }

        favoriteBox.setOnMouseClicked(e -> {
            if (e.getTarget() != favoriteCheck) {
                favoriteCheck.setSelected(!favoriteCheck.isSelected());
            }
        });

        backBtn.setOnAction(e -> navigateBack());
        cancelBtn.setOnAction(e -> navigateBack());
        saveBtn.setOnAction(e -> saveCredential());
    }

    private void navigateBack() {
        if (editingCredentialId != null) {
            navigation.openPasswordDetails(editingCredentialId);
        } else {
            navigation.navigateTo(AppRoute.ALL_PASSWORDS);
        }
    }

    private void togglePassword() {
        pwVisible = !pwVisible;
        passwordField.setVisible(!pwVisible);
        passwordField.setManaged(!pwVisible);
        passwordVisibleField.setVisible(pwVisible);
        passwordVisibleField.setManaged(pwVisible);
        togglePwBtn.setGraphic(IconFactory.createThemed(
                pwVisible ? "visibility_off" : "visibility", 18, "-pv-text-muted"));
    }

    private void updateStrength(String pw) {
        if (pw == null || pw.isEmpty()) {
            for (Region seg : strengthSegments) {
                seg.getStyleClass().setAll("strength-seg-empty");
            }
            strengthFeedbackLabel.getStyleClass().removeAll("text-error", "text-warning", "text-success");
            strengthFeedbackLabel.setText("Enter a password to evaluate strength");
            return;
        }
        PasswordStrengthAnalyzer.Assessment assessment = PasswordStrengthAnalyzer.analyze(pw);
        UiComponents.updateStrengthSegments(strengthSegments, strengthFeedbackLabel, assessment);
    }

    private void updateTotpPreview(String raw) {
        totpPreviewLabel.getStyleClass().removeAll("text-error", "text-success");
        if (raw == null || raw.isBlank()) {
            totpPreviewLabel.setText("Leave blank if 2FA is not enabled for this account");
            return;
        }
        try {
            TotpService.TotpSnapshot snap = TotpService.generate(raw, java.time.Instant.now());
            totpPreviewLabel.getStyleClass().add("text-success");
            totpPreviewLabel.setText("Valid TOTP secret · Current code: " + snap.formattedCode()
                    + " (" + snap.remainingSeconds() + "s)");
        } catch (Exception ex) {
            totpPreviewLabel.getStyleClass().add("text-error");
            totpPreviewLabel.setText(ex.getMessage());
        }
    }

    private void saveCredential() {
        errorBanner.setVisible(false);
        errorBanner.setManaged(false);
        try {
            Category selectedCat = categoryCombo.getValue();
            if (selectedCat == null) {
                throw new IllegalArgumentException("Please select a category.");
            }
            if (editingCredentialId == null) {
                Credential created = context.getVaultService().addCredential(
                        websiteNameField.getText(),
                        websiteUrlField.getText(),
                        usernameField.getText(),
                        passwordField.getText(),
                        selectedCat.getId(),
                        favoriteCheck.isSelected(),
                        notesArea.getText(),
                        totpSecretField.getText()
                );
                navigation.refreshSidebarStats();
                navigation.openPasswordDetails(created.getId());
                navigation.showToast("Credential saved securely", false);
            } else {
                context.getVaultService().updateCredential(
                        editingCredentialId,
                        websiteNameField.getText(),
                        websiteUrlField.getText(),
                        usernameField.getText(),
                        passwordField.getText(),
                        selectedCat.getId(),
                        favoriteCheck.isSelected(),
                        notesArea.getText(),
                        totpSecretField.getText()
                );
                navigation.refreshSidebarStats();
                navigation.openPasswordDetails(editingCredentialId);
                navigation.showToast("Credential updated", false);
            }
        } catch (Exception ex) {
            errorLabel.setText(ex.getMessage());
            errorBanner.setVisible(true);
            errorBanner.setManaged(true);
        }
    }
}
