package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.services.VaultService.SortMode;
import com.quorix.passwordmanager.utilities.DateFormatter;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Credential vault directory supporting search, category filtering, sorting, list/grid views, and actions.
 */
public class AllPasswordsController {

    @FXML private Label countSubtitleLabel;
    @FXML private Button addPasswordBtn;
    @FXML private FlowPane categoryPillsPane;
    @FXML private StackPane filterSearchIcon;
    @FXML private TextField filterSearchField;
    @FXML private ComboBox<SortMode> sortCombo;
    @FXML private Button listViewBtn;
    @FXML private Button gridViewBtn;
    @FXML private VBox credentialsHost;

    private NavigationManager navigation;
    private AppContext context;

    private Long selectedCategoryId;
    private boolean gridMode = false;

    public void init(NavigationManager navigation, AppContext context, Long initialCategoryId, String initialQuery) {
        this.navigation = navigation;
        this.context = context;
        this.selectedCategoryId = initialCategoryId;

        addPasswordBtn.setGraphic(IconFactory.createThemed("add", 16, "-pv-on-primary-container"));
        addPasswordBtn.setGraphicTextGap(8);
        addPasswordBtn.setOnAction(e -> navigation.openAddPassword(null, selectedCategoryId));

        filterSearchIcon.getChildren().setAll(IconFactory.createThemed("search", 16, "-pv-outline"));
        if (initialQuery != null && !initialQuery.isBlank()) {
            filterSearchField.setText(initialQuery);
        }
        filterSearchField.textProperty().addListener((obs, o, n) -> renderCredentials());

        sortCombo.getItems().setAll(SortMode.values());
        sortCombo.setValue(SortMode.RECENTLY_UPDATED);
        sortCombo.setOnAction(e -> renderCredentials());

        listViewBtn.setOnAction(e -> {
            gridMode = false;
            updateViewToggleStyles();
            renderCredentials();
        });
        gridViewBtn.setOnAction(e -> {
            gridMode = true;
            updateViewToggleStyles();
            renderCredentials();
        });

        updateViewToggleStyles();
        renderCategoryPills();
        renderCredentials();
    }

    private void updateViewToggleStyles() {
        listViewBtn.setGraphic(IconFactory.createThemed("view_list", 18, !gridMode ? "-pv-primary" : "-pv-text-muted"));
        listViewBtn.setStyle(!gridMode ? "-fx-background-color: -pv-surface-highest; -fx-background-radius: 6;" : "");
        gridViewBtn.setGraphic(IconFactory.createThemed("grid_view", 18, gridMode ? "-pv-primary" : "-pv-text-muted"));
        gridViewBtn.setStyle(gridMode ? "-fx-background-color: -pv-surface-highest; -fx-background-radius: 6;" : "");
    }

    private void renderCategoryPills() {
        categoryPillsPane.getChildren().clear();
        List<Credential> all = context.getVaultService().listAllCredentials();
        List<Category> categories = context.getVaultService().listCategories();

        countSubtitleLabel.setText(all.size() + " encrypted credential" + (all.size() == 1 ? "" : "s") + " stored in your local vault.");

        Button allPill = new Button("All (" + all.size() + ")");
        allPill.getStyleClass().add("filter-pill");
        if (selectedCategoryId == null) {
            allPill.getStyleClass().add("filter-pill-active");
        }
        allPill.setOnAction(e -> {
            selectedCategoryId = null;
            renderCategoryPills();
            renderCredentials();
        });
        categoryPillsPane.getChildren().add(allPill);

        for (Category cat : categories) {
            Button pill = new Button(cat.getName() + " (" + cat.getCredentialCount() + ")");
            pill.getStyleClass().add("filter-pill");
            if (selectedCategoryId != null && selectedCategoryId == cat.getId()) {
                pill.getStyleClass().add("filter-pill-active");
            }
            pill.setOnAction(e -> {
                selectedCategoryId = cat.getId();
                renderCategoryPills();
                renderCredentials();
            });
            categoryPillsPane.getChildren().add(pill);
        }
    }

    private void renderCredentials() {
        credentialsHost.getChildren().clear();
        List<Credential> results = context.getVaultService().searchAndFilter(
                filterSearchField.getText(), selectedCategoryId, sortCombo.getValue());

        if (results.isEmpty()) {
            boolean hasFilter = (filterSearchField.getText() != null && !filterSearchField.getText().isBlank())
                    || selectedCategoryId != null;
            credentialsHost.getChildren().add(UiComponents.createEmptyState(
                    "lock",
                    hasFilter ? "No matching credentials" : "Your vault is empty",
                    hasFilter ? "Try clearing your search or selecting another category." : "Add your first account credential to encrypt and store it safely.",
                    hasFilter ? "Clear Filters" : "Add Password",
                    hasFilter ? () -> {
                        selectedCategoryId = null;
                        filterSearchField.clear();
                        renderCategoryPills();
                        renderCredentials();
                    } : () -> navigation.navigateTo(AppRoute.ADD_PASSWORD)
            ));
            return;
        }

        if (gridMode) {
            renderGrid(results);
        } else {
            renderTable(results);
        }
    }

