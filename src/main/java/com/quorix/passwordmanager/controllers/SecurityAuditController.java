package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.models.AuditReport;
import com.quorix.passwordmanager.models.AuditReport.AuditIssue;
import com.quorix.passwordmanager.models.AuditReport.IssueType;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.navigation.NavigationManager;
import com.quorix.passwordmanager.utilities.IconFactory;
import com.quorix.passwordmanager.utilities.UiComponents;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Local cryptographic security audit view matching security_audit/code.html.
 */
public class SecurityAuditController {

    @FXML private Label subtitleLabel;
    @FXML private Button skipSelectedBtn;
    @FXML private Button skipAllBtn;
    @FXML private Button rescanBtn;
    @FXML private StackPane weakIconHolder;
    @FXML private StackPane reusedIconHolder;
    @FXML private StackPane dupIconHolder;
    @FXML private Label weakCountLabel;
    @FXML private Label reusedCountLabel;
    @FXML private Label dupCountLabel;
    @FXML private Label scorePillLabel;
    @FXML private Button restoreSkippedBtn;
    @FXML private Label issuesCountLabel;
    @FXML private VBox issuesListBox;

    private NavigationManager navigation;
    private AppContext context;
    private final Set<Long> selectedCredentialIds = new HashSet<>();
    private final Map<Long, List<CheckBox>> checkBoxesByCredentialId = new HashMap<>();
    private boolean syncingSelection;

    public void init(NavigationManager navigation, AppContext context) {
        this.navigation = navigation;
        this.context = context;

        weakIconHolder.getChildren().setAll(IconFactory.createThemed("gpp_bad", 20, "-pv-error"));
        reusedIconHolder.getChildren().setAll(IconFactory.createThemed("warning", 20, "-pv-warning"));
        dupIconHolder.getChildren().setAll(IconFactory.createThemed("content_copy", 20, "-pv-secondary"));

        rescanBtn.setGraphic(IconFactory.createThemed("refresh", 16, "-pv-on-primary-container"));
        rescanBtn.setGraphicTextGap(8);
        rescanBtn.setOnAction(e -> {
            runAuditAndRender();
            navigation.refreshSidebarStats();
            navigation.showToast("Security audit scan completed", false);
        });

        skipSelectedBtn.setOnAction(e -> skipSelectedCredentials());
        skipAllBtn.setOnAction(e -> toggleSkipAll());
        restoreSkippedBtn.setOnAction(e -> restoreAllSkipped());

        runAuditAndRender();
    }

