package com.quorix.passwordmanager.controllers;

import com.quorix.passwordmanager.configuration.AppContext;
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
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Local cryptographic security audit view matching security_audit/code.html.
 */
public class SecurityAuditController {

    @FXML private Label subtitleLabel;
    @FXML private Button rescanBtn;
    @FXML private StackPane weakIconHolder;
    @FXML private StackPane reusedIconHolder;
    @FXML private StackPane dupIconHolder;
    @FXML private Label weakCountLabel;
    @FXML private Label reusedCountLabel;
    @FXML private Label dupCountLabel;
    @FXML private Label scorePillLabel;
    @FXML private Label issuesCountLabel;
    @FXML private VBox issuesListBox;

    private NavigationManager navigation;
    private AppContext context;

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

        runAuditAndRender();
    }

    private void runAuditAndRender() {
        List<Credential> all = context.getVaultService().listAllCredentials();
        AuditReport report = context.getSecurityAuditService().analyze(all);

        subtitleLabel.setText("Local cryptographic analysis of your " + report.getTotalCredentials() + " stored credentials.");
        weakCountLabel.setText(Integer.toString(report.getWeakCount()));
        reusedCountLabel.setText(Integer.toString(report.getReusedCount()));
        dupCountLabel.setText(Integer.toString(report.getDuplicateCount()));

        scorePillLabel.setText("Score: " + report.getHealthScore() + " / 100 Â· " + report.getHealthLabel());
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
            Label t = new Label("All credentials pass local security checks");
            t.getStyleClass().add("title-md");
            Label sub = new Label(report.getTotalCredentials() == 0
                    ? "Add credentials to begin auditing password strength and reuse."
                    : "No weak, reused, or duplicate passwords were found in your vault.");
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
            StackPane avatar = UiComponents.createSiteAvatar(c.getInitials(), c.getId(), false);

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
            Button fixBtn = new Button(btnText);
            fixBtn.getStyleClass().add("btn-primary");
            fixBtn.setOnAction(e -> {
                if (issue.type() == IssueType.DUPLICATE) {
                    navigation.openPasswordDetails(c.getId());
                } else {
                    navigation.openEditPassword(c.getId());
                }
            });

            row.getChildren().addAll(avatar, info, fixBtn);
            issuesListBox.getChildren().add(row);
        }
    }
}
