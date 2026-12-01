package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;
import com.quorix.passwordmanager.security.TotpService;
import com.quorix.passwordmanager.utilities.DateFormatter;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.StrokeLineCap;
import javafx.util.Duration;

import java.time.Instant;

/**
 * Credential inspection view matching password_details/code.html.
 */
public class PasswordDetailsController {

    private static final String MASKED_PLACEHOLDER = "••••••••••••••••";

    @FXML private Button backBtn;
    @FXML private Button editBtn;
    @FXML private Button deleteBtn;

    @FXML private StackPane heroAvatarHolder;
    @FXML private Label siteNameLabel;
    @FXML private Button favoriteToggleBtn;
    @FXML private Button urlLinkBtn;
    @FXML private Label categoryBadge;
    @FXML private HBox strengthBadgeBox;

    @FXML private Label usernameLabel;
    @FXML private Button copyUsernameBtn;
    @FXML private Label passwordDisplayLabel;
    @FXML private Button revealBtn;
    @FXML private Button copyPasswordBtn;
    @FXML private HBox totpRow;
    @FXML private Label totpCodeLabel;
    @FXML private StackPane totpRingHost;
    @FXML private Button copyTotpBtn;
    @FXML private Label notesLabel;
    @FXML private Label updatedAtLabel;
    @FXML private Label createdAtLabel;

    private NavigationManager navigation;
    private AppContext context;
    private Credential credential;
    private boolean revealed = false;
    private Timeline totpTimeline;
    private Arc totpProgressArc;
    private Label totpSecondsLabel;

    public void init(NavigationManager navigation, AppContext context, long credentialId) {
        this.navigation = navigation;
        this.context = context;
        this.credential = context.getVaultService().getCredentialAndRecordAccess(credentialId)
                .orElseThrow(() -> new IllegalArgumentException("Credential not found."));

        backBtn.setGraphic(IconFactory.createThemed("arrow_back", 18, "-pv-text"));
        backBtn.setOnAction(e -> navigation.navigateTo(AppRoute.ALL_PASSWORDS));

        editBtn.setGraphic(IconFactory.createThemed("edit", 16, "-pv-text"));
        editBtn.setGraphicTextGap(8);
        editBtn.setOnAction(e -> navigation.openEditPassword(credential.getId()));

        deleteBtn.setGraphic(IconFactory.createThemed("delete", 16, "-pv-on-error-container"));
        deleteBtn.setGraphicTextGap(8);
        deleteBtn.setOnAction(e -> confirmDelete());

        copyUsernameBtn.setGraphic(IconFactory.createThemed("content_copy", 16, "-pv-text"));
        copyUsernameBtn.setGraphicTextGap(8);
        copyUsernameBtn.setOnAction(e -> {
            context.getClipboardService().copyText(credential.getUsername(), false, 0);
            navigation.showToast("Username copied", false);
        });

        revealBtn.setGraphic(IconFactory.createThemed("visibility", 16, "-pv-text"));
        revealBtn.setGraphicTextGap(8);
        revealBtn.setOnAction(e -> toggleReveal());

        copyPasswordBtn.setGraphic(IconFactory.createThemed("content_copy", 16, "-pv-on-primary-container"));
        copyPasswordBtn.setGraphicTextGap(8);
        copyPasswordBtn.setOnAction(e -> {
            int clearSec = context.getSettingsService().getSettings().getClipboardClearSeconds();
            context.getClipboardService().copyText(credential.getPassword(), true, clearSec);
            String suffix = clearSec > 0 ? " — clears in " + clearSec + "s" : "";
            navigation.showToast("Password copied" + suffix, false);
        });

        bindCredential();
    }

