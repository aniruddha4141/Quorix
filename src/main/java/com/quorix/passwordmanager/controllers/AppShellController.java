package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.models.AuditReport;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.navigation.AppRoute;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.services.UpdateCheckService.UpdateInfo;
import com.quorix.passwordmanager.utilities.IconFactory;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Persistent authenticated desktop shell with 260px sidebar, 64px top bar, modals, and toasts.
 */
public class AppShellController {

    @FXML private StackPane shellRoot;
    @FXML private HBox brandBox;
    @FXML private StackPane brandIconContainer;
    @FXML private Label vaultSubtitleLabel;
    @FXML private Button navDashboard;
    @FXML private Button navAllPasswords;
    @FXML private Button navFavorites;
    @FXML private Button navCategories;
    @FXML private Button navGenerator;
    @FXML private Button navAuthenticator;
    @FXML private Button navSecurityAudit;
    @FXML private Button navSettings;
    @FXML private Button navBackupRestore;
    @FXML private Label autoLockFooterLabel;

    @FXML private StackPane searchIconHolder;
    @FXML private TextField globalSearchField;
    @FXML private Button notificationsBtn;
    @FXML private Region notificationDot;
    @FXML private Button lockVaultBtn;
    @FXML private Label userInitialsLabel;
    @FXML private Label userNameLabel;

    @FXML private StackPane contentHost;
    @FXML private StackPane modalOverlay;
    @FXML private HBox toastBox;
    @FXML private StackPane toastIconHolder;
    @FXML private Label toastLabel;

    private NavigationManager navigation;
    private AppContext context;

    private Label allPasswordsBadge;
    private Label favoritesBadge;
    private Label authenticatorBadge;
    private Label auditBadge;
    private PauseTransition toastTimer;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        brandIconContainer.getChildren().setAll(IconFactory.createThemed("shield_lock", 20, "-pv-on-primary-container"));
        searchIconHolder.getChildren().setAll(IconFactory.createThemed("search", 18, "-pv-outline"));
        notificationsBtn.setGraphic(IconFactory.createThemed("notifications", 18, "-pv-text-muted"));
        lockVaultBtn.setGraphic(IconFactory.createThemed("lock", 16, "-pv-text"));
        lockVaultBtn.setGraphicTextGap(8);

        brandBox.setOnMouseClicked(e -> navigation.navigateTo(AppRoute.DASHBOARD));
        lockVaultBtn.setOnAction(e -> navigation.lockAndShowUnlock());
        notificationsBtn.setOnAction(e -> openNotificationsModal());

