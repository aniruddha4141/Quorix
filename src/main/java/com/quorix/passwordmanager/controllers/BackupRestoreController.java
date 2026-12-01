package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.models.BackupPayload;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.services.BackupService.RestoreMode;
import com.quorix.passwordmanager.services.CsvImportService.CsvImportPreview;
import com.quorix.passwordmanager.services.CsvImportService.ImportResult;
import com.quorix.passwordmanager.utilities.DateFormatter;
import com.quorix.passwordmanager.utilities.IconFactory;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.time.LocalDate;
import java.util.Arrays;

/**
 * Encrypted .quorixvault backup & restore screen matching backup_restore/code.html.
 */
public class BackupRestoreController {

    @FXML private StackPane statusIconBox;
    @FXML private Label lastBackupTitleLabel;
    @FXML private Label lastBackupDetailLabel;
    @FXML private StackPane exportIconBox;
    @FXML private StackPane importIconBox;
    @FXML private StackPane csvImportIconBox;
    @FXML private Button exportBtn;
    @FXML private Button importBtn;
    @FXML private Button importCsvBtn;

    private NavigationManager navigation;
    private AppContext context;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        statusIconBox.getChildren().setAll(IconFactory.createThemed("verified_user", 22, "-pv-on-success-container"));
        exportIconBox.getChildren().setAll(IconFactory.createThemed("download", 22, "-pv-primary"));
        importIconBox.getChildren().setAll(IconFactory.createThemed("upload_file", 22, "-pv-secondary"));
        csvImportIconBox.getChildren().setAll(IconFactory.createThemed("upload_file", 22, "-pv-primary"));

        exportBtn.setGraphic(IconFactory.createThemed("enhanced_encryption", 18, "-pv-on-primary-container"));
        exportBtn.setGraphicTextGap(8);
        exportBtn.setOnAction(e -> openExportConfirmModal());

        importBtn.setGraphic(IconFactory.createThemed("folder_open", 18, "-pv-text"));
        importBtn.setGraphicTextGap(8);
        importBtn.setOnAction(e -> selectBackupFile());

        importCsvBtn.setGraphic(IconFactory.createThemed("folder_open", 18, "-pv-text"));
        importCsvBtn.setGraphicTextGap(8);
        importCsvBtn.setOnAction(e -> selectCsvFile());

