package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Displays pinned favorite credentials in a 3-column action card grid matching favorites/code.html.
 */
public class FavoritesController {

    @FXML private Label subtitleLabel;
    @FXML private Button addPasswordBtn;
    @FXML private VBox favoritesHost;

    private NavigationManager navigation;
    private AppContext context;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        addPasswordBtn.setGraphic(IconFactory.createThemed("add", 16, "-pv-on-primary-container"));
        addPasswordBtn.setGraphicTextGap(8);
        addPasswordBtn.setOnAction(e -> navigation.navigateTo(AppRoute.ADD_PASSWORD));

        renderFavorites();
    }

    private void renderFavorites() {
        favoritesHost.getChildren().clear();
        List<Credential> favs = context.getVaultService().listFavorites();
        subtitleLabel.setText(favs.size() + " pinned account" + (favs.size() == 1 ? "" : "s") + " for instant one-click copy.");

        if (favs.isEmpty()) {
            favoritesHost.getChildren().add(UiComponents.createEmptyState(
                    "star",
                    "No favorite credentials yet",
                    "Pin frequently used logins from All Passwords or Password Details for quick access here.",
                    "Browse All Passwords",
                    () -> navigation.navigateTo(AppRoute.ALL_PASSWORDS)
            ));
            return;
        }

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(16);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(33.333);
            cc.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(cc);
        }

        int col = 0;
        int row = 0;
        for (Credential c : favs) {
            VBox card = buildFavoriteCard(c);
            grid.add(card, col, row);
            col++;
            if (col >= 3) {
                col = 0;
                row++;
            }
        }
        favoritesHost.getChildren().add(grid);
    }

    private VBox buildFavoriteCard(Credential c) {
        VBox card = new VBox(16);
        card.getStyleClass().add("card");

        // Header
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        StackPane avatar = UiComponents.createSiteAvatar(
                c.getInitials(), c.getId(), false,
                c.getWebsiteUrl().isBlank() ? c.getWebsiteName() : c.getWebsiteUrl());
        VBox titles = new VBox(2);
        titles.setMinWidth(0);
        HBox.setHgrow(titles, Priority.ALWAYS);
        Label siteLbl = new Label(c.getWebsiteName());
        siteLbl.getStyleClass().add("title-lg");
        siteLbl.setMinWidth(0);
        Label userLbl = new Label(c.getUsername().isBlank() ? c.getDisplayDomain() : c.getUsername());
        userLbl.getStyleClass().add("body-sm");
        userLbl.setMinWidth(0);
        titles.getChildren().addAll(siteLbl, userLbl);

        Button unpinBtn = new Button();
        unpinBtn.getStyleClass().add("btn-ghost-icon");
        unpinBtn.setMinWidth(Region.USE_PREF_SIZE);
        unpinBtn.setGraphic(IconFactory.createThemed("star", 20, "-pv-warning"));
        unpinBtn.setOnAction(e -> {
            context.getVaultService().toggleFavorite(c.getId(), false);
            navigation.refreshSidebarStats();
            renderFavorites();
            navigation.showToast("Removed " + c.getWebsiteName() + " from favorites", false);
        });
        header.getChildren().addAll(avatar, titles, unpinBtn);

        // Masked Password + Strength Box
        HBox pwBox = new HBox(10);
        pwBox.getStyleClass().add("surface-low-box");
        pwBox.setPadding(new Insets(10, 12, 10, 12));
        pwBox.setAlignment(Pos.CENTER_LEFT);
        Label masked = new Label("••••••••••••••");
        masked.getStyleClass().add("mono-md");
        Region sp2 = new Region();
        HBox.setHgrow(sp2, Priority.ALWAYS);

        PasswordStrengthAnalyzer.Assessment assessment = PasswordStrengthAnalyzer.analyze(c.getPassword());
        Label strengthLbl = new Label(assessment.tier().getLabel());
        strengthLbl.getStyleClass().add("label-sm");
        strengthLbl.getStyleClass().add(switch (assessment.tier()) {
            case WEAK -> "text-error";
            case FAIR -> "text-warning";
            case GOOD, STRONG -> "text-success";
        });
        pwBox.getChildren().addAll(masked, sp2, strengthLbl);

        // Footer
        HBox footer = new HBox(8);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.setStyle("-fx-border-color: -pv-outline-variant transparent transparent transparent; -fx-border-width: 1 0 0 0; -fx-padding: 12 0 0 0;");
        Label catBadge = new Label(c.getCategoryName() != null ? c.getCategoryName() : "Other");
        catBadge.getStyleClass().add("pill-badge");
        catBadge.setMinWidth(Region.USE_PREF_SIZE);

        Region sp3 = new Region();
        HBox.setHgrow(sp3, Priority.ALWAYS);

        Button detailsBtn = new Button("Details");
        detailsBtn.getStyleClass().add("btn-secondary");
        detailsBtn.setMinWidth(Region.USE_PREF_SIZE);
        detailsBtn.setOnAction(e -> navigation.openPasswordDetails(c.getId()));

        Button copyBtn = new Button("Copy");
        copyBtn.getStyleClass().add("btn-primary");
        copyBtn.setMinWidth(Region.USE_PREF_SIZE);
        copyBtn.setOnAction(e -> {
            int clearSec = context.getSettingsService().getSettings().getClipboardClearSeconds();
            context.getClipboardService().copyText(c.getPassword(), true, clearSec);
            String suffix = clearSec > 0 ? " — clears in " + clearSec + "s" : "";
            navigation.showToast("Password copied" + suffix, false);
        });

        footer.getChildren().addAll(catBadge, sp3, detailsBtn, copyBtn);
        card.getChildren().addAll(header, pwBox, footer);
        return card;
    }
}
