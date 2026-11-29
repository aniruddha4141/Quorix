package com.quorix.passwordmanager.models;

import java.util.List;

/**
 * Aggregated real-time metrics displayed on the Dashboard screen.
 */
public record DashboardSummary(
        int totalAccounts,
        int favoriteCount,
        int categoryCount,
        int weakCount,
        int reusedCount,
        int reusedSiteCount,
        int healthyCount,
        int healthScore,
        String healthLabel,
        int totalAuditIssues,
        List<Credential> recentlyAccessed,
        List<Credential> recentlyAdded
) {
}
