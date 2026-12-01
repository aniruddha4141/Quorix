package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.models.DashboardSummary;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.utilities.DateFormatter;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Dashboard overview screen displaying live database metrics, health score, and recent credentials.
 */
public class DashboardController {

    @FXML private Label subtitleLabel;
    @FXML private Button generateBtn;
    @FXML private Button addPasswordBtn;

    @FXML private StackPane kpiTotalIcon;
    @FXML private Label kpiTotalValue;
    @FXML private Label kpiTotalSub;

    @FXML private StackPane kpiFavIcon;
    @FXML private Label kpiFavValue;

    @FXML private StackPane kpiWeakIcon;
    @FXML private Label kpiWeakValue;
    @FXML private Label kpiWeakSub;

    @FXML private StackPane kpiReusedIcon;
    @FXML private Label kpiReusedValue;
    @FXML private Label kpiReusedSub;

    @FXML private Label healthScoreLabel;
    @FXML private Label healthBadge;
    @FXML private Label healthSummaryLabel;
    @FXML private StackPane healthBarTrack;
    @FXML private Region healthBarFill;
    @FXML private Button runAuditBtn;

    @FXML private Button viewAllBtn;
    @FXML private Button addNewLinkBtn;
    @FXML private VBox recentAccessedBox;
    @FXML private VBox recentAddedBox;

    private NavigationManager navigation;
    private AppContext context;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        generateBtn.setGraphic(IconFactory.createThemed("autorenew", 16, "-pv-text"));
        generateBtn.setGraphicTextGap(8);
        generateBtn.setOnAction(e -> navigation.navigateTo(AppRoute.PASSWORD_GENERATOR));

        addPasswordBtn.setGraphic(IconFactory.createThemed("add", 16, "-pv-on-primary-container"));
        addPasswordBtn.setGraphicTextGap(8);
        addPasswordBtn.setOnAction(e -> navigation.navigateTo(AppRoute.ADD_PASSWORD));

        runAuditBtn.setGraphic(IconFactory.createThemed("security", 16, "-pv-on-primary-container"));
        runAuditBtn.setGraphicTextGap(8);
        runAuditBtn.setOnAction(e -> navigation.navigateTo(AppRoute.SECURITY_AUDIT));

        viewAllBtn.setOnAction(e -> navigation.navigateTo(AppRoute.ALL_PASSWORDS));
        addNewLinkBtn.setOnAction(e -> navigation.navigateTo(AppRoute.ADD_PASSWORD));

        kpiTotalIcon.getChildren().setAll(IconFactory.createThemed("shield_lock", 20, "-pv-primary"));
        kpiFavIcon.getChildren().setAll(IconFactory.createThemed("star", 20, "-pv-warning"));
        kpiWeakIcon.getChildren().setAll(IconFactory.createThemed("gpp_bad", 20, "-pv-error"));
        kpiReusedIcon.getChildren().setAll(IconFactory.createThemed("warning", 20, "-pv-warning"));