    private void bindCredential() {
        String siteTarget = (credential.getWebsiteUrl() != null && !credential.getWebsiteUrl().isBlank())
                ? credential.getWebsiteUrl()
                : credential.getWebsiteName();
        heroAvatarHolder.getChildren().setAll(
                UiComponents.createSiteAvatar(credential.getInitials(), credential.getId(), true, siteTarget));
        siteNameLabel.setText(credential.getWebsiteName());

        updateFavoriteIcon();
        favoriteToggleBtn.setOnAction(e -> {
            boolean nextFav = !credential.isFavorite();
            context.getVaultService().toggleFavorite(credential.getId(), nextFav);
            credential.setFavorite(nextFav);
            updateFavoriteIcon();
            navigation.refreshSidebarStats();
            navigation.showToast(nextFav ? "Pinned to favorites" : "Removed from favorites", false);
        });

        String url = credential.getWebsiteUrl();
        if (url != null && !url.isBlank()) {
            String displayUrl = url.length() > 54 ? url.substring(0, 51) + "..." : url;
            urlLinkBtn.setText(displayUrl);
            urlLinkBtn.setMaxWidth(440);
            urlLinkBtn.setTextOverrun(OverrunStyle.ELLIPSIS);
            urlLinkBtn.setTooltip(new Tooltip(url));
            urlLinkBtn.setGraphic(IconFactory.createThemed("open_in_new", 14, "-pv-secondary"));
            urlLinkBtn.setGraphicTextGap(6);
            urlLinkBtn.setContentDisplay(ContentDisplay.RIGHT);
            urlLinkBtn.setVisible(true);
            urlLinkBtn.setManaged(true);
            urlLinkBtn.setOnAction(e -> {
                context.getClipboardService().copyText(url, false, 0);
                navigation.showToast("URL copied to clipboard", false);
            });
        } else {
            urlLinkBtn.setTooltip(null);
            urlLinkBtn.setVisible(false);
            urlLinkBtn.setManaged(false);
        }

        categoryBadge.setText(credential.getCategoryName() != null ? credential.getCategoryName() : "Other");

        PasswordStrengthAnalyzer.Assessment assessment = PasswordStrengthAnalyzer.analyze(credential.getPassword());
        strengthBadgeBox.getStyleClass().removeAll("badge-success", "badge-warning", "badge-error");
        String badgeClass = switch (assessment.tier()) {
            case WEAK -> "badge-error";
            case FAIR -> "badge-warning";
            case GOOD, STRONG -> "badge-success";
        };
        String iconColor = switch (assessment.tier()) {
            case WEAK -> "-pv-on-error-container";
            case FAIR -> "-pv-on-warning-container";
            case GOOD, STRONG -> "-pv-on-success-container";
        };
        strengthBadgeBox.getStyleClass().add(badgeClass);
        Label strengthText = new Label(assessment.tier().getLabel());
        strengthText.setMinWidth(Region.USE_PREF_SIZE);
        strengthText.setStyle("-fx-text-fill: inherit; -fx-font-size: 12px; -fx-font-weight: 600;");
        strengthBadgeBox.getChildren().setAll(
                IconFactory.createThemed(assessment.isWeak() ? "warning" : "check_circle", 14, iconColor),
                strengthText);

        usernameLabel.setText(credential.getUsername().isBlank() ? "—" : credential.getUsername());
        passwordDisplayLabel.setText(MASKED_PLACEHOLDER);
        setupTotpSection();
        notesLabel.setText(credential.getNotes() == null || credential.getNotes().isBlank()
                ? "No notes stored for this credential."
                : credential.getNotes());

        updatedAtLabel.setText("Last updated: " + DateFormatter.formatDate(credential.getUpdatedAt()));
        createdAtLabel.setText("Created: " + DateFormatter.formatDate(credential.getCreatedAt()));
    }

