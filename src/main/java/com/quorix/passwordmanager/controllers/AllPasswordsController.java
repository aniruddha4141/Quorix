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
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Credential vault directory supporting search, category filtering, sorting, list/grid views, and actions.
 */
public class AllPasswordsController {

    private static final int TABLE_BATCH_SIZE = 40;
    private static final int GRID_BATCH_SIZE = 30;

    @FXML private ScrollPane rootScrollPane;
    @FXML private Label countSubtitleLabel;
    @FXML private Button autoSortBtn;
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

    private List<Credential> cachedAllCredentials = List.of();
    private List<Category> cachedCategories = List.of();
    private List<Credential> currentResults = List.of();
    private int renderedCount = 0;
    private VBox activeTableCard;
    private GridPane activeGrid;
    private HBox activeLoadMoreBar;

    public void init(NavigationManager navigation, AppContext context, Long initialCategoryId, String initialQuery) {
        this.navigation = navigation;
        this.context = context;
        this.selectedCategoryId = initialCategoryId;

        autoSortBtn.setGraphic(IconFactory.createThemed("autorenew", 16, "-pv-text"));
        autoSortBtn.setGraphicTextGap(8);
        autoSortBtn.setOnAction(e -> UiComponents.openAutoSortModal(navigation, context, () -> {
            reloadVaultCache();
            renderCategoryPills();
            renderCredentials();
        }));

        addPasswordBtn.setGraphic(IconFactory.createThemed("add", 16, "-pv-on-primary-container"));
        addPasswordBtn.setGraphicTextGap(8);
        addPasswordBtn.setOnAction(e -> navigation.openAddPassword(null, selectedCategoryId));

        filterSearchIcon.getChildren().setAll(IconFactory.createThemed("search", 16, "-pv-outline"));
        UiComponents.bindContainerFocusClass("search-box", "search-box-focused", filterSearchField);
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

        if (rootScrollPane != null) {
            rootScrollPane.vvalueProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal.doubleValue() >= 0.85 && renderedCount < currentResults.size()) {
                    appendNextBatch();
                }
            });
        }

        reloadVaultCache();
        updateViewToggleStyles();
        renderCategoryPills();
        renderCredentials();
    }

    private void reloadVaultCache() {
        cachedAllCredentials = new ArrayList<>(context.getVaultService().listAllCredentials());
        cachedCategories = context.getVaultService().listCategories();
    }

    private void updateViewToggleStyles() {
        listViewBtn.setGraphic(IconFactory.createThemed("view_list", 18, !gridMode ? "-pv-primary" : "-pv-text-muted"));
        listViewBtn.setStyle(!gridMode ? "-fx-background-color: -pv-surface-highest; -fx-background-radius: 6;" : "");
        gridViewBtn.setGraphic(IconFactory.createThemed("grid_view", 18, gridMode ? "-pv-primary" : "-pv-text-muted"));
        gridViewBtn.setStyle(gridMode ? "-fx-background-color: -pv-surface-highest; -fx-background-radius: 6;" : "");
    }

    private void renderCategoryPills() {
        categoryPillsPane.getChildren().clear();
        List<Credential> all = cachedAllCredentials;
        List<Category> categories = cachedCategories;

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
        activeTableCard = null;
        activeGrid = null;
        activeLoadMoreBar = null;
        renderedCount = 0;

        currentResults = context.getVaultService().filterAndSort(
                cachedAllCredentials, filterSearchField.getText(), selectedCategoryId, sortCombo.getValue());

        if (currentResults.isEmpty()) {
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
            renderGrid();
        } else {
            renderTable();
        }
        appendNextBatch();
    }

    private void renderTable() {
        activeTableCard = new VBox();
        activeTableCard.setStyle("-fx-background-color: -pv-surface-container; -fx-border-color: -pv-outline-variant; -fx-border-width: 1; -fx-border-radius: 16; -fx-background-radius: 16;");

        HBox header = new HBox(16);
        header.getStyleClass().add("table-header-row");
        header.setAlignment(Pos.CENTER_LEFT);
        header.getChildren().addAll(
                headerCell("Website", 200, 240, true),
                headerCell("Username", 150, 200, true),
                headerCell("Password", 130, 130, false),
                headerCell("Category", 120, 120, false),
                headerCell("Updated", 110, 110, false),
                headerCell("Actions", 140, 140, false)
        );
        activeTableCard.getChildren().add(header);
        credentialsHost.getChildren().add(activeTableCard);
    }

    private void appendNextBatch() {
        if (renderedCount >= currentResults.size()) {
            return;
        }
        int batchSize = gridMode ? GRID_BATCH_SIZE : TABLE_BATCH_SIZE;
        int end = Math.min(renderedCount + batchSize, currentResults.size());
        List<Credential> slice = currentResults.subList(renderedCount, end);
        if (gridMode) {
            appendGridItems(slice, renderedCount);
        } else {
            appendTableRows(slice);
        }
        renderedCount = end;
        updateLoadMoreBar();
    }

    private void appendTableRows(List<Credential> items) {
        for (Credential c : items) {
            HBox row = new HBox(16);
            row.getStyleClass().add("table-data-row");
            row.setAlignment(Pos.CENTER_LEFT);

            // Website cell
            HBox siteCell = new HBox(12);
            siteCell.setAlignment(Pos.CENTER_LEFT);
            configureColumn(siteCell, 200, 240, true);
            siteCell.setStyle("-fx-cursor: hand;");
            siteCell.setOnMouseClicked(e -> navigation.openPasswordDetails(c.getId()));
            StackPane avatar = UiComponents.createSiteAvatar(
                c.getInitials(), c.getId(), false,
                c.getWebsiteUrl().isBlank() ? c.getWebsiteName() : c.getWebsiteUrl());
            VBox siteText = new VBox(1);
            siteText.setMinWidth(0);
            HBox.setHgrow(siteText, Priority.ALWAYS);
            Label siteTitle = new Label(c.getWebsiteName());
            siteTitle.getStyleClass().add("title-md");
            Label siteDomain = new Label(c.getDisplayDomain().isEmpty() ? "—" : c.getDisplayDomain());
            siteDomain.getStyleClass().add("body-sm");
            siteText.getChildren().addAll(siteTitle, siteDomain);
            siteCell.getChildren().addAll(avatar, siteText);

            // Username cell
            Label userLbl = new Label(c.getUsername().isBlank() ? "—" : c.getUsername());
            userLbl.getStyleClass().addAll("body-md", "text-muted");
            configureColumn(userLbl, 150, 200, true);

            // Masked Password cell
            Label pwLbl = new Label("••••••••••••");
            pwLbl.getStyleClass().add("mono-md");
            configureColumn(pwLbl, 130, 130, false);

            // Category cell
            StackPane catCell = new StackPane();
            configureColumn(catCell, 120, 120, false);
            catCell.setAlignment(Pos.CENTER_LEFT);
            Label catBadge = new Label(c.getCategoryName() != null ? c.getCategoryName() : "Other");
            catBadge.getStyleClass().add("pill-badge");
            catCell.getChildren().add(catBadge);

            // Updated cell
            Label updLbl = new Label(DateFormatter.formatDate(c.getUpdatedAt()));
            updLbl.getStyleClass().add("body-sm");
            configureColumn(updLbl, 110, 110, false);

            // Actions cell
            HBox actions = buildRowActions(c);
            configureColumn(actions, 140, 140, false);
            actions.setAlignment(Pos.CENTER_RIGHT);

            row.getChildren().addAll(siteCell, userLbl, pwLbl, catCell, updLbl, actions);
            activeTableCard.getChildren().add(row);
        }
    }

    private void renderGrid() {
        activeGrid = new GridPane();
        activeGrid.setHgap(16);
        activeGrid.setVgap(16);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(33.333);
            cc.setHgrow(Priority.ALWAYS);
            activeGrid.getColumnConstraints().add(cc);
        }
        credentialsHost.getChildren().add(activeGrid);
    }

    private void appendGridItems(List<Credential> items, int startIndex) {
        int col = startIndex % 3;
        int row = startIndex / 3;
        for (Credential c : items) {
            VBox card = new VBox(14);
            card.getStyleClass().add("card");
            card.setMinWidth(0);
            card.setMaxWidth(Double.MAX_VALUE);
            GridPane.setHgrow(card, Priority.ALWAYS);

            HBox top = new HBox(12);
            top.setAlignment(Pos.CENTER_LEFT);
            StackPane avatar = UiComponents.createSiteAvatar(
                c.getInitials(), c.getId(), false,
                c.getWebsiteUrl().isBlank() ? c.getWebsiteName() : c.getWebsiteUrl());
            VBox titles = new VBox(2);
            titles.setMinWidth(0);
            HBox.setHgrow(titles, Priority.ALWAYS);
            Label name = new Label(c.getWebsiteName());
            name.getStyleClass().add("title-lg");
            name.setMinWidth(0);
            Label user = new Label(c.getUsername().isBlank() ? c.getDisplayDomain() : c.getUsername());
            user.getStyleClass().add("body-sm");
            user.setMinWidth(0);
            titles.getChildren().addAll(name, user);
            Button favBtn = createFavoriteButton(c);
            favBtn.setMinWidth(Region.USE_PREF_SIZE);
            top.getChildren().addAll(avatar, titles, favBtn);

            HBox pwBox = new HBox(8);
            pwBox.getStyleClass().add("surface-low-box");
            pwBox.setPadding(new Insets(10, 12, 10, 12));
            pwBox.setAlignment(Pos.CENTER_LEFT);
            Label masked = new Label("••••••••••••••");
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
            activeGrid.add(card, col, row);

            col++;
            if (col >= 3) {
                col = 0;
                row++;
            }
        }
    }

    private void updateLoadMoreBar() {
        if (activeLoadMoreBar != null) {
            credentialsHost.getChildren().remove(activeLoadMoreBar);
            activeLoadMoreBar = null;
        }
        if (renderedCount >= currentResults.size()) {
            return;
        }
        HBox bar = new HBox(12);
        bar.setAlignment(Pos.CENTER);
        bar.setPadding(new Insets(8, 0, 8, 0));

        Label status = new Label("Showing " + renderedCount + " of " + currentResults.size() + " credentials");
        status.getStyleClass().addAll("body-sm", "text-muted");

        Button loadMoreBtn = new Button("Load More");
        loadMoreBtn.getStyleClass().add("btn-secondary");
        loadMoreBtn.setOnAction(e -> appendNextBatch());

        Button showAllBtn = new Button("Show All (" + currentResults.size() + ")");
        showAllBtn.getStyleClass().add("btn-secondary");
        showAllBtn.setOnAction(e -> {
            List<Credential> rest = currentResults.subList(renderedCount, currentResults.size());
            if (gridMode) {
                appendGridItems(rest, renderedCount);
            } else {
                appendTableRows(rest);
            }
            renderedCount = currentResults.size();
            updateLoadMoreBar();
        });

        bar.getChildren().addAll(status, loadMoreBtn, showAllBtn);
        activeLoadMoreBar = bar;
        credentialsHost.getChildren().add(bar);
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
        updateFavoriteIcon(favBtn, c.isFavorite());
        favBtn.setOnAction(e -> {
            boolean nextFav = !c.isFavorite();
            context.getVaultService().toggleFavorite(c.getId(), nextFav);
            c.setFavorite(nextFav);
            updateFavoriteIcon(favBtn, nextFav);
            navigation.refreshSidebarStats();
            navigation.showToast(nextFav ? "Pinned to favorites" : "Removed from favorites", false);
        });
        return favBtn;
    }

    private void updateFavoriteIcon(Button favBtn, boolean favorite) {
        favBtn.setGraphic(IconFactory.createThemed(
                favorite ? "star" : "star_outline",
                18,
                favorite ? "-pv-warning" : "-pv-outline"));
    }

    private void copyPassword(Credential c) {
        int clearSec = context.getSettingsService().getSettings().getClipboardClearSeconds();
        context.getClipboardService().copyText(c.getPassword(), true, clearSec);
        String suffix = clearSec > 0 ? " — clears in " + clearSec + "s" : "";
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
            reloadVaultCache();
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

    private Label headerCell(String text, double minWidth, double prefWidth, boolean grow) {
        Label lbl = new Label(text);
        lbl.getStyleClass().addAll("label-md", "text-muted");
        configureColumn(lbl, minWidth, prefWidth, grow);
        if ("Actions".equals(text)) {
            lbl.setAlignment(Pos.CENTER_RIGHT);
        }
        return lbl;
    }

    private static void configureColumn(Region node, double minWidth, double prefWidth, boolean grow) {
        node.setMinWidth(minWidth);
        node.setPrefWidth(prefWidth);
        if (grow) {
            node.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(node, Priority.ALWAYS);
        } else {
            node.setMaxWidth(prefWidth);
        }
    }
}
