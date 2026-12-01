package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.utilities.IconFactory;
import javafx.event.Event;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Default & custom credential folder manager matching categories/code.html.
 */
public class CategoriesController {

    private static final String[] ICON_ACCENTS = {
            "-pv-primary", "-pv-success", "-pv-secondary", "-pv-primary", "-pv-warning", "-pv-secondary", "-pv-text-muted"
    };

    @FXML private Label subtitleLabel;
    @FXML private Button autoSortBtn;
    @FXML private Button newCategoryBtn;
    @FXML private VBox categoriesHost;

    private NavigationManager navigation;
    private AppContext context;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        autoSortBtn.setGraphic(IconFactory.createThemed("autorenew", 16, "-pv-text"));
        autoSortBtn.setGraphicTextGap(8);
        autoSortBtn.setOnAction(e -> com.quorix.passwordmanager.utilities.UiComponents.openAutoSortModal(
                navigation, context, this::renderCategories));

        newCategoryBtn.setGraphic(IconFactory.createThemed("create_new_folder", 16, "-pv-on-primary-container"));
        newCategoryBtn.setGraphicTextGap(8);
        newCategoryBtn.setOnAction(e -> openCategoryModal(null));

        renderCategories();
    }

    private void renderCategories() {
        categoriesHost.getChildren().clear();
        List<Category> categories = context.getVaultService().listCategories();
        int totalCount = context.getVaultService().getCredentialCountLockedSafe();
        subtitleLabel.setText("Organize your " + totalCount + " credentials across predefined or custom folders.");

        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(16);
        for (int i = 0; i < 4; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25);
            cc.setHgrow(Priority.ALWAYS);
            grid.getColumnConstraints().add(cc);
        }

        int col = 0;
        int row = 0;
        for (int idx = 0; idx < categories.size(); idx++) {
            Category cat = categories.get(idx);
            String accent = ICON_ACCENTS[idx % ICON_ACCENTS.length];
            VBox card = buildCategoryCard(cat, accent);
            grid.add(card, col, row);
            col++;
            if (col >= 4) {
                col = 0;
                row++;
            }
        }
        categoriesHost.getChildren().add(grid);
    }

    private VBox buildCategoryCard(Category cat, String accentColor) {
        VBox card = new VBox(16);
        card.getStyleClass().add("card-interactive");

        HBox top = new HBox(8);
        top.setAlignment(Pos.CENTER_LEFT);
        StackPane iconHolder = new StackPane(IconFactory.createThemed(cat.getIconName(), 24, accentColor));
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Label countBadge = new Label(Integer.toString(cat.getCredentialCount()));
        countBadge.getStyleClass().add("nav-badge");
        top.getChildren().addAll(iconHolder, sp, countBadge);

        VBox body = new VBox(4);
        Label title = new Label(cat.getName());
        title.getStyleClass().add("title-lg");
        Label desc = new Label(cat.getDescription());
        desc.getStyleClass().add("body-sm");
        desc.setWrapText(true);
        body.getChildren().addAll(title, desc);

        HBox footer = new HBox(4);
        footer.setAlignment(Pos.CENTER_RIGHT);
        if (!cat.isDefaultCategory()) {
            Button renameBtn = new Button();
            renameBtn.getStyleClass().add("btn-ghost-icon");
            renameBtn.setGraphic(IconFactory.createThemed("edit", 16, "-pv-text-muted"));
            renameBtn.addEventHandler(MouseEvent.MOUSE_CLICKED, Event::consume);
            renameBtn.setOnAction(e -> openCategoryModal(cat));

            Button deleteBtn = new Button();
            deleteBtn.getStyleClass().add("btn-ghost-icon");
            deleteBtn.setGraphic(IconFactory.createThemed("delete", 16, "-pv-text-muted"));
            deleteBtn.addEventHandler(MouseEvent.MOUSE_CLICKED, Event::consume);
            deleteBtn.setOnAction(e -> confirmDeleteCategory(cat));
            footer.getChildren().addAll(renameBtn, deleteBtn);
        } else {
            Label sys = new Label("Default");
            sys.getStyleClass().add("body-sm");
            footer.getChildren().add(sys);
        }

        card.getChildren().addAll(top, body, footer);
        card.setOnMouseClicked(e -> navigation.openAllPasswords(cat.getId(), null));
        return card;
    }

    private void openCategoryModal(Category editing) {
        boolean isEdit = editing != null;
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(440);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label(isEdit ? "Rename Category" : "Create Custom Category");
        title.getStyleClass().add("title-lg");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.getStyleClass().add("btn-ghost-icon");
        closeBtn.setGraphic(IconFactory.createThemed("close", 18, "-pv-text-muted"));
        closeBtn.setOnAction(e -> navigation.closeModal());
        header.getChildren().addAll(title, sp, closeBtn);

        VBox nameBox = new VBox(6);
        Label nameLbl = new Label("Category name");
        nameLbl.getStyleClass().add("label-md");
        TextField nameField = new TextField(isEdit ? editing.getName() : "");
        nameField.setPromptText("e.g. Travel & Passports");
        nameField.getStyleClass().add("field-input");
        nameBox.getChildren().addAll(nameLbl, nameField);

        VBox descBox = new VBox(6);
        Label descLbl = new Label("Description (optional)");
        descLbl.getStyleClass().add("label-md");
        TextField descField = new TextField(isEdit ? editing.getDescription() : "");
        descField.setPromptText("e.g. Airlines, hotels & loyalty programs");
        descField.getStyleClass().add("field-input");
        descBox.getChildren().addAll(descLbl, descField);

        Label errLbl = new Label();
        errLbl.getStyleClass().addAll("body-sm", "text-error");
        errLbl.setVisible(false);
        errLbl.setManaged(false);

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button cancelBtn = new Button("Cancel");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setOnAction(e -> navigation.closeModal());
        Button saveBtn = new Button(isEdit ? "Save Changes" : "Create Category");
        saveBtn.getStyleClass().add("btn-primary");
        saveBtn.setOnAction(e -> {
            try {
                if (isEdit) {
                    context.getVaultService().renameCategory(editing.getId(), nameField.getText(), descField.getText());
                    navigation.showToast("Category updated", false);
                } else {
                    context.getVaultService().createCategory(nameField.getText(), descField.getText(), "folder_open");
                    navigation.showToast("Category created", false);
                }
                navigation.closeModal();
                renderCategories();
            } catch (Exception ex) {
                errLbl.setText(ex.getMessage());
                errLbl.setVisible(true);
                errLbl.setManaged(true);
            }
        });
        footer.getChildren().addAll(cancelBtn, saveBtn);

        modal.getChildren().addAll(header, nameBox, descBox, errLbl, footer);
        navigation.showModal(modal);
    }

    private void confirmDeleteCategory(Category cat) {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(420);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Delete \"" + cat.getName() + "\" category?");
        title.getStyleClass().add("title-lg");
        header.getChildren().addAll(IconFactory.createThemed("delete_forever", 22, "-pv-error"), title);

        Label body = new Label("Any credentials currently assigned to \"" + cat.getName()
                + "\" (" + cat.getCredentialCount() + " items) will be moved safely to the \"Other\" folder.");
        body.getStyleClass().addAll("body-md", "text-muted");
        body.setWrapText(true);

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button cancel = new Button("Cancel");
        cancel.getStyleClass().add("btn-secondary");
        cancel.setOnAction(e -> navigation.closeModal());
        Button del = new Button("Delete Category");
        del.getStyleClass().add("btn-destructive");
        del.setOnAction(e -> {
            context.getVaultService().deleteCategory(cat.getId());
            navigation.closeModal();
            renderCategories();
            navigation.showToast("Category deleted", false);
        });
        footer.getChildren().addAll(cancel, del);

        modal.getChildren().addAll(header, body, footer);
        navigation.showModal(modal);
    }
}
