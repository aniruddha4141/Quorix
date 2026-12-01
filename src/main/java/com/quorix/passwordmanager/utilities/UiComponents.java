package com.quorix.passwordmanager.utilities;

import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;
import com.quorix.passwordmanager.services.FaviconService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.List;

/**
 * Shared UI factory helpers for strength bars, avatars, empty states, and modals.
 */
public final class UiComponents {

    private static final String[] AVATAR_ACCENTS = {
            "-pv-primary", "-pv-secondary", "-pv-success", "-pv-warning"
    };

    private UiComponents() {
    }

    public static StackPane createSiteAvatar(String initials, long seed, boolean large) {
        return createSiteAvatar(initials, seed, large, null);
    }

    public static StackPane createSiteAvatar(String initials, long seed, boolean large, String websiteUrlOrIssuer) {
        StackPane box = new StackPane();
        box.getStyleClass().add(large ? "site-avatar-lg" : "site-avatar");
        Label lbl = new Label(initials);
        lbl.getStyleClass().add(large ? "headline-md" : "title-md");
        String accent = AVATAR_ACCENTS[Math.floorMod(seed, AVATAR_ACCENTS.length)];
        lbl.setStyle("-fx-text-fill: " + accent + ";");
        box.getChildren().add(lbl);

        if (websiteUrlOrIssuer != null && !websiteUrlOrIssuer.isBlank()) {
            double logoSize = large ? 36 : 24;
            FaviconService.loadLogoAsync(websiteUrlOrIssuer, img -> {
                ImageView iv = new ImageView(img);
                iv.setFitWidth(logoSize);
                iv.setFitHeight(logoSize);
                iv.setPreserveRatio(true);
                iv.setSmooth(true);
                Rectangle clip = new Rectangle(logoSize, logoSize);
                clip.setArcWidth(large ? 10 : 6);
                clip.setArcHeight(large ? 10 : 6);
                iv.setClip(clip);
                box.getChildren().setAll(iv);
            });
        }
        return box;
    }

    public static void updateStrengthSegments(List<Region> segments, Label feedbackLabel,
                                              PasswordStrengthAnalyzer.Assessment assessment) {
        int active = assessment.tier().getSegments();
        String activeClass = switch (assessment.tier()) {
            case WEAK -> "strength-seg-weak";
            case FAIR -> "strength-seg-fair";
            case GOOD, STRONG -> "strength-seg-strong";
        };

        for (int i = 0; i < segments.size(); i++) {
            Region seg = segments.get(i);
            seg.getStyleClass().removeAll("strength-seg-empty", "strength-seg-weak", "strength-seg-fair", "strength-seg-strong");
            seg.getStyleClass().add(i < active ? activeClass : "strength-seg-empty");
        }

        if (feedbackLabel != null) {
            feedbackLabel.getStyleClass().removeAll("text-error", "text-warning", "text-success", "text-muted");
            String textClass = switch (assessment.tier()) {
                case WEAK -> "text-error";
                case FAIR -> "text-warning";
                case GOOD, STRONG -> "text-success";
            };
            feedbackLabel.getStyleClass().add(textClass);
            feedbackLabel.setText(assessment.tier().getLabel() + " · " + Math.round(assessment.entropyBits()) + "-bit entropy");
        }
    }

    public static HBox createStrengthBarRow(List<Region> outSegments) {
        HBox bar = new HBox(6);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(bar, Priority.ALWAYS);
        for (int i = 0; i < 4; i++) {
            Region seg = new Region();
            seg.getStyleClass().add("strength-seg-empty");
            seg.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(seg, Priority.ALWAYS);
            outSegments.add(seg);
            bar.getChildren().add(seg);
        }
        return bar;
    }

    public static VBox createEmptyState(String iconName, String title, String message,
                                        String actionLabel, Runnable actionHandler) {
        VBox box = new VBox(12);
        box.getStyleClass().add("card");
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(40, 28, 40, 28));

        StackPane iconWrap = new StackPane(IconFactory.createThemed(iconName, 28, "-pv-primary"));
        iconWrap.setStyle("-fx-background-color: -pv-surface-high; -fx-background-radius: 14px; -fx-min-width: 56px; -fx-min-height: 56px; -fx-max-width: 56px; -fx-max-height: 56px;");

        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("title-lg");