    private void renderTable(List<Credential> items) {
        VBox tableCard = new VBox();
        tableCard.setStyle("-fx-background-color: -pv-surface-container; -fx-border-color: -pv-outline-variant; -fx-border-width: 1; -fx-border-radius: 16; -fx-background-radius: 16;");

        HBox header = new HBox(16);
        header.getStyleClass().add("table-header-row");
        header.setAlignment(Pos.CENTER_LEFT);
        header.getChildren().addAll(
                headerCell("Website", 240, true),
                headerCell("Username", 200, true),
                headerCell("Password", 130, false),
                headerCell("Category", 120, false),
                headerCell("Updated", 110, false),
                headerCell("Actions", 140, false)
        );
        tableCard.getChildren().add(header);

        for (Credential c : items) {
            HBox row = new HBox(16);
            row.getStyleClass().add("table-data-row");
            row.setAlignment(Pos.CENTER_LEFT);

            // Website cell
            HBox siteCell = new HBox(12);
            siteCell.setAlignment(Pos.CENTER_LEFT);
            siteCell.setPrefWidth(240);
            siteCell.setMinWidth(200);
            HBox.setHgrow(siteCell, Priority.ALWAYS);
            siteCell.setStyle("-fx-cursor: hand;");
            siteCell.setOnMouseClicked(e -> navigation.openPasswordDetails(c.getId()));
            StackPane avatar = UiComponents.createSiteAvatar(c.getInitials(), c.getId(), false);
            VBox siteText = new VBox(1);
            Label siteTitle = new Label(c.getWebsiteName());
            siteTitle.getStyleClass().add("title-md");
            Label siteDomain = new Label(c.getDisplayDomain().isEmpty() ? "â€”" : c.getDisplayDomain());
            siteDomain.getStyleClass().add("body-sm");
            siteText.getChildren().addAll(siteTitle, siteDomain);
            siteCell.getChildren().addAll(avatar, siteText);

            // Username cell
            Label userLbl = new Label(c.getUsername().isBlank() ? "â€”" : c.getUsername());
            userLbl.getStyleClass().addAll("body-md", "text-muted");
            userLbl.setPrefWidth(200);
            userLbl.setMinWidth(140);
            HBox.setHgrow(userLbl, Priority.ALWAYS);

            // Masked Password cell
            Label pwLbl = new Label("â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢");
            pwLbl.getStyleClass().add("mono-md");
            pwLbl.setPrefWidth(130);
            pwLbl.setMinWidth(110);

            // Category cell
            StackPane catCell = new StackPane();
            catCell.setPrefWidth(120);
            catCell.setMinWidth(100);
            catCell.setAlignment(Pos.CENTER_LEFT);
            Label catBadge = new Label(c.getCategoryName() != null ? c.getCategoryName() : "Other");
            catBadge.getStyleClass().add("pill-badge");
            catCell.getChildren().add(catBadge);

            // Updated cell
            Label updLbl = new Label(DateFormatter.formatDate(c.getUpdatedAt()));
            updLbl.getStyleClass().add("body-sm");
            updLbl.setPrefWidth(110);
            updLbl.setMinWidth(95);

            // Actions cell
            HBox actions = buildRowActions(c);
            actions.setPrefWidth(140);
            actions.setMinWidth(140);
            actions.setAlignment(Pos.CENTER_RIGHT);

            row.getChildren().addAll(siteCell, userLbl, pwLbl, catCell, updLbl, actions);
            tableCard.getChildren().add(row);
        }

        credentialsHost.getChildren().add(tableCard);
    }

    private void renderGrid(List<Credential> items) {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(16);

        int col = 0;
        int row = 0;
        for (Credential c : items) {
            VBox card = new VBox(14);
            card.getStyleClass().add("card");
            card.setPrefWidth(360);
            card.setMaxWidth(Double.MAX_VALUE);
            GridPane.setHgrow(card, Priority.ALWAYS);

            HBox top = new HBox(12);
            top.setAlignment(Pos.CENTER_LEFT);
            StackPane avatar = UiComponents.createSiteAvatar(c.getInitials(), c.getId(), false);
            VBox titles = new VBox(2);
            Label name = new Label(c.getWebsiteName());
            name.getStyleClass().add("title-lg");
            Label user = new Label(c.getUsername().isBlank() ? c.getDisplayDomain() : c.getUsername());
            user.getStyleClass().add("body-sm");
            titles.getChildren().addAll(name, user);
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            Button favBtn = createFavoriteButton(c);
            top.getChildren().addAll(avatar, titles, sp, favBtn);

            HBox pwBox = new HBox(8);
            pwBox.getStyleClass().add("surface-low-box");
            pwBox.setPadding(new Insets(10, 12, 10, 12));
            pwBox.setAlignment(Pos.CENTER_LEFT);
            Label masked = new Label("â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢â€¢");
            masked.getStyleClass().add("mono-md");
            Region sp2 = new Region();
            HBox.setHgrow(sp2, Priority.ALWAYS);
            Label cat = new Label(c.getCategoryName() != null ? c.getCategoryName() : "Other");
            cat.getStyleClass().add("pill-badge");
            pwBox.getChildren().addAll(masked, sp2, cat);

            HBox footer = new HBox(8);
            footer.setAlignment(Pos.CENTER_RIGHT);
            Button detailsBtn = new Button("Details");
            detailsBtn.getStyleClass().add("btn-secondary");
            detailsBtn.setOnAction(e -> navigation.openPasswordDetails(c.getId()));
            Button copyBtn = new Button("Copy");
            copyBtn.getStyleClass().add("btn-primary");
            copyBtn.setOnAction(e -> copyPassword(c));
            footer.getChildren().addAll(detailsBtn, copyBtn);

            card.getChildren().addAll(top, pwBox, footer);
            grid.add(card, col, row);

            col++;
            if (col >= 3) {
                col = 0;
                row++;
            }
        }
        credentialsHost.getChildren().add(grid);
    }

