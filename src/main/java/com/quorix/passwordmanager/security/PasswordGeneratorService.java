package com.quorix.passwordmanager.security;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Cryptographically secure password generator backed by {@link SecureRandom}.
 */
public class PasswordGeneratorService {

    private static final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijklmnopqrstuvwxyz";
    private static final String DIGITS = "0123456789";
    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{}|;:,.<>?";
    private static final String AMBIGUOUS = "0OIl1";

    public record Options(
            int length,
            boolean includeUppercase,
            boolean includeLowercase,
            boolean includeNumbers,
            boolean includeSymbols,
            boolean excludeAmbiguous
    ) {
        public static Options defaults() {
            return new Options(20, true, true, true, true, true);
        }
    }

    private final SecureRandom secureRandom;

    public PasswordGeneratorService() {
        this.secureRandom = new SecureRandom();
    }

    public String generate(Options options) {
        if (options == null) {
            options = Options.defaults();
        }
        int length = Math.max(8, Math.min(128, options.length()));

        List<String> activeSets = new ArrayList<>();
        if (options.includeUppercase()) {
            activeSets.add(filterAmbiguous(UPPER, options.excludeAmbiguous()));
        }
        if (options.includeLowercase()) {
            activeSets.add(filterAmbiguous(LOWER, options.excludeAmbiguous()));
        }
        if (options.includeNumbers()) {
            activeSets.add(filterAmbiguous(DIGITS, options.excludeAmbiguous()));
        }
        if (options.includeSymbols()) {
            activeSets.add(SYMBOLS);
        }

        if (activeSets.isEmpty()) {
            throw new IllegalArgumentException("At least one character set must be selected.");
        }

        StringBuilder pool = new StringBuilder();
        char[] result = new char[length];
        try {
            int index = 0;

            // Guarantee at least one character from each enabled class
            for (String set : activeSets) {
                pool.append(set);
                if (index < length) {
                    result[index++] = set.charAt(secureRandom.nextInt(set.length()));
                }
            }

            String combinedPool = pool.toString();
            while (index < length) {
                result[index++] = combinedPool.charAt(secureRandom.nextInt(combinedPool.length()));
            }

            // Unbiased Fisher-Yates shuffle
            for (int i = result.length - 1; i > 0; i--) {
                int j = secureRandom.nextInt(i + 1);
                char tmp = result[i];
                result[i] = result[j];
                result[j] = tmp;
            }

            return new String(result);
        } finally {
            Arrays.fill(result, '\0');
        }
    }

    public double calculatePoolEntropyBits(Options options) {
        if (options == null) {
            options = Options.defaults();
        }
        int length = Math.max(8, Math.min(128, options.length()));
        int poolSize = 0;
        if (options.includeUppercase()) {
            poolSize += filterAmbiguous(UPPER, options.excludeAmbiguous()).length();
        }
        if (options.includeLowercase()) {
            poolSize += filterAmbiguous(LOWER, options.excludeAmbiguous()).length();
        }
        if (options.includeNumbers()) {
            poolSize += filterAmbiguous(DIGITS, options.excludeAmbiguous()).length();
        }
        if (options.includeSymbols()) {
            poolSize += SYMBOLS.length();
        }
        if (poolSize <= 1) {
            return 0.0;
        }
        double bits = length * (Math.log(poolSize) / Math.log(2));
        return Math.round(bits * 10.0) / 10.0;
    }

    private static String filterAmbiguous(String chars, boolean exclude) {
        if (!exclude) {
            return chars;
        }
        StringBuilder filtered = new StringBuilder(chars.length());
        for (int i = 0; i < chars.length(); i++) {
            char c = chars.charAt(i);
            if (AMBIGUOUS.indexOf(c) < 0) {
                filtered.append(c);
            }
        }
        return filtered.toString();
    }
}