        Label msgLbl = new Label(message);
        msgLbl.getStyleClass().add("body-md");
        msgLbl.getStyleClass().add("text-muted");
        msgLbl.setWrapText(true);
        msgLbl.setMaxWidth(420);
        msgLbl.setAlignment(Pos.CENTER);

        box.getChildren().addAll(iconWrap, titleLbl, msgLbl);

        if (actionLabel != null && actionHandler != null) {
            Button btn = new Button(actionLabel);
            btn.getStyleClass().add("btn-primary");
            btn.setOnAction(e -> actionHandler.run());
            box.getChildren().add(btn);
        }
        return box;
    }

    public static HBox createStatusBadge(String text, String badgeStyleClass) {
        Label lbl = new Label(text);
        lbl.setStyle("-fx-text-fill: inherit; -fx-font-size: 12px; -fx-font-weight: 600;");
        HBox badge = new HBox(4, lbl);
        badge.setAlignment(Pos.CENTER);
        badge.getStyleClass().add(badgeStyleClass);
        return badge;
    }

    public static Node createSpacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    /**
     * Toggles a CSS focus class on the nearest ancestor matching {@code containerStyleClass}
     * whenever any of the supplied controls gains or loses focus.
     */
    public static void bindContainerFocusClass(String containerStyleClass, String focusedClass,
                                               javafx.scene.control.Control... controls) {
        if (controls == null) {
            return;
        }
        for (javafx.scene.control.Control control : controls) {
            if (control == null) {
                continue;
            }
            control.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                javafx.scene.Parent cur = control.getParent();
                while (cur != null && !cur.getStyleClass().contains(containerStyleClass)) {
                    cur = cur.getParent();
                }
                if (cur != null) {
                    cur.getStyleClass().remove(focusedClass);
                    if (Boolean.TRUE.equals(isFocused)) {
                        cur.getStyleClass().add(focusedClass);
                    }
                }
            });
        }
    }

    /**
     * Opens a shared modal allowing the user to auto-sort credentials into built-in categories.
     */
    public static void openAutoSortModal(com.quorix.passwordmanager.navigation.NavigationManager navigation,
                                         com.quorix.passwordmanager.configuration.AppContext context,
                                         Runnable onSorted) {
        VBox modal = new VBox(16);
        modal.getStyleClass().add("modal-card");
        modal.setMaxWidth(460);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Auto-Sort Passwords");
        title.getStyleClass().add("title-lg");
        header.getChildren().addAll(IconFactory.createThemed("autorenew", 22, "-pv-primary"), title);

        Label body = new Label("Automatically organize your saved passwords into Work, Banking, Email, Social Media, Shopping, and Entertainment using their website URL and name (100% offline).");
        body.getStyleClass().addAll("body-md", "text-muted");
        body.setWrapText(true);

        javafx.scene.control.CheckBox onlyOtherCheck = new javafx.scene.control.CheckBox("Only sort passwords currently in \"Other\" (keep manual folders)");
        onlyOtherCheck.setSelected(true);
        onlyOtherCheck.getStyleClass().add("pv-check");

        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER_RIGHT);
        Button cancelBtn = new Button("Cancel");
        cancelBtn.getStyleClass().add("btn-secondary");
        cancelBtn.setOnAction(e -> navigation.closeModal());

        Button runBtn = new Button("Auto-Sort Now");
        runBtn.getStyleClass().add("btn-primary");
        runBtn.setOnAction(e -> {
            try {
                var res = context.getVaultService().autoCategorizeCredentials(onlyOtherCheck.isSelected());
                navigation.closeModal();
                navigation.refreshSidebarStats();
                if (onSorted != null) {
                    onSorted.run();
                }
                if (res.updated() == 0) {
                    navigation.showToast("All matching passwords are already in their best categories", false);
                } else {
                    int catCount = res.movedPerCategory().size();
                    navigation.showToast("Auto-sorted " + res.updated() + " password"
                            + (res.updated() == 1 ? "" : "s") + " across "
                            + catCount + (catCount == 1 ? " category" : " categories"), false);
                }
            } catch (Exception ex) {
                navigation.closeModal();
                navigation.showToast("Auto-sort failed: " + ex.getMessage(), true);
            }
        });

        footer.getChildren().addAll(cancelBtn, runBtn);
        modal.getChildren().addAll(header, body, onlyOtherCheck, footer);
        navigation.showModal(modal);
    }
}