        globalSearchField.setOnAction(e -> navigation.triggerTopSearch(globalSearchField.getText()));
        globalSearchField.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (globalSearchField.getParent() != null) {
                globalSearchField.getParent().getStyleClass().remove("search-box-focused");
                if (Boolean.TRUE.equals(isFocused)) {
                    globalSearchField.getParent().getStyleClass().add("search-box-focused");
                }
            }
        });

        setupNavButton(navDashboard, "dashboard", "Dashboard", null, AppRoute.DASHBOARD);
        allPasswordsBadge = setupNavButton(navAllPasswords, "lock", "All Passwords", "0", AppRoute.ALL_PASSWORDS);
        favoritesBadge = setupNavButton(navFavorites, "star", "Favorites", "0", AppRoute.FAVORITES);
        setupNavButton(navCategories, "folder_open", "Categories", null, AppRoute.CATEGORIES);
        setupNavButton(navGenerator, "password", "Password Generator", null, AppRoute.PASSWORD_GENERATOR);
        authenticatorBadge = setupNavButton(navAuthenticator, "verified_user", "2FA Authenticator", "0", AppRoute.AUTHENTICATOR);
        auditBadge = setupNavButton(navSecurityAudit, "shield", "Security Audit", "0", AppRoute.SECURITY_AUDIT);
        setupNavButton(navSettings, "settings", "Settings", null, AppRoute.SETTINGS);
        setupNavButton(navBackupRestore, "backup", "Backup & Restore", null, AppRoute.BACKUP_RESTORE);

        modalOverlay.setOnMouseClicked(e -> {
            if (e.getTarget() == modalOverlay) {
                closeModal();
            }
        });

        refreshOwnerHeader();
        refreshStatusFooter();
        refreshSidebarStats();

        if (context.getSettingsService().getSettings().isCheckForUpdates()) {
            context.getUpdateCheckService().checkForUpdatesAsync().thenAccept(opt -> {
                if (opt.isPresent()) {
                    UpdateInfo info = opt.get();
                    Platform.runLater(() -> {
                        refreshSidebarStats();
                        showToast("Update available: Quorix v" + info.latestVersion()
                                + " (open Notifications to download)", false);
                    });
                }
            });
        }
    }

    private Label setupNavButton(Button btn, String iconName, String title, String initialBadge, AppRoute route) {
        HBox row = new HBox(12);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMaxWidth(Double.MAX_VALUE);

        StackPane iconWrap = new StackPane(IconFactory.createThemed(iconName, 18, "-pv-text-muted"));
        iconWrap.setUserData(iconName);
        Label textLabel = new Label(title);
        textLabel.getStyleClass().add("nav-item-label");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        row.getChildren().addAll(iconWrap, textLabel, spacer);

        Label badgeLabel = null;
        if (initialBadge != null) {
            badgeLabel = new Label(initialBadge);
            badgeLabel.getStyleClass().add("nav-badge");
            if (route == AppRoute.SECURITY_AUDIT) {
                badgeLabel.getStyleClass().add("nav-badge-warning");
            }
            row.getChildren().add(badgeLabel);
        }

        btn.setGraphic(row);
        btn.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        btn.setOnAction(e -> navigation.navigateTo(route));
        return badgeLabel;
    }

    public void setActiveRoute(AppRoute activeRoute, Parent viewRoot) {
        contentHost.setUserData(activeRoute);

        updateNavHighlight(navDashboard, activeRoute == AppRoute.DASHBOARD);
        updateNavHighlight(navAllPasswords, activeRoute == AppRoute.ALL_PASSWORDS);
        updateNavHighlight(navFavorites, activeRoute == AppRoute.FAVORITES);
        updateNavHighlight(navCategories, activeRoute == AppRoute.CATEGORIES);
        updateNavHighlight(navGenerator, activeRoute == AppRoute.PASSWORD_GENERATOR);
        updateNavHighlight(navAuthenticator, activeRoute == AppRoute.AUTHENTICATOR);
        updateNavHighlight(navSecurityAudit, activeRoute == AppRoute.SECURITY_AUDIT);
        updateNavHighlight(navSettings, activeRoute == AppRoute.SETTINGS);
        updateNavHighlight(navBackupRestore, activeRoute == AppRoute.BACKUP_RESTORE);

        viewRoot.setOpacity(0);
        contentHost.getChildren().setAll(viewRoot);
        FadeTransition fade = new FadeTransition(Duration.millis(180), viewRoot);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.play();
    }

    private void updateNavHighlight(Button btn, boolean active) {
        btn.getStyleClass().remove("nav-item-active");
        if (active) {
            btn.getStyleClass().add("nav-item-active");
        }
        if (btn.getGraphic() instanceof HBox row && !row.getChildren().isEmpty()) {
            if (row.getChildren().get(0) instanceof StackPane iconWrap && iconWrap.getUserData() instanceof String iconName) {
                iconWrap.getChildren().setAll(IconFactory.createThemed(iconName, 18, active ? "-pv-primary" : "-pv-text-muted"));
            }
            if (btn == navAllPasswords && allPasswordsBadge != null) {
                allPasswordsBadge.getStyleClass().remove("nav-badge-active");
                if (active) allPasswordsBadge.getStyleClass().add("nav-badge-active");
            } else if (btn == navFavorites && favoritesBadge != null) {
                favoritesBadge.getStyleClass().remove("nav-badge-active");
                if (active) favoritesBadge.getStyleClass().add("nav-badge-active");
            }
        }
    }

    public void refreshSidebarStats() {
        if (!context.getVaultSession().isUnlocked()) {
            return;
        }
        List<Credential> all = context.getVaultService().listAllCredentials();
        long favCount = all.stream().filter(Credential::isFavorite).count();
        AppSettings settings = context.getSettingsService().getSettings();
        AuditReport report = context.getSecurityAuditService().analyze(
                all, settings.getAuditSkippedIds(), settings.isAuditSkipAll());

        allPasswordsBadge.setText(Integer.toString(all.size()));
        favoritesBadge.setText(Long.toString(favCount));
        if (authenticatorBadge != null) {
            long linkedTotp = all.stream().filter(Credential::hasTotp).count();
            int standaloneTotp = context.getVaultService().listTotpEntries().size();
            long total2fa = linkedTotp + standaloneTotp;
            authenticatorBadge.setText(Long.toString(total2fa));
            authenticatorBadge.setVisible(total2fa > 0);
            authenticatorBadge.setManaged(total2fa > 0);
        }
        int issueCount = report.getTotalIssueCount();
        auditBadge.setText(Integer.toString(issueCount));
        auditBadge.setVisible(issueCount > 0);
        auditBadge.setManaged(issueCount > 0);
        notificationDot.setVisible(issueCount > 0
                || context.getSettingsService().getSettings().getLastBackupAt() == null
                || context.getUpdateCheckService().getAvailableUpdate().isPresent());
    }

    public void refreshStatusFooter() {
        AppSettings settings = context.getSettingsService().getSettings();
        int lockMins = settings.getAutoLockMinutes();
        String lockDesc = lockMins > 0 ? "Auto-lock " + lockMins + "m" : "Auto-lock Off";
        autoLockFooterLabel.setText("AES-256-GCM · " + lockDesc);
        vaultSubtitleLabel.setText(settings.getTheme() == com.quorix.passwordmanager.configuration.AppTheme.QUORIX_DARK
                ? "Vault v2.5.1"
                : settings.getTheme().getDisplayName());
    }

    private void refreshOwnerHeader() {
        String email = context.getVaultSession().getOwnerEmail();
        if (email == null || email.isBlank()) {
            email = "Vault Owner";
        }
        userNameLabel.setText(email);
        String local = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        String[] parts = local.split("[._\\-\\s]+");
        String initials;
        if (parts.length >= 2 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
            initials = ("" + Character.toUpperCase(parts[0].charAt(0)) + Character.toUpperCase(parts[1].charAt(0)));
        } else {
            String clean = local.replaceAll("[^A-Za-z0-9]", "");
            initials = clean.length() >= 2 ? clean.substring(0, 2).toUpperCase() : "QX";
        }
        userInitialsLabel.setText(initials);
    }

    public void focusSearch() {
        globalSearchField.requestFocus();
        globalSearchField.selectAll();
    }

    public void showModal(Node content) {
        modalOverlay.getChildren().setAll(content);
        modalOverlay.setManaged(true);
        modalOverlay.setVisible(true);
        modalOverlay.setOpacity(0);
        FadeTransition fade = new FadeTransition(Duration.millis(180), modalOverlay);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.play();
    }

    public void closeModal() {
        modalOverlay.setVisible(false);
        modalOverlay.setManaged(false);
        modalOverlay.getChildren().clear();
    }

    public void showToast(String message, boolean isError) {
        if (toastTimer != null) {
            toastTimer.stop();
        }
        toastIconHolder.getChildren().setAll(IconFactory.createThemed(
                isError ? "warning" : "check_circle",
                20,
                isError ? "-pv-error" : "-pv-success"));
        toastLabel.setText(message);
        toastBox.setManaged(true);
        toastBox.setVisible(true);
        toastBox.setOpacity(0);

        FadeTransition fadeIn = new FadeTransition(Duration.millis(180), toastBox);
        fadeIn.setFromValue(0.0);
        fadeIn.setToValue(1.0);
        fadeIn.play();

        toastTimer = new PauseTransition(Duration.seconds(3.2));
        toastTimer.setOnFinished(e -> {
            toastBox.setVisible(false);
            toastBox.setManaged(false);
        });
        toastTimer.play();
    }

    private void openNotificationsModal() {
        List<Credential> all = context.getVaultService().listAllCredentials();
        AppSettings settings = context.getSettingsService().getSettings();
        AuditReport report = context.getSecurityAuditService().analyze(
                all, settings.getAuditSkippedIds(), settings.isAuditSkipAll());

        VBox card = new VBox(16);
        card.getStyleClass().add("modal-card");
        card.setMaxWidth(460);
        card.setMaxHeight(420);

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Vault Notifications");
        title.getStyleClass().add("title-lg");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button closeBtn = new Button();
        closeBtn.getStyleClass().add("btn-ghost-icon");
        closeBtn.setGraphic(IconFactory.createThemed("close", 18, "-pv-text-muted"));
        closeBtn.setOnAction(e -> closeModal());
        header.getChildren().addAll(IconFactory.createThemed("notifications", 20, "-pv-primary"), title, spacer, closeBtn);

        VBox items = new VBox(10);
        List<HBox> alerts = new ArrayList<>();

        context.getUpdateCheckService().getAvailableUpdate().ifPresent(update ->
                alerts.add(buildAlertItem("system_update", "-pv-primary",
                        "Quorix v" + update.latestVersion() + " is available",
                        "Click to open the GitHub Release page and download the latest version.",
                        () -> {
                            closeModal();
                            openUrlInBrowser(update.releaseUrl());
                        })));

        if (report.getWeakCount() > 0) {
            alerts.add(buildAlertItem("gpp_bad", "-pv-error",
                    report.getWeakCount() + " weak password(s) detected",
                    "Review and replace weak credentials in Security Audit.",
                    () -> {
                        closeModal();
                        navigation.navigateTo(AppRoute.SECURITY_AUDIT);
                    }));
        }
        if (report.getReusedCount() > 0) {
            alerts.add(buildAlertItem("warning", "-pv-warning",
                    report.getReusedCount() + " reused password group(s)",
                    "Use unique passwords across every domain.",
                    () -> {
                        closeModal();
                        navigation.navigateTo(AppRoute.SECURITY_AUDIT);
                    }));
        }
        if (report.getDuplicateCount() > 0) {
            alerts.add(buildAlertItem("content_copy", "-pv-warning",
                    report.getDuplicateCount() + " duplicate credential(s) detected",
                    "Review duplicate entries in Security Audit.",
                    () -> {
                        closeModal();
                        navigation.navigateTo(AppRoute.SECURITY_AUDIT);
                    }));
        }
        if (settings.getLastBackupAt() == null) {
            alerts.add(buildAlertItem("backup", "-pv-secondary",
                    "No encrypted backup yet",
                    "Export a .quorixvault backup archive for offline safekeeping.",
                    () -> {
                        closeModal();
                        navigation.navigateTo(AppRoute.BACKUP_RESTORE);
                    }));
        }

        if (alerts.isEmpty()) {
            HBox ok = new HBox(10);
            ok.getStyleClass().add("surface-low-box");
            ok.setPadding(new Insets(14));
            ok.setAlignment(Pos.CENTER_LEFT);
            Label msg = new Label("All clear — zero security issues and backups are up to date.");
            msg.getStyleClass().add("body-md");
            msg.setWrapText(true);
            ok.getChildren().addAll(IconFactory.createThemed("check_circle", 20, "-pv-success"), msg);
            items.getChildren().add(ok);
        } else {
            items.getChildren().addAll(alerts);
        }

        card.getChildren().addAll(header, items);
        showModal(card);
    }

    private void openUrlInBrowser(String url) {
        try {
            if (java.awt.Desktop.isDesktopSupported()) {
                java.awt.Desktop.getDesktop().browse(java.net.URI.create(url));
                return;
            }
        } catch (Exception ignored) {
        }
        context.getClipboardService().copyText(url, false, 0);
        showToast("Release URL copied to clipboard", false);
    }

    private HBox buildAlertItem(String icon, String colorToken, String titleText, String descText, Runnable onClick) {
        HBox row = new HBox(12);
        row.getStyleClass().add("surface-low-box");
        row.setPadding(new Insets(12));
        row.setAlignment(Pos.CENTER_LEFT);
        row.setStyle("-fx-cursor: hand;");
        VBox textCol = new VBox(2);
        Label t = new Label(titleText);
        t.getStyleClass().add("title-md");
        Label d = new Label(descText);
        d.getStyleClass().add("body-sm");
        d.setWrapText(true);
        textCol.getChildren().addAll(t, d);
        row.getChildren().addAll(IconFactory.createThemed(icon, 20, colorToken), textCol);
        row.setOnMouseClicked(e -> onClick.run());
        return row;
    }
}