    private void setupTotpSection() {
        if (totpTimeline != null) {
            totpTimeline.stop();
            totpTimeline = null;
        }
        if (!credential.hasTotp() || !TotpService.isValid(credential.getTotpSecret())) {
            totpRow.setVisible(false);
            totpRow.setManaged(false);
            return;
        }

        totpRow.setVisible(true);
        totpRow.setManaged(true);

        javafx.scene.layout.Pane ringCanvas = new javafx.scene.layout.Pane();
        ringCanvas.setMinSize(42, 42);
        ringCanvas.setPrefSize(42, 42);
        ringCanvas.setMaxSize(42, 42);

        Circle trackCircle = new Circle(21, 21, 17);
        trackCircle.setFill(Color.TRANSPARENT);
        trackCircle.setStyle("-fx-stroke: -pv-surface-highest; -fx-stroke-width: 3.5;");

        totpProgressArc = new Arc(21, 21, 17, 17, 90, 360);
        totpProgressArc.setType(ArcType.OPEN);
        totpProgressArc.setFill(Color.TRANSPARENT);
        totpProgressArc.setStrokeLineCap(StrokeLineCap.ROUND);
        totpProgressArc.setStyle("-fx-stroke: -pv-primary; -fx-stroke-width: 3.5;");
        ringCanvas.getChildren().addAll(trackCircle, totpProgressArc);

        totpSecondsLabel = new Label("30s");
        totpSecondsLabel.setStyle("-fx-font-size: 11px; -fx-font-weight: 600; -fx-text-fill: -pv-text-muted;");
        totpRingHost.getChildren().setAll(ringCanvas, totpSecondsLabel);

        copyTotpBtn.setGraphic(IconFactory.createThemed("content_copy", 16, "-pv-text"));
        copyTotpBtn.setGraphicTextGap(8);
        copyTotpBtn.setOnAction(e -> {
            TotpService.TotpSnapshot snap = TotpService.generate(credential.getTotpSecret(), Instant.now());
            int clearSec = context.getSettingsService().getSettings().getClipboardClearSeconds();
            context.getClipboardService().copyText(snap.code(), true, clearSec);
            String suffix = clearSec > 0 ? " — clears in " + clearSec + "s" : "";
            navigation.showToast("2FA code copied" + suffix, false);
        });

        refreshTotpCode();
        totpTimeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (totpRow.getScene() == null) {
                if (totpTimeline != null) {
                    totpTimeline.stop();
                }
                return;
            }
            refreshTotpCode();
        }));
        totpTimeline.setCycleCount(Timeline.INDEFINITE);
        totpTimeline.play();
        totpRow.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null && totpTimeline != null) {
                totpTimeline.stop();
                totpTimeline = null;
            }
        });
    }

    private void refreshTotpCode() {
        TotpService.TotpSnapshot snap = TotpService.generate(credential.getTotpSecret(), Instant.now());
        totpCodeLabel.setText(snap.formattedCode());
        totpSecondsLabel.setText(snap.remainingSeconds() + "s");
        totpProgressArc.setLength(360.0 * snap.progressFraction());
        String strokeColor = snap.remainingSeconds() <= 5 ? "-pv-warning" : "-pv-primary";
        totpProgressArc.setStyle("-fx-stroke: " + strokeColor + "; -fx-stroke-width: 3.5;");
    }

    private void updateFavoriteIcon() {
        favoriteToggleBtn.setGraphic(IconFactory.createThemed(
                credential.isFavorite() ? "star" : "star_outline",
                20,
                credential.isFavorite() ? "-pv-warning" : "-pv-outline"));
    }

    private void toggleReveal() {
        revealed = !revealed;
        if (revealed) {
            passwordDisplayLabel.setText(credential.getPassword());
            revealBtn.setText("Hide");
            revealBtn.setGraphic(IconFactory.createThemed("visibility_off", 16, "-pv-text"));
        } else {
            passwordDisplayLabel.setText(MASKED_PLACEHOLDER);
            revealBtn.setText("Reveal");
            revealBtn.setGraphic(IconFactory.createThemed("visibility", 16, "-pv-text"));
        }
    }

    private void confirmDelete() {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(420);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Delete " + credential.getWebsiteName() + " credential?");
        title.getStyleClass().add("title-lg");
        header.getChildren().addAll(IconFactory.createThemed("delete_forever", 22, "-pv-error"), title);

        Label body = new Label("This permanently removes the " + credential.getWebsiteName()
                + " login from your encrypted vault and cannot be undone.");
        body.getStyleClass().addAll("body-md", "text-muted");
        body.setWrapText(true);

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button keepBtn = new Button("Keep Credential");
        keepBtn.getStyleClass().add("btn-secondary");
        keepBtn.setOnAction(e -> navigation.closeModal());
        Button deleteConfirmBtn = new Button("Delete Permanently");
        deleteConfirmBtn.getStyleClass().add("btn-destructive");
        deleteConfirmBtn.setOnAction(e -> {
            context.getVaultService().deleteCredential(credential.getId());
            navigation.closeModal();
            navigation.refreshSidebarStats();
            navigation.navigateTo(AppRoute.ALL_PASSWORDS);
            navigation.showToast("Credential deleted", false);
        });
        footer.getChildren().addAll(keepBtn, deleteConfirmBtn);

        modal.getChildren().addAll(header, body, footer);
        navigation.showModal(modal);
    }
}