    private void runAuditAndRender() {
        selectedCredentialIds.clear();
        checkBoxesByCredentialId.clear();
        updateSkipSelectedButton();

        List<Credential> all = context.getVaultService().listAllCredentials();
        AppSettings settings = context.getSettingsService().getSettings();
        boolean skipAll = settings.isAuditSkipAll();
        Set<Long> skippedIds = settings.getAuditSkippedIds();

        AuditReport report = context.getSecurityAuditService().analyze(all, skippedIds, skipAll);

        skipAllBtn.setText(skipAll ? "Restore Audit Alerts" : "Skip All");
        skipSelectedBtn.setVisible(!skipAll);
        skipSelectedBtn.setManaged(!skipAll);

        int skippedCount = skippedIds.size();
        boolean showRestore = !skipAll && skippedCount > 0;
        restoreSkippedBtn.setVisible(showRestore);
        restoreSkippedBtn.setManaged(showRestore);
        if (showRestore) {
            restoreSkippedBtn.setText("Restore " + skippedCount + " Skipped");
        }

        subtitleLabel.setText("Local cryptographic analysis of your " + report.getTotalCredentials() + " stored credentials.");
        weakCountLabel.setText(Integer.toString(report.getWeakCount()));
        reusedCountLabel.setText(Integer.toString(report.getReusedCount()));
        dupCountLabel.setText(Integer.toString(report.getDuplicateCount()));

        scorePillLabel.setText("Score: " + report.getHealthScore() + " / 100 · " + report.getHealthLabel());
        scorePillLabel.getStyleClass().removeAll("badge-success", "badge-warning", "badge-error");
        if (report.getHealthScore() >= 75) {
            scorePillLabel.getStyleClass().add("badge-success");
        } else if (report.getHealthScore() >= 50) {
            scorePillLabel.getStyleClass().add("badge-warning");
        } else {
            scorePillLabel.getStyleClass().add("badge-error");
        }

        int totalIssues = report.getTotalIssueCount();
        issuesCountLabel.setText(totalIssues + " issue" + (totalIssues == 1 ? "" : "s") + " found");

        issuesListBox.getChildren().clear();
        if (report.getIssues().isEmpty()) {
            HBox ok = new HBox(12);
            ok.setAlignment(Pos.CENTER_LEFT);
            ok.setPadding(new Insets(28, 24, 28, 24));
            VBox msgBox = new VBox(3);
            Label t = new Label(skipAll
                    ? "All security audit alerts are skipped"
                    : "All credentials pass local security checks");
            t.getStyleClass().add("title-md");
            Label sub = new Label(skipAll
                    ? "Click \"Restore Audit Alerts\" above if you want to re-enable weak, reused, and duplicate alerts."
                    : (report.getTotalCredentials() == 0
                    ? "Add credentials to begin auditing password strength and reuse."
                    : "No active weak, reused, or duplicate alerts in your vault."));
            sub.getStyleClass().add("body-sm");
            msgBox.getChildren().addAll(t, sub);
            ok.getChildren().addAll(IconFactory.createThemed("verified_user", 24, "-pv-success"), msgBox);
            issuesListBox.getChildren().add(ok);
            return;
        }

        List<AuditIssue> issues = report.getIssues();
        for (int i = 0; i < issues.size(); i++) {
            AuditIssue issue = issues.get(i);
            HBox row = new HBox(16);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(18, 24, 18, 24));
            if (i < issues.size() - 1) {
                row.setStyle("-fx-border-color: transparent transparent -pv-outline-variant transparent; -fx-border-width: 0 0 1 0;");
            }

            Credential c = issue.credential();
            long credId = c.getId();
            CheckBox selectBox = new CheckBox();
            selectBox.getStyleClass().add("pv-check");
            selectBox.setSelected(selectedCredentialIds.contains(credId));
            checkBoxesByCredentialId.computeIfAbsent(credId, k -> new ArrayList<>()).add(selectBox);
            selectBox.selectedProperty().addListener((obs, oldV, newV) -> {
                if (syncingSelection) {
                    return;
                }
                boolean selected = Boolean.TRUE.equals(newV);
                if (selected) {
                    selectedCredentialIds.add(credId);
                } else {
                    selectedCredentialIds.remove(credId);
                }
                syncingSelection = true;
                try {
                    for (CheckBox sibling : checkBoxesByCredentialId.getOrDefault(credId, List.of())) {
                        if (sibling != selectBox && sibling.isSelected() != selected) {
                            sibling.setSelected(selected);
                        }
                    }
                } finally {
                    syncingSelection = false;
                }
                updateSkipSelectedButton();
            });

            StackPane avatar = UiComponents.createSiteAvatar(
                    c.getInitials(), c.getId(), false,
                    c.getWebsiteUrl().isBlank() ? c.getWebsiteName() : c.getWebsiteUrl());

            VBox info = new VBox(4);
            HBox.setHgrow(info, Priority.ALWAYS);
            HBox topLine = new HBox(8);
            topLine.setAlignment(Pos.CENTER_LEFT);
            Label site = new Label(c.getWebsiteName());
            site.getStyleClass().add("title-md");
            String badgeClass = switch (issue.type()) {
                case WEAK -> "badge-error";
                case REUSED -> "badge-warning";
                case DUPLICATE -> "pill-badge";
            };
            Label badge = new Label(issue.type().getBadgeLabel());
            badge.getStyleClass().add(badgeClass);
            topLine.getChildren().addAll(site, badge);

            Label detail = new Label(issue.detailMessage());
            detail.getStyleClass().add("body-sm");
            detail.setWrapText(true);
            info.getChildren().addAll(topLine, detail);

            String btnText = switch (issue.type()) {
                case WEAK -> "Fix Password";
                case REUSED -> "Replace Password";
                case DUPLICATE -> "Review Entry";
            };
            Button skipOneBtn = new Button("Skip");
            skipOneBtn.getStyleClass().add("btn-secondary");
            skipOneBtn.setMinWidth(Region.USE_PREF_SIZE);
            skipOneBtn.setOnAction(e -> skipCredentialIds(Set.of(c.getId()), "Skipped audit alert for " + c.getWebsiteName()));

            Button fixBtn = new Button(btnText);
            fixBtn.getStyleClass().add("btn-primary");
            fixBtn.setMinWidth(Region.USE_PREF_SIZE);
            fixBtn.setOnAction(e -> {
                if (issue.type() == IssueType.DUPLICATE) {
                    navigation.openPasswordDetails(c.getId());
                } else {
                    navigation.openEditPassword(c.getId());
                }
            });

            row.getChildren().addAll(selectBox, avatar, info, skipOneBtn, fixBtn);
            issuesListBox.getChildren().add(row);
        }
    }

    private void updateSkipSelectedButton() {
        int count = selectedCredentialIds.size();
        skipSelectedBtn.setText("Skip Selected (" + count + ")");
        skipSelectedBtn.setDisable(count == 0);
    }

    private void skipSelectedCredentials() {
        if (selectedCredentialIds.isEmpty()) {
            return;
        }
        int count = selectedCredentialIds.size();
        skipCredentialIds(new HashSet<>(selectedCredentialIds),
                "Skipped audit alerts for " + count + " selected password" + (count == 1 ? "" : "s"));
    }

    private void skipCredentialIds(Set<Long> idsToSkip, String toastMsg) {
        AppSettings settings = context.getSettingsService().getSettings();
        Set<Long> updated = new HashSet<>(settings.getAuditSkippedIds());
        updated.addAll(idsToSkip);
        settings.setAuditSkippedIds(updated);
        context.getSettingsService().save(settings);
        runAuditAndRender();
        navigation.refreshSidebarStats();
        navigation.showToast(toastMsg, false);
    }

    private void toggleSkipAll() {
        AppSettings settings = context.getSettingsService().getSettings();
        boolean next = !settings.isAuditSkipAll();
        settings.setAuditSkipAll(next);
        if (!next) {
            settings.setAuditSkippedIds(new HashSet<>());
        }
        context.getSettingsService().save(settings);
        runAuditAndRender();
        navigation.refreshSidebarStats();
        navigation.showToast(next ? "All security audit alerts skipped" : "Security audit alerts restored", false);
    }

    private void restoreAllSkipped() {
        AppSettings settings = context.getSettingsService().getSettings();
        settings.setAuditSkipAll(false);
        settings.setAuditSkippedIds(new HashSet<>());
        context.getSettingsService().save(settings);
        runAuditAndRender();
        navigation.refreshSidebarStats();
        navigation.showToast("All skipped passwords restored to audit", false);
    }
}