        loadRealMetrics();
    }

    private void loadRealMetrics() {
        List<Credential> all = context.getVaultService().listAllCredentials();
        List<Category> categories = context.getVaultService().listCategories();
        var settings = context.getSettingsService().getSettings();
        DashboardSummary summary = context.getSecurityAuditService().buildDashboardSummary(
                all, categories, settings.getAuditSkippedIds(), settings.isAuditSkipAll());

        kpiTotalValue.setText(Integer.toString(summary.totalAccounts()));
        kpiTotalSub.setText("Across " + summary.categoryCount() + " categories");

        kpiFavValue.setText(Integer.toString(summary.favoriteCount()));

        kpiWeakValue.setText(Integer.toString(summary.weakCount()));
        kpiWeakSub.setText(summary.weakCount() == 0 ? "All passwords strong" : "Update recommended");

        kpiReusedValue.setText(Integer.toString(summary.reusedCount()));
        kpiReusedSub.setText("Shared across " + summary.reusedSiteCount() + " sites");

        healthScoreLabel.setText("Security Health Score: " + summary.healthScore() + " / 100");
        healthBadge.setText(summary.healthLabel());
        healthBadge.getStyleClass().removeAll("badge-success", "badge-warning", "badge-error");
        if (summary.healthScore() >= 75) {
            healthBadge.getStyleClass().add("badge-success");
        } else if (summary.healthScore() >= 50) {
            healthBadge.getStyleClass().add("badge-warning");
        } else {
            healthBadge.getStyleClass().add("badge-error");
        }

        if (summary.totalAccounts() == 0) {
            healthSummaryLabel.setText("Your vault has no saved credentials yet. Add your first password to begin tracking security posture.");
        } else {
            healthSummaryLabel.setText(summary.healthyCount() + " of " + summary.totalAccounts()
                    + " credentials use unique, high-entropy passwords. "
                    + (summary.totalAuditIssues() == 0
                    ? "Zero security issues detected."
                    : "Resolving " + summary.weakCount() + " weak and " + summary.reusedCount() + " reused password group(s) will raise your score to 100."));
        }

        // Bind health bar fill width proportionally to track width
        healthBarTrack.widthProperty().addListener((obs, o, newW) ->
                updateHealthBarWidth(newW.doubleValue(), summary.healthScore()));
        updateHealthBarWidth(healthBarTrack.getWidth(), summary.healthScore());

        populateRecentList(recentAccessedBox, summary.recentlyAccessed(), true);
        populateRecentList(recentAddedBox, summary.recentlyAdded(), false);
    }

    private void updateHealthBarWidth(double trackWidth, int score) {
        if (trackWidth > 0) {
            double target = Math.max(8, trackWidth * (score / 100.0));
            healthBarFill.setMinWidth(target);
            healthBarFill.setPrefWidth(target);
            healthBarFill.setMaxWidth(target);
        }
    }

    private void populateRecentList(VBox container, List<Credential> items, boolean showRelativeTime) {
        container.getChildren().clear();
        if (items.isEmpty()) {
            Label empty = new Label("No credentials saved yet.");
            empty.getStyleClass().add("body-sm");
            empty.setStyle("-fx-padding: 16 0;");
            container.getChildren().add(empty);
            return;
        }

        for (int i = 0; i < items.size(); i++) {
            Credential c = items.get(i);
            HBox row = new HBox(12);
            row.getStyleClass().add("list-row");
            row.setAlignment(Pos.CENTER_LEFT);

            StackPane avatar = UiComponents.createSiteAvatar(
                c.getInitials(), c.getId(), false,
                c.getWebsiteUrl().isBlank() ? c.getWebsiteName() : c.getWebsiteUrl());
            VBox textCol = new VBox(2);
            textCol.setMinWidth(0);
            HBox.setHgrow(textCol, Priority.ALWAYS);
            Label site = new Label(c.getWebsiteName());
            site.getStyleClass().add("title-md");
            site.setMinWidth(0);
            Label user = new Label(c.getUsername().isBlank() ? c.getDisplayDomain() : c.getUsername());
            user.getStyleClass().add("body-sm");
            user.setMinWidth(0);
            textCol.getChildren().addAll(site, user);

            row.getChildren().addAll(avatar, textCol);

            if (showRelativeTime) {
                Label time = new Label(DateFormatter.formatRelative(
                        c.getLastAccessedAt() != null ? c.getLastAccessedAt() : c.getUpdatedAt()));
                time.getStyleClass().add("body-sm");
                time.setMinWidth(Region.USE_PREF_SIZE);
                row.getChildren().add(time);
            } else {
                Label catPill = new Label(c.getCategoryName() != null ? c.getCategoryName() : "Other");
                catPill.getStyleClass().add("pill-badge");
                catPill.setMinWidth(Region.USE_PREF_SIZE);
                row.getChildren().add(catPill);
            }

            row.setOnMouseClicked(e -> navigation.openPasswordDetails(c.getId()));
            container.getChildren().add(row);

            if (i < items.size() - 1) {
                Region div = new Region();
                div.getStyleClass().add("divider-line");
                container.getChildren().add(div);
            }
        }
    }
}