    private HBox buildRowActions(Credential c) {
        HBox actions = new HBox(4);

        Button favBtn = createFavoriteButton(c);

        Button copyBtn = new Button();
        copyBtn.getStyleClass().add("btn-ghost-icon");
        copyBtn.setGraphic(IconFactory.createThemed("content_copy", 17, "-pv-text-muted"));
        copyBtn.setOnAction(e -> copyPassword(c));

        Button openBtn = new Button();
        openBtn.getStyleClass().add("btn-ghost-icon");
        openBtn.setGraphic(IconFactory.createThemed("open_in_new", 17, "-pv-text-muted"));
        openBtn.setOnAction(e -> navigation.openPasswordDetails(c.getId()));

        Button delBtn = new Button();
        delBtn.getStyleClass().add("btn-ghost-icon");
        delBtn.setGraphic(IconFactory.createThemed("delete", 17, "-pv-text-muted"));
        delBtn.setOnAction(e -> confirmDelete(c));

        actions.getChildren().addAll(favBtn, copyBtn, openBtn, delBtn);
        return actions;
    }

    private Button createFavoriteButton(Credential c) {
        Button favBtn = new Button();
        favBtn.getStyleClass().add("btn-ghost-icon");
        favBtn.setGraphic(IconFactory.createThemed(
                c.isFavorite() ? "star" : "star_outline",
                18,
                c.isFavorite() ? "-pv-warning" : "-pv-outline"));
        favBtn.setOnAction(e -> {
            context.getVaultService().toggleFavorite(c.getId(), !c.isFavorite());
            navigation.refreshSidebarStats();
            renderCredentials();
            navigation.showToast(c.isFavorite() ? "Removed from favorites" : "Pinned to favorites", false);
        });
        return favBtn;
    }

    private void copyPassword(Credential c) {
        int clearSec = context.getSettingsService().getSettings().getClipboardClearSeconds();
        context.getClipboardService().copyText(c.getPassword(), true, clearSec);
        String suffix = clearSec > 0 ? " â€” clears in " + clearSec + "s" : "";
        navigation.showToast("Password copied" + suffix, false);
    }

    private void confirmDelete(Credential c) {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(420);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Delete " + c.getWebsiteName() + " credential?");
        title.getStyleClass().add("title-lg");
        header.getChildren().addAll(IconFactory.createThemed("delete_forever", 22, "-pv-error"), title);

        Label body = new Label("This permanently removes the " + c.getWebsiteName()
                + " login from your encrypted vault and cannot be undone.");
        body.getStyleClass().addAll("body-md", "text-muted");
        body.setWrapText(true);

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button keepBtn = new Button("Keep Credential");
        keepBtn.getStyleClass().add("btn-secondary");
        keepBtn.setOnAction(e -> navigation.closeModal());
        Button deleteBtn = new Button("Delete Permanently");
        deleteBtn.getStyleClass().add("btn-destructive");
        deleteBtn.setOnAction(e -> {
            context.getVaultService().deleteCredential(c.getId());
            navigation.closeModal();
            navigation.refreshSidebarStats();
            renderCategoryPills();
            renderCredentials();
            navigation.showToast("Credential deleted", false);
        });
        footer.getChildren().addAll(keepBtn, deleteBtn);

        modal.getChildren().addAll(header, body, footer);
        navigation.showModal(modal);
    }

    private Label headerCell(String text, double prefWidth, boolean grow) {
        Label lbl = new Label(text);
        lbl.getStyleClass().addAll("label-md", "text-muted");
        lbl.setPrefWidth(prefWidth);
        if (grow) {
            HBox.setHgrow(lbl, Priority.ALWAYS);
        }
        if ("Actions".equals(text)) {
            lbl.setAlignment(Pos.CENTER_RIGHT);
        }
        return lbl;
    }
}