        refreshStatusCard();
    }

    private void refreshStatusCard() {
        int credCount = context.getVaultService().getCredentialCountLockedSafe();
        AppSettings settings = context.getSettingsService().getSettings();
        if (settings.getLastBackupAt() != null) {
            lastBackupTitleLabel.setText("Last Encrypted Backup: " + DateFormatter.formatDate(settings.getLastBackupAt()));
            String fname = settings.getLastBackupFilename() != null ? settings.getLastBackupFilename() : "backup.quorixvault";
            lastBackupDetailLabel.setText(credCount + " credentials · " + fname);
        } else {
            lastBackupTitleLabel.setText("Last Encrypted Backup: Not created yet");
            lastBackupDetailLabel.setText(credCount + " credentials · Create an encrypted .quorixvault archive");
        }
    }

    private void openExportConfirmModal() {
        int count = context.getVaultService().getCredentialCountLockedSafe();
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(450);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        VBox titleCol = new VBox(2);
        Label title = new Label("Confirm Encrypted Backup");
        title.getStyleClass().add("title-lg");
        Label sub = new Label("AES-256-GCM (.quorixvault)");
        sub.getStyleClass().add("body-sm");
        titleCol.getChildren().addAll(title, sub);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.getStyleClass().add("btn-ghost-icon");
        closeBtn.setGraphic(IconFactory.createThemed("close", 18, "-pv-text-muted"));
        closeBtn.setOnAction(e -> navigation.closeModal());
        header.getChildren().addAll(titleCol, sp, closeBtn);

        Label desc = new Label("Your " + count + " credential" + (count == 1 ? "" : "s")
                + " will be sealed with your current Master Password. Keep this file in a secure offline location.");
        desc.getStyleClass().addAll("body-md", "text-muted");
        desc.setWrapText(true);

        Label pwLbl = new Label("Verify Master Password");
        pwLbl.getStyleClass().add("label-md");
        PasswordField pwField = new PasswordField();
        pwField.setPromptText("Enter your master password");
        pwField.getStyleClass().addAll("field-input", "field-input-mono");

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
        Button saveBtn = new Button("Save Archive");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setOnAction(e -> {
            char[] pw = pwField.getText().toCharArray();
            try {
                if (!context.getVaultService().verifyMasterPassword(pw)) {
                    throw new IllegalArgumentException("Incorrect master password.");
                }
                FileChooser chooser = new FileChooser();
                chooser.setTitle("Export Encrypted Quorix Backup");
                chooser.setInitialFileName("quorix-vault-" + LocalDate.now() + ".quorixvault");
                chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Quorix Encrypted Vault (*.quorixvault)", "*.quorixvault"));
                File file = chooser.showSaveDialog(navigation.getPrimaryStage());
                if (file == null) {
                    return;
                }
                int exported = context.getBackupService().exportEncryptedBackup(file.toPath(), pw);
                navigation.closeModal();
                refreshStatusCard();
                navigation.showToast("Encrypted backup saved (" + exported + " credentials)", false);
            } catch (Exception ex) {
                errLbl.setText(ex.getMessage());
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            } finally {
                Arrays.fill(pw, '\0');
            }
        });
        footer.getChildren().addAll(cancel, saveBtn);

        modal.getChildren().addAll(header, desc, new VBox(5, pwLbl, pwField), errLbl, footer);
        navigation.showModal(modal);
    }

    private void selectBackupFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select Encrypted Quorix Backup");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Quorix Encrypted Vault (*.quorixvault)", "*.quorixvault"));
        File file = chooser.showOpenDialog(navigation.getPrimaryStage());
        if (file == null) {
            return;
        }
        openDecryptBackupModal(file);
    }

    private void openDecryptBackupModal(File file) {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(450);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Decrypt Backup Archive");
        title.getStyleClass().add("title-lg");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.getStyleClass().add("btn-ghost-icon");
        closeBtn.setGraphic(IconFactory.createThemed("close", 18, "-pv-text-muted"));
        closeBtn.setOnAction(e -> navigation.closeModal());
        header.getChildren().addAll(IconFactory.createThemed("lock_open", 20, "-pv-secondary"), title, sp, closeBtn);

        Label fileInfo = new Label("Archive: " + file.getName());
        fileInfo.getStyleClass().add("mono-md");

        Label pwLbl = new Label("Backup archive Master Password");
        pwLbl.getStyleClass().add("label-md");
        PasswordField pwField = new PasswordField();
        pwField.setPromptText("Enter password used to seal this archive");
        pwField.getStyleClass().addAll("field-input", "field-input-mono");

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
        Button verifyBtn = new Button("Verify & Preview");
        verifyBtn.getStyleClass().add("btn-primary");
        verifyBtn.setOnAction(e -> {
            char[] pw = pwField.getText().toCharArray();
            try {
                BackupPayload payload = context.getBackupService().decryptAndValidateBackup(file.toPath(), pw);
                openRestoreConfirmModal(payload, file.getName());
            } catch (Exception ex) {
                errLbl.setText(ex.getMessage());
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            } finally {
                Arrays.fill(pw, '\0');
            }
        });
        footer.getChildren().addAll(cancel, verifyBtn);

        modal.getChildren().addAll(header, fileInfo, new VBox(5, pwLbl, pwField), errLbl, footer);
        navigation.showModal(modal);
    }

    private void openRestoreConfirmModal(BackupPayload payload, String fileName) {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(480);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Confirm Vault Restore");
        title.getStyleClass().add("title-lg");
        header.getChildren().addAll(IconFactory.createThemed("verified_user", 22, "-pv-success"), title);

        VBox summary = new VBox(4);
        summary.getStyleClass().add("surface-low-box");
        summary.setPadding(new Insets(12));
        Label s1 = new Label("Verified Archive: " + fileName);
        s1.getStyleClass().add("title-md");
        Label s2 = new Label(payload.getCredentials().size() + " credentials · "
                + payload.getCategories().size() + " categories · Exported "
                + DateFormatter.formatDateTime(payload.getExportedAt()));
        s2.getStyleClass().add("body-sm");
        s2.setWrapText(true);
        summary.getChildren().addAll(s1, s2);

        ToggleGroup modeGroup = new ToggleGroup();
        RadioButton mergeRadio = new RadioButton("Merge into current vault (recommended — skips exact duplicates)");
        mergeRadio.setToggleGroup(modeGroup);
        mergeRadio.setSelected(true);
        mergeRadio.setWrapText(true);
        mergeRadio.setStyle("-fx-text-fill: -pv-text;");

        RadioButton replaceRadio = new RadioButton("Replace all existing credentials with backup contents");
        replaceRadio.setToggleGroup(modeGroup);
        replaceRadio.setWrapText(true);
        replaceRadio.setStyle("-fx-text-fill: -pv-error;");

        Label errLbl = createErrorLabel();

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("btn-secondary");
        cancel.setOnAction(e -> navigation.closeModal());
        Button restoreBtn = new Button("Restore Credentials");
        restoreBtn.getStyleClass().add("btn-primary");
        restoreBtn.setOnAction(e -> {
            RestoreMode mode = replaceRadio.isSelected() ? RestoreMode.REPLACE : RestoreMode.MERGE;
            try {
                int restored = context.getBackupService().restoreBackup(payload, mode);
                navigation.closeModal();
                navigation.refreshSidebarStats();
                refreshStatusCard();
                navigation.showToast("Restored " + restored + " credential(s) into vault", false);
            } catch (Exception ex) {
                showModalError(errLbl, ex, "Failed to restore backup.");
            }
        });
        footer.getChildren().addAll(cancel, restoreBtn);

        modal.getChildren().addAll(header, summary, new VBox(10, mergeRadio, replaceRadio), errLbl, footer);
        navigation.showModal(modal);
    }

    private void selectCsvFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import Passwords from CSV (Chrome, Edge, Firefox, Bitwarden)");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("CSV Password Export (*.csv)", "*.csv"));
        File chosen = chooser.showOpenDialog(navigation.getPrimaryStage());
        if (chosen == null) {
            return;
        }
        try {
            CsvImportPreview preview = context.getCsvImportService().parseCsv(chosen.toPath());
            openCsvConfirmModal(chosen.getName(), preview);
        } catch (Exception ex) {
            navigation.showToast(ex.getMessage(), true);
        }
    }

    private void openCsvConfirmModal(String fileName, CsvImportPreview preview) {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(490);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Confirm CSV Import");
        title.getStyleClass().add("title-lg");
        header.getChildren().addAll(IconFactory.createThemed("upload_file", 22, "-pv-primary"), title);

        VBox summary = new VBox(4);
        summary.getStyleClass().add("surface-low-box");
        summary.setPadding(new Insets(12));
        Label s1 = new Label(preview.detectedFormat() + " · " + fileName);
        s1.getStyleClass().add("title-md");
        String skippedNote = preview.skippedEmptyRows() > 0
                ? " (" + preview.skippedEmptyRows() + " non-login/empty rows skipped)"
                : "";
        Label s2 = new Label(preview.entries().size() + " credentials ready to encrypt and import" + skippedNote + ".");
        s2.getStyleClass().add("body-sm");
        s2.setWrapText(true);
        summary.getChildren().addAll(s1, s2);

        CheckBox skipDuplicatesCheck = new CheckBox("Skip credentials already present in vault");
        skipDuplicatesCheck.setSelected(true);
        skipDuplicatesCheck.getStyleClass().add("pv-check");

        HBox warnBox = new HBox(8);
        warnBox.getStyleClass().add("warning-banner");
        warnBox.setAlignment(Pos.CENTER_LEFT);
        Label warnLbl = new Label("Security reminder: delete the plaintext CSV file from your drive after importing.");
        warnLbl.getStyleClass().add("body-sm");
        warnLbl.setWrapText(true);
        warnBox.getChildren().addAll(IconFactory.createThemed("warning", 16, "-pv-warning"), warnLbl);

        Label errLbl = createErrorLabel();

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("btn-secondary");
        cancel.setOnAction(e -> navigation.closeModal());
        Button confirmBtn = new Button("Import " + preview.entries().size() + " Credentials");
        confirmBtn.getStyleClass().add("btn-primary");
        confirmBtn.setOnAction(e -> {
            try {
                ImportResult result = context.getCsvImportService().importPreview(preview, skipDuplicatesCheck.isSelected());
                navigation.closeModal();
                navigation.refreshSidebarStats();
                refreshStatusCard();
                String msg = "Imported " + result.importedCount() + " credential(s)"
                        + (result.skippedDuplicates() > 0 ? " (" + result.skippedDuplicates() + " duplicate(s) skipped)" : "");
                navigation.showToast(msg, false);
            } catch (Exception ex) {
                showModalError(errLbl, ex, "Failed to import CSV credentials.");
            }
        });
        footer.getChildren().addAll(cancel, confirmBtn);

        modal.getChildren().addAll(header, summary, skipDuplicatesCheck, warnBox, errLbl, footer);
        navigation.showModal(modal);
    }

    private static Label createErrorLabel() {
        Label errLbl = new Label();
        errLbl.getStyleClass().addAll("body-sm", "text-error");
        errLbl.setWrapText(true);
        errLbl.setVisible(false);
        errLbl.setManaged(false);
        return errLbl;
    }

    private void showModalError(Label errLbl, Exception ex, String fallback) {
        String msg = (ex.getMessage() == null || ex.getMessage().isBlank()) ? fallback : ex.getMessage();
        errLbl.setText(msg);
        errLbl.setVisible(true);
        errLbl.setManaged(true);
        navigation.showToast(msg, true);
    }
}
