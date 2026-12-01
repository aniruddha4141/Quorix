package com.quorix.passwordmanager.services;

import com.quorix.passwordmanager.models.AuditReport;
import com.quorix.passwordmanager.models.AuditReport.AuditIssue;
import com.quorix.passwordmanager.models.AuditReport.IssueType;
import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.models.DashboardSummary;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Performs 100% local security posture analysis across decrypted vault credentials.
 */
public class SecurityAuditService {

    public AuditReport analyze(List<Credential> credentials) {
        return analyze(credentials, Set.of(), false);
    }

    public AuditReport analyze(List<Credential> credentials, Set<Long> skippedCredentialIds, boolean skipAll) {
        if (credentials == null || credentials.isEmpty()) {
            return new AuditReport(0, 0, 0, 0, 0, 0, 100, "Excellent", List.of());
        }
        if (skipAll) {
            int total = credentials.size();
            return new AuditReport(total, 0, 0, 0, 0, total, 100, "Excellent", List.of());
        }

        Set<Long> skipped = skippedCredentialIds != null ? skippedCredentialIds : Set.of();
        List<Credential> activeCredentials = credentials.stream()
                .filter(c -> !skipped.contains(c.getId()))
                .toList();
        if (activeCredentials.isEmpty()) {
            int total = credentials.size();
            return new AuditReport(total, 0, 0, 0, 0, total, 100, "Excellent", List.of());
        }

        Map<String, List<Credential>> byPassword = new HashMap<>();
        Map<String, List<Credential>> bySiteAndUser = new HashMap<>();

        for (Credential c : activeCredentials) {
            String pw = c.getPassword() == null ? "" : c.getPassword();
            byPassword.computeIfAbsent(pw, k -> new ArrayList<>()).add(c);

            String domain = c.getDisplayDomain().toLowerCase(Locale.ROOT);
            if (domain.isEmpty() && c.getWebsiteName() != null) {
                domain = c.getWebsiteName().trim().toLowerCase(Locale.ROOT);
            }
            String user = c.getUsername() == null ? "" : c.getUsername().trim().toLowerCase(Locale.ROOT);
            String pairKey = domain + "|" + user;
            bySiteAndUser.computeIfAbsent(pairKey, k -> new ArrayList<>()).add(c);
        }

        List<AuditIssue> issues = new ArrayList<>();
        Set<Long> weakIds = new HashSet<>();
        Set<Long> reusedIds = new HashSet<>();
        Set<Long> duplicateIds = new HashSet<>();

        // 1. Weak passwords
        for (Credential c : activeCredentials) {
            PasswordStrengthAnalyzer.Assessment assessment = PasswordStrengthAnalyzer.analyze(c.getPassword());
            if (assessment.isWeak()) {
                weakIds.add(c.getId());
                String reason = assessment.issues().isEmpty()
                        ? "Low password entropy"
                        : String.join(" · ", assessment.issues());
                issues.add(new AuditIssue(IssueType.WEAK, c,
                        displayUser(c) + " · " + reason));
            }
        }

        // 2. Reused passwords
        int reusedGroups = 0;
        for (Map.Entry<String, List<Credential>> entry : byPassword.entrySet()) {
            List<Credential> group = entry.getValue();
            if (group.size() > 1 && !entry.getKey().isEmpty()) {
                reusedGroups++;
                for (Credential c : group) {
                    reusedIds.add(c.getId());
                    List<String> others = group.stream()
                            .filter(other -> other.getId() != c.getId())
                            .map(Credential::getWebsiteName)
                            .limit(2)
                            .toList();
                    String sharedWith = others.isEmpty() ? "another account" : String.join(", ", others);
                    issues.add(new AuditIssue(IssueType.REUSED, c,
                            displayUser(c) + " · Shares password with " + sharedWith));
                }
            }
        }

        // 3. Duplicate credentials (identical domain/site + username)
        int duplicateGroups = 0;
        for (List<Credential> group : bySiteAndUser.values()) {
            if (group.size() > 1) {
                duplicateGroups++;
                for (int i = 1; i < group.size(); i++) {
                    Credential c = group.get(i);
                    duplicateIds.add(c.getId());
                    issues.add(new AuditIssue(IssueType.DUPLICATE, c,
                            displayUser(c) + " · Duplicate domain & username entry"));
                }
            }
        }

        Set<Long> flaggedIds = new HashSet<>();
        flaggedIds.addAll(weakIds);
        flaggedIds.addAll(reusedIds);
        flaggedIds.addAll(duplicateIds);

        int total = credentials.size();
        int activeCount = activeCredentials.size();
        int healthy = Math.max(0, activeCount - flaggedIds.size());
        int score = computeHealthScore(activeCount, weakIds.size(), reusedIds.size(), duplicateIds.size());
        String healthLabel = resolveHealthLabel(score);

        return new AuditReport(
                total,
                weakIds.size(),
                reusedGroups,
                reusedIds.size(),
                duplicateGroups,
                healthy,
                score,
                healthLabel,
                issues
        );
    }

