package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.models.TotpEntry;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.security.TotpService;
import com.quorix.passwordmanager.services.TotpImportService.TotpImportPreview;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.StrokeLineCap;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dedicated 2FA Authenticator workspace displaying standalone TOTP keys and credential-linked 2FA codes,
 * with Google Authenticator / Aegis / 2FAS / otpauth:// import support.
 */
public class AuthenticatorController {

    private record DisplayItem(
            String issuer,
            String accountName,
            String secretOrUri,
            Long standaloneId,
            Long credentialId
    ) {
        boolean isLinkedCredential() {
            return credentialId != null;
        }
    }

    private record CardTicker(
            DisplayItem item,
            Label codeLabel,
            Label secondsLabel,
            Arc progressArc
    ) {
    }

    @FXML private Label subtitleLabel;
    @FXML private Button importKeysBtn;
    @FXML private Button addKeyBtn;
    @FXML private StackPane searchIconHolder;
    @FXML private TextField filterField;
    @FXML private GridPane cardsGrid;
    @FXML private VBox emptyStateBox;
    @FXML private StackPane emptyIconHolder;
    @FXML private Button emptyImportBtn;
    @FXML private Button emptyAddBtn;

    private NavigationManager navigation;
    private AppContext context;
    private final List<CardTicker> tickers = new ArrayList<>();
    private Timeline timeline;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        searchIconHolder.getChildren().setAll(IconFactory.createThemed("search", 18, "-pv-outline"));
        UiComponents.bindContainerFocusClass("search-box", "search-box-focused", filterField);
        emptyIconHolder.getChildren().setAll(IconFactory.createThemed("verified_user", 36, "-pv-primary"));

        importKeysBtn.setGraphic(IconFactory.createThemed("upload_file", 16, "-pv-text"));
        importKeysBtn.setGraphicTextGap(8);
        importKeysBtn.setOnAction(e -> openImportModal());
        emptyImportBtn.setOnAction(e -> openImportModal());

        addKeyBtn.setGraphic(IconFactory.createThemed("add", 16, "-pv-on-primary-container"));
        addKeyBtn.setGraphicTextGap(8);
        addKeyBtn.setOnAction(e -> openAddEditModal(null));
        emptyAddBtn.setOnAction(e -> openAddEditModal(null));

