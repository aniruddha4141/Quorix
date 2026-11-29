package com.quorix.passwordmanager.security;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Evaluates password entropy and strength locally without network access.
 */
public final class PasswordStrengthAnalyzer {

    public enum StrengthTier {
        WEAK("Weak", 1),
        FAIR("Fair", 2),
        GOOD("Good", 3),
        STRONG("Strong", 4);

        private final String label;
        private final int segments;

        StrengthTier(String label, int segments) {
            this.label = label;
            this.segments = segments;
        }

        public String getLabel() {
            return label;
        }

        public int getSegments() {
            return segments;
        }
    }

    public record Assessment(
            StrengthTier tier,
            double entropyBits,
            int scorePercent,
            List<String> issues
    ) {
        public boolean isWeak() {
            return tier == StrengthTier.WEAK || tier == StrengthTier.FAIR && scorePercent < 45;
        }
    }

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "password", "password123", "123456", "12345678", "123456789", "qwerty",
            "abc123", "letmein", "welcome", "admin", "iloveyou", "monkey", "dragon",
            "passw0rd", "qwerty123", "111111", "000000", "changeme", "default"
    );

    private PasswordStrengthAnalyzer() {
    }

    public static Assessment analyze(String password) {
        if (password == null || password.isEmpty()) {
            return new Assessment(StrengthTier.WEAK, 0.0, 0, List.of("Password is empty"));
        }

        boolean hasLower = false;
        boolean hasUpper = false;
        boolean hasDigit = false;
        boolean hasSymbol = false;

        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (Character.isLowerCase(c)) {
                hasLower = true;
            } else if (Character.isUpperCase(c)) {
                hasUpper = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            } else {
                hasSymbol = true;
            }
        }

        int charsetSize = 0;
        if (hasLower) charsetSize += 26;
        if (hasUpper) charsetSize += 26;
        if (hasDigit) charsetSize += 10;
        if (hasSymbol) charsetSize += 32;
        if (charsetSize == 0) charsetSize = 26;

        double entropy = password.length() * (Math.log(charsetSize) / Math.log(2));
        List<String> issues = new ArrayList<>();

        String lower = password.toLowerCase(Locale.ROOT);
        boolean isCommon = COMMON_PASSWORDS.contains(lower);
        if (isCommon) {
            issues.add("Matches a commonly breached password");
            entropy = Math.min(entropy, 20.0);
        }

        if (password.length() < 8) {
            issues.add("Only " + password.length() + " characters (fewer than 8)");
        } else if (password.length() < 12) {
            issues.add("Short length (" + password.length() + " chars; recommend 12+)");
        }

        int varietyCount = (hasLower ? 1 : 0) + (hasUpper ? 1 : 0) + (hasDigit ? 1 : 0) + (hasSymbol ? 1 : 0);
        if (!hasUpper && !hasSymbol) {
            issues.add("Missing uppercase letters and symbols");
        } else if (!hasSymbol && password.length() < 14) {
            issues.add("No special symbols");
        } else if (varietyCount <= 2 && password.length() < 16) {
            issues.add("Limited character variety");
        }

        if (hasRepeatedRun(password)) {
            issues.add("Contains repeated character sequence");
            entropy = Math.max(0, entropy - 12);
        }

        StrengthTier tier;
        int score;
        if (isCommon || password.length() < 8 || entropy < 36) {
            tier = StrengthTier.WEAK;
            score = (int) Math.min(34, Math.round(entropy));
        } else if (entropy < 55 || password.length() < 10 || varietyCount < 2) {
            tier = StrengthTier.FAIR;
            score = (int) Math.min(59, Math.max(35, Math.round(entropy * 0.95)));
        } else if (entropy < 75 || password.length() < 12) {
            tier = StrengthTier.GOOD;
            score = (int) Math.min(82, Math.max(60, Math.round(entropy)));
        } else {
            tier = StrengthTier.STRONG;
            score = (int) Math.min(100, Math.max(84, Math.round((entropy / 110.0) * 100.0)));
        }

        return new Assessment(tier, Math.round(entropy * 10.0) / 10.0, score, issues);
    }

    private static boolean hasRepeatedRun(String password) {
        int run = 1;
        for (int i = 1; i < password.length(); i++) {
            if (password.charAt(i) == password.charAt(i - 1)) {
                run++;
                if (run >= 4) {
                    return true;
                }
            } else {
                run = 1;
            }
        }
        return false;
    }
}