    public DashboardSummary buildDashboardSummary(List<Credential> credentials, List<Category> categories) {
        return buildDashboardSummary(credentials, categories, Set.of(), false);
    }

    public DashboardSummary buildDashboardSummary(List<Credential> credentials, List<Category> categories,
                                                  Set<Long> skippedCredentialIds, boolean skipAll) {
        List<Credential> safeCredentials = credentials != null ? credentials : List.of();
        List<Category> safeCategories = categories != null ? categories : List.of();

        AuditReport audit = analyze(safeCredentials, skippedCredentialIds, skipAll);
        int favorites = (int) safeCredentials.stream().filter(Credential::isFavorite).count();

        List<Credential> recentlyAccessed = safeCredentials.stream()
                .filter(c -> c.getLastAccessedAt() != null)
                .sorted(Comparator.comparing(Credential::getLastAccessedAt).reversed())
                .limit(4)
                .collect(Collectors.toCollection(ArrayList::new));

        if (recentlyAccessed.isEmpty()) {
            recentlyAccessed = safeCredentials.stream()
                    .sorted(Comparator.comparing(Credential::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                    .limit(4)
                    .toList();
        }

        List<Credential> recentlyAdded = safeCredentials.stream()
                .sorted(Comparator.comparing(Credential::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(4)
                .toList();

        return new DashboardSummary(
                safeCredentials.size(),
                favorites,
                safeCategories.size(),
                audit.getWeakCount(),
                audit.getReusedCount(),
                audit.getReusedSiteCount(),
                audit.getHealthyCount(),
                audit.getHealthScore(),
                audit.getHealthLabel(),
                audit.getTotalIssueCount(),
                recentlyAccessed,
                recentlyAdded
        );
    }

    private static int computeHealthScore(int total, int weakCount, int reusedSites, int duplicates) {
        if (total == 0) {
            return 100;
        }
        double penalty = (weakCount * 15.0 + reusedSites * 8.0 + duplicates * 5.0) / total * (100.0 / 15.0);
        // Scale proportionally so a single weak item in a large vault reduces score sensibly
        double ratioPenalty = ((weakCount * 1.0) + (reusedSites * 0.7) + (duplicates * 0.4)) / total * 100.0;
        int rawScore = (int) Math.round(100.0 - Math.min(95.0, Math.max(ratioPenalty, penalty * 0.35)));
        return Math.max(5, Math.min(100, rawScore));
    }

    private static String resolveHealthLabel(int score) {
        if (score >= 90) return "Excellent";
        if (score >= 75) return "Good";
        if (score >= 50) return "Fair";
        return "Needs Attention";
    }

    private static String displayUser(Credential c) {
        return (c.getUsername() == null || c.getUsername().isBlank()) ? "(no username)" : c.getUsername();
    }
}