        filterField.textProperty().addListener((obs, o, n) -> refreshCards());
        cardsGrid.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                stopTimeline();
            }
        });

        refreshCards();
    }

    private void refreshCards() {
        stopTimeline();
        tickers.clear();
        cardsGrid.getChildren().clear();

        List<DisplayItem> all = loadAllItems();
        subtitleLabel.setText(all.size() + " encrypted 2FA key" + (all.size() == 1 ? "" : "s")
                + " · Live TOTP codes refresh automatically every 30s.");

        String query = filterField.getText() == null ? "" : filterField.getText().trim().toLowerCase(Locale.ROOT);
        List<DisplayItem> filtered = all.stream()
                .filter(it -> query.isEmpty()
                        || it.issuer().toLowerCase(Locale.ROOT).contains(query)
                        || it.accountName().toLowerCase(Locale.ROOT).contains(query))
                .toList();

        boolean empty = filtered.isEmpty();
        emptyStateBox.setVisible(empty);
        emptyStateBox.setManaged(empty);
        cardsGrid.setVisible(!empty);
        cardsGrid.setManaged(!empty);

        if (empty) {
            return;
        }

        for (int i = 0; i < filtered.size(); i++) {
            DisplayItem item = filtered.get(i);
            VBox card = buildTotpCard(item);
            cardsGrid.add(card, i % 2, i / 2);
        }

        tickAll();
        timeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (cardsGrid.getScene() == null) {
                stopTimeline();
                return;
            }
            tickAll();
        }));
        timeline.setCycleCount(Timeline.INDEFINITE);
        timeline.play();
    }

    private List<DisplayItem> loadAllItems() {
        List<DisplayItem> items = new ArrayList<>();
        for (TotpEntry e : context.getVaultService().listTotpEntries()) {
            if (TotpService.isValid(e.getSecret())) {
                items.add(new DisplayItem(
                        safeText(e.getIssuer(), "2FA Account"),
                        e.getAccountName() == null ? "" : e.getAccountName(),
                        e.getSecret(),
                        e.getId(),
                        null));
            }
        }
        for (Credential c : context.getVaultService().listAllCredentials()) {
            if (c.hasTotp() && TotpService.isValid(c.getTotpSecret())) {
                items.add(new DisplayItem(
                        safeText(c.getWebsiteName(), "Linked Account"),
                        c.getUsername() == null ? "" : c.getUsername(),
                        c.getTotpSecret(),
                        null,
                        c.getId()));
            }
        }
        return items;
    }

    private static String safeText(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }

    private VBox buildTotpCard(DisplayItem item) {
        VBox card = new VBox(14);
        card.getStyleClass().add("card");

        // Top row: avatar + issuer/account + badge
        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);
        String initials = item.issuer().length() >= 2
                ? item.issuer().substring(0, 2).toUpperCase(Locale.ROOT)
                : item.issuer().toUpperCase(Locale.ROOT);
        long seed = item.standaloneId() != null ? item.standaloneId() : (item.credentialId() != null ? item.credentialId() + 100 : 1L);

        VBox titleCol = new VBox(2);
        HBox.setHgrow(titleCol, Priority.ALWAYS);
        Label issuerLbl = new Label(item.issuer());
        issuerLbl.getStyleClass().add("title-md");
        Label accountLbl = new Label(item.accountName().isBlank() ? "Authenticator Key" : item.accountName());
        accountLbl.getStyleClass().add("body-sm");
        titleCol.getChildren().addAll(issuerLbl, accountLbl);

        Label sourcePill = new Label(item.isLinkedCredential() ? "Linked Login" : "2FA Key");
        sourcePill.getStyleClass().add("pill-badge");

        topRow.getChildren().addAll(UiComponents.createSiteAvatar(initials, seed, false, item.issuer()), titleCol, sourcePill);

        // Middle row: live code + countdown ring
        HBox codeRow = new HBox(14);
        codeRow.setAlignment(Pos.CENTER_LEFT);
        codeRow.getStyleClass().add("surface-low-box");
        codeRow.setPadding(new Insets(12, 16, 12, 16));

        Label codeLbl = new Label("000 000");
        codeLbl.getStyleClass().add("mono-lg");
        codeLbl.setStyle("-fx-font-size: 24px; -fx-font-weight: 700; -fx-text-fill: -pv-primary;");
        HBox.setHgrow(codeLbl, Priority.ALWAYS);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        javafx.scene.layout.Pane ringCanvas = new javafx.scene.layout.Pane();
        ringCanvas.setMinSize(40, 40);
        ringCanvas.setPrefSize(40, 40);
        ringCanvas.setMaxSize(40, 40);

        Circle track = new Circle(20, 20, 17);
        track.setFill(Color.TRANSPARENT);
        track.setStyle("-fx-stroke: -pv-surface-highest; -fx-stroke-width: 3.5;");

        Arc arc = new Arc(20, 20, 17, 17, 90, 360);
        arc.setType(ArcType.OPEN);
        arc.setFill(Color.TRANSPARENT);
        arc.setStrokeLineCap(StrokeLineCap.ROUND);
        arc.setStyle("-fx-stroke: -pv-primary; -fx-stroke-width: 3.5;");
        ringCanvas.getChildren().addAll(track, arc);

        Label secLbl = new Label("30s");
        secLbl.setStyle("-fx-font-size: 11px; -fx-font-weight: 600; -fx-text-fill: -pv-text-muted;");
        StackPane ring = new StackPane(ringCanvas, secLbl);
        ring.setMinSize(40, 40);
        ring.setPrefSize(40, 40);
        ring.setMaxSize(40, 40);

        codeRow.getChildren().addAll(codeLbl, spacer, ring);
        tickers.add(new CardTicker(item, codeLbl, secLbl, arc));

        // Bottom actions row
        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_RIGHT);

        if (item.isLinkedCredential()) {
            Button openCredBtn = new Button("Open Login");
            openCredBtn.getStyleClass().add("btn-ghost");
            openCredBtn.setOnAction(e -> navigation.openPasswordDetails(item.credentialId()));
            actions.getChildren().add(openCredBtn);
        } else {
            Button editBtn = new Button();
            editBtn.getStyleClass().add("btn-ghost-icon");
            editBtn.setGraphic(IconFactory.createThemed("edit", 16, "-pv-text-muted"));
            editBtn.setOnAction(e -> openAddEditModal(item));

            Button delBtn = new Button();
            delBtn.getStyleClass().add("btn-ghost-icon");
            delBtn.setGraphic(IconFactory.createThemed("delete", 16, "-pv-error"));
            delBtn.setOnAction(e -> confirmDelete(item));

            actions.getChildren().addAll(editBtn, delBtn);
        }

        Region actionSpacer = new Region();
        HBox.setHgrow(actionSpacer, Priority.ALWAYS);
        Button copyBtn = new Button("Copy Code");
        copyBtn.getStyleClass().add("btn-secondary");
        copyBtn.setGraphic(IconFactory.createThemed("content_copy", 15, "-pv-text"));
        copyBtn.setGraphicTextGap(6);
        copyBtn.setOnAction(e -> {
            TotpService.TotpSnapshot snap = TotpService.generate(item.secretOrUri(), Instant.now());
            int clearSec = context.getSettingsService().getSettings().getClipboardClearSeconds();
            context.getClipboardService().copyText(snap.code(), true, clearSec);
            String suffix = clearSec > 0 ? " — clears in " + clearSec + "s" : "";
            navigation.showToast("2FA code copied" + suffix, false);
        });

        HBox footer = new HBox(8);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.getChildren().addAll(actions, actionSpacer, copyBtn);

        card.getChildren().addAll(topRow, codeRow, footer);
        return card;
    }

    private void tickAll() {
        Instant now = Instant.now();
        for (CardTicker t : tickers) {
            TotpService.TotpSnapshot snap = TotpService.generate(t.item().secretOrUri(), now);
            t.codeLabel().setText(snap.formattedCode());
            t.secondsLabel().setText(snap.remainingSeconds() + "s");
            t.progressArc().setLength(360.0 * snap.progressFraction());
            String strokeColor = snap.remainingSeconds() <= 5 ? "-pv-warning" : "-pv-primary";
            t.progressArc().setStyle("-fx-stroke: " + strokeColor + "; -fx-stroke-width: 3.5;");
        }
    }

    private void stopTimeline() {
        if (timeline != null) {
            timeline.stop();
            timeline = null;
        }
    }

    private void openAddEditModal(DisplayItem existing) {
        boolean isEdit = existing != null && existing.standaloneId() != null;
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(460);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label(isEdit ? "Edit 2FA Key" : "Add 2FA Key");
        title.getStyleClass().add("title-lg");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.getStyleClass().add("btn-ghost-icon");
        closeBtn.setGraphic(IconFactory.createThemed("close", 18, "-pv-text-muted"));
        closeBtn.setOnAction(e -> navigation.closeModal());
        header.getChildren().addAll(IconFactory.createThemed("verified_user", 20, "-pv-primary"), title, sp, closeBtn);

        TextField issuerField = new TextField(isEdit ? existing.issuer() : "");
        issuerField.setPromptText("Service / Issuer (e.g. Google, GitHub, Discord)");
        issuerField.getStyleClass().add("field-input");

        TextField accountField = new TextField(isEdit ? existing.accountName() : "");
        accountField.setPromptText("Account / Username (optional)");
        accountField.getStyleClass().add("field-input");

        TextField secretField = new TextField(isEdit ? existing.secretOrUri() : "");
        secretField.setPromptText("Base32 secret or otpauth://totp/... URI");
        secretField.getStyleClass().addAll("field-input", "field-input-mono");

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
        Button save = new Button(isEdit ? "Save Changes" : "Add Key");
        save.getStyleClass().add("btn-primary");
        save.setOnAction(e -> {
            try {
                if (isEdit) {
                    context.getVaultService().updateTotpEntry(
                            existing.standaloneId(), issuerField.getText(), accountField.getText(), secretField.getText());
                } else {
                    context.getVaultService().addTotpEntry(
                            issuerField.getText(), accountField.getText(), secretField.getText());
                }
                navigation.closeModal();
                refreshCards();
                navigation.refreshSidebarStats();
                navigation.showToast(isEdit ? "2FA key updated" : "2FA key added", false);
            } catch (Exception ex) {
                errLbl.setText(ex.getMessage());
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            }
        });
        footer.getChildren().addAll(cancel, save);

        modal.getChildren().addAll(
                header,
                new VBox(6, new Label("Service / Issuer"), issuerField),
                new VBox(6, new Label("Account (optional)"), accountField),
                new VBox(6, new Label("Secret Key or otpauth:// URI"), secretField),
                errLbl,
                footer
        );
        navigation.showModal(modal);
    }

    private void openImportModal() {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(540);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Import 2FA Keys");
        title.getStyleClass().add("title-lg");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.getStyleClass().add("btn-ghost-icon");
        closeBtn.setGraphic(IconFactory.createThemed("close", 18, "-pv-text-muted"));
        closeBtn.setOnAction(e -> navigation.closeModal());
        header.getChildren().addAll(IconFactory.createThemed("upload_file", 20, "-pv-primary"), title, sp, closeBtn);

        Label desc = new Label("Import from a QR code screenshot (.png/.jpg or Clipboard), Google Authenticator "
                + "(otpauth-migration://), otpauth://totp/... URI lists, Aegis JSON, 2FAS JSON, or CSV.");
        desc.getStyleClass().addAll("body-sm", "text-muted");
        desc.setWrapText(true);

        TextArea pasteArea = new TextArea();
        pasteArea.setPrefRowCount(4);
        pasteArea.setWrapText(true);
        pasteArea.setPromptText("Paste otpauth-migration://offline?data=..., otpauth://totp/... URI(s), or JSON here...");
        pasteArea.getStyleClass().addAll("field-textarea", "field-input-mono");

        Label errLbl = new Label();
        errLbl.getStyleClass().addAll("body-sm", "text-error");
        errLbl.setWrapText(true);
        errLbl.setVisible(false);
        errLbl.setManaged(false);

        HBox sourceRow = new HBox(10);
        sourceRow.setAlignment(Pos.CENTER_LEFT);

        Button chooseFileBtn = new Button("Select QR / Export File...");
        chooseFileBtn.getStyleClass().add("btn-secondary");
        chooseFileBtn.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Import 2FA QR Image or Export File");
            chooser.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("QR Images & 2FA Exports", "*.png", "*.jpg", "*.jpeg", "*.bmp", "*.txt", "*.json", "*.csv"),
                    new FileChooser.ExtensionFilter("QR Code Images (*.png, *.jpg)", "*.png", "*.jpg", "*.jpeg", "*.bmp"),
                    new FileChooser.ExtensionFilter("Text / JSON / CSV (*.txt, *.json, *.csv)", "*.txt", "*.json", "*.csv"),
                    new FileChooser.ExtensionFilter("All Files", "*.*"));
            File chosen = chooser.showOpenDialog(navigation.getPrimaryStage());
            if (chosen == null) {
                return;
            }
            try {
                TotpImportPreview preview = context.getTotpImportService().parseFile(chosen.toPath());
                int count = context.getTotpImportService().importKeys(preview);
                navigation.closeModal();
                refreshCards();
                navigation.refreshSidebarStats();
                navigation.showToast("Imported " + count + " 2FA key(s) from " + preview.detectedSource(), false);
            } catch (Exception ex) {
                errLbl.setText(ex.getMessage());
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            }
        });

        Button pasteQrBtn = new Button("Paste QR from Clipboard");
        pasteQrBtn.getStyleClass().add("btn-secondary");
        pasteQrBtn.setOnAction(e -> {
            try {
                javafx.scene.input.Clipboard clip = javafx.scene.input.Clipboard.getSystemClipboard();
                TotpImportPreview preview;
                if (clip.hasImage() && clip.getImage() != null) {
                    preview = context.getTotpImportService().parseQrImage(fxImageToBufferedImage(clip.getImage()));
                } else if (clip.hasString() && !clip.getString().isBlank()) {
                    preview = context.getTotpImportService().parseText(clip.getString());
                } else {
                    throw new IllegalArgumentException(
                            "Clipboard has no QR screenshot or URI text. Take a screenshot (Win+Shift+S) or copy the QR image first.");
                }
                int count = context.getTotpImportService().importKeys(preview);
                navigation.closeModal();
                refreshCards();
                navigation.refreshSidebarStats();
                navigation.showToast("Imported " + count + " 2FA key(s) (" + preview.detectedSource() + ")", false);
            } catch (Exception ex) {
                errLbl.setText(ex.getMessage());
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            }
        });
        sourceRow.getChildren().addAll(chooseFileBtn, pasteQrBtn);

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);

        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("btn-secondary");
        cancel.setOnAction(e -> navigation.closeModal());

        Button importTextBtn = new Button("Import Pasted Keys");
        importTextBtn.getStyleClass().add("btn-primary");
        importTextBtn.setOnAction(e -> {
            try {
                TotpImportPreview preview = context.getTotpImportService().parseText(pasteArea.getText());
                int count = context.getTotpImportService().importKeys(preview);
                navigation.closeModal();
                refreshCards();
                navigation.refreshSidebarStats();
                navigation.showToast("Imported " + count + " 2FA key(s) (" + preview.detectedSource() + ")", false);
            } catch (Exception ex) {
                errLbl.setText(ex.getMessage());
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            }
        });

        footer.getChildren().addAll(cancel, importTextBtn);
        modal.getChildren().addAll(header, desc, sourceRow, pasteArea, errLbl, footer);
        navigation.showModal(modal);
    }

    private static java.awt.image.BufferedImage fxImageToBufferedImage(javafx.scene.image.Image fxImage) {
        int w = (int) Math.floor(fxImage.getWidth());
        int h = (int) Math.floor(fxImage.getHeight());
        javafx.scene.image.PixelReader reader = fxImage.getPixelReader();
        if (w <= 0 || h <= 0 || reader == null) {
            throw new IllegalArgumentException("Clipboard image is empty or unreadable. Try taking a fresh screenshot.");
        }
        java.awt.image.BufferedImage bImg = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                bImg.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        return bImg;
    }

    private void confirmDelete(DisplayItem item) {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(420);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Delete 2FA key for " + item.issuer() + "?");
        title.getStyleClass().add("title-lg");
        header.getChildren().addAll(IconFactory.createThemed("delete_forever", 22, "-pv-error"), title);

        Label body = new Label("This removes the TOTP secret from your vault. Make sure you have another 2FA method or recovery codes for this account.");
        body.getStyleClass().addAll("body-md", "text-muted");
        body.setWrapText(true);

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("btn-secondary");
        cancel.setOnAction(e -> navigation.closeModal());
        Button del = new Button("Delete Key");
        del.getStyleClass().add("btn-destructive");
        del.setOnAction(e -> {
            context.getVaultService().deleteTotpEntry(item.standaloneId());
            navigation.closeModal();
            refreshCards();
            navigation.refreshSidebarStats();
            navigation.showToast("2FA key deleted", false);
        });
        footer.getChildren().addAll(cancel, del);
        modal.getChildren().addAll(header, body, footer);
        navigation.showModal(modal);
    }
}
