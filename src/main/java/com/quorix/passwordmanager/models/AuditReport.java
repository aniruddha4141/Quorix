package com.quorix.passwordmanager.models;

import java.util.List;

/**
 * Local security audit results computed over decrypted vault credentials.
 */
public class AuditReport {

    public enum IssueType {
        WEAK("Weak"),
        REUSED("Reused"),
        DUPLICATE("Duplicate");

        private final String badgeLabel;

        IssueType(String badgeLabel) {
            this.badgeLabel = badgeLabel;
        }

        public String getBadgeLabel() {
            return badgeLabel;
        }
    }

    public record AuditIssue(
            IssueType type,
            Credential credential,
            String detailMessage
    ) {
    }

    private final int totalCredentials;
    private final int weakCount;
    private final int reusedCount;
    private final int reusedSiteCount;
    private final int duplicateCount;
    private final int healthyCount;
    private final int healthScore;
    private final String healthLabel;
    private final List<AuditIssue> issues;

    public AuditReport(int totalCredentials, int weakCount, int reusedCount, int reusedSiteCount,
                       int duplicateCount, int healthyCount, int healthScore, String healthLabel,
                       List<AuditIssue> issues) {
        this.totalCredentials = totalCredentials;
        this.weakCount = weakCount;
        this.reusedCount = reusedCount;
        this.reusedSiteCount = reusedSiteCount;
        this.duplicateCount = duplicateCount;
        this.healthyCount = healthyCount;
        this.healthScore = healthScore;
        this.healthLabel = healthLabel;
        this.issues = issues;
    }

    public int getTotalCredentials() {
        return totalCredentials;
    }

    public int getWeakCount() {
        return weakCount;
    }

    public int getReusedCount() {
        return reusedCount;
    }

    public int getReusedSiteCount() {
        return reusedSiteCount;
    }

    public int getDuplicateCount() {
        return duplicateCount;
    }

    public int getHealthyCount() {
        return healthyCount;
    }

    public int getHealthScore() {
        return healthScore;
    }

    public String getHealthLabel() {
        return healthLabel;
    }

    public List<AuditIssue> getIssues() {
        return issues;
    }

    public int getTotalIssueCount() {
        return issues.size();
    }
}
