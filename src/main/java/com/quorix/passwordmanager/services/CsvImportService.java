package com.quorix.passwordmanager.services;

import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.security.TotpService;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses and imports plaintext CSV password exports from Chrome, Edge, Firefox, and Bitwarden
 * into the encrypted Quorix vault.
 */
public class CsvImportService {

    public record ImportedEntry(
            String websiteName,
            String websiteUrl,
            String username,
            String password,
            String notes,
            String categoryName,
            boolean favorite,
            String totpSecret
    ) {
    }

    public record CsvImportPreview(String detectedFormat, List<ImportedEntry> entries, int skippedEmptyRows) {
    }

    public record ImportResult(int importedCount, int skippedDuplicates) {
    }

    private final VaultService vaultService;

    public CsvImportService(VaultService vaultService) {
        this.vaultService = vaultService;
    }

    public CsvImportPreview parseCsv(Path csvFile) {
        if (csvFile == null || !Files.exists(csvFile)) {
            throw new IllegalArgumentException("Selected CSV file does not exist.");
        }
        String content;
        try {
            content = Files.readString(csvFile, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read CSV file: " + e.getMessage(), e);
        }
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }

        List<List<String>> rows = parseCsvRows(content);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("CSV file is empty.");
        }

        List<String> headers = rows.get(0);
        Map<String, Integer> col = new HashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            col.put(headers.get(i).trim().toLowerCase(Locale.ROOT), i);
        }

        String format = detectFormat(col);
        List<ImportedEntry> entries = new ArrayList<>();
        int skipped = 0;

        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            if (row.stream().allMatch(String::isBlank)) {
                continue;
            }

            ImportedEntry entry = switch (format) {
                case "Bitwarden CSV" -> parseBitwardenRow(row, col);
                case "Firefox CSV" -> parseFirefoxRow(row, col);
                default -> parseBrowserRow(row, col);
            };

            if (entry == null) {
                skipped++;
            } else {
                entries.add(entry);
            }
        }

        if (entries.isEmpty()) {
            throw new IllegalArgumentException("No valid login credentials found in the selected CSV file.");
        }

        return new CsvImportPreview(format, entries, skipped);
    }

    public ImportResult importPreview(CsvImportPreview preview, boolean skipDuplicates) {
        List<Category> categories = vaultService.listCategories();
        Map<String, Long> categoryByName = new HashMap<>();
        for (Category c : categories) {
            categoryByName.put(c.getName().trim().toLowerCase(Locale.ROOT), c.getId());
        }
        long fallbackCatId;
        if (categoryByName.containsKey("other")) {
            fallbackCatId = categoryByName.get("other");
        } else if (!categories.isEmpty()) {
            fallbackCatId = categories.get(0).getId();
        } else {
            Category createdOther = vaultService.createCategory("Other", "Imported from CSV", "folder");
            fallbackCatId = createdOther.getId();
            categoryByName.put("other", fallbackCatId);
        }

        java.util.Set<String> seenKeys = new java.util.HashSet<>();
        if (skipDuplicates) {
            for (Credential c : vaultService.listAllCredentials()) {
                seenKeys.add(dedupKey(c.getWebsiteName(), c.getUsername(), c.getPassword()));
            }
        }
        int imported = 0;
        int duplicates = 0;

        for (ImportedEntry entry : preview.entries()) {
            String dk = dedupKey(entry.websiteName(), entry.username(), entry.password());
            if (skipDuplicates && !seenKeys.add(dk)) {
                duplicates++;
                continue;
            }

            long catId = fallbackCatId;
            if (entry.categoryName() != null && !entry.categoryName().isBlank()) {
                String key = entry.categoryName().trim().toLowerCase(Locale.ROOT);
                Long mapped = categoryByName.get(key);
                if (mapped == null) {
                    Category createdCat = vaultService.createCategory(
                            entry.categoryName().trim(),
                            "Imported from CSV",
                            "folder"
                    );
                    mapped = createdCat.getId();
                    categoryByName.put(key, mapped);
                }
                catId = mapped;
            }

            String safeTotp = "";
            if (entry.totpSecret() != null && !entry.totpSecret().isBlank() && TotpService.isValid(entry.totpSecret())) {
                safeTotp = entry.totpSecret();
            }

            vaultService.addCredential(
                    entry.websiteName(),
                    entry.websiteUrl(),
                    entry.username(),
                    entry.password(),
                    catId,
                    entry.favorite(),
                    entry.notes(),
                    safeTotp
            );
            imported++;
        }

        return new ImportResult(imported, duplicates);
    }

    private static String detectFormat(Map<String, Integer> col) {
        if (col.containsKey("login_username") || col.containsKey("login_password")) {
            return "Bitwarden CSV";
        }
        if (col.containsKey("httprealm") || col.containsKey("formactionorigin")) {
            return "Firefox CSV";
        }
        if (col.containsKey("grouping") && col.containsKey("extra")) {
            return "LastPass CSV";
        }
        if (col.containsKey("otpauth") && col.containsKey("title")) {
            return col.containsKey("archived") || col.containsKey("tags")
                    ? "1Password CSV"
                    : "Apple Passwords CSV";
        }
        if (col.containsKey("vault") && col.containsKey("totp")) {
            return "Proton Pass CSV";
        }
        if (col.containsKey("otpsecret") || col.containsKey("username2")) {
            return "Dashlane CSV";
        }
        if (col.containsKey("group") && col.containsKey("title")) {
            return "KeePassXC CSV";
        }
        if ((col.containsKey("url") || col.containsKey("origin") || col.containsKey("website"))
                && (col.containsKey("username") || col.containsKey("email"))
                && col.containsKey("password")) {
            return "Google Passwords / Browser CSV";
        }
        throw new IllegalArgumentException(
                "Unrecognized CSV columns. Supported exports: Google Passwords, Chrome, Edge, Firefox, Bitwarden, 1Password, LastPass, Dashlane, Proton Pass, Apple Passwords, and KeePassXC.");
    }

    private static ImportedEntry parseBitwardenRow(List<String> row, Map<String, Integer> col) {
        String type = get(row, col, "type");
        if (!type.isEmpty() && !"login".equalsIgnoreCase(type)) {
            return null;
        }
        String url = get(row, col, "login_uri");
        String name = get(row, col, "name");
        String username = get(row, col, "login_username");
        String password = get(row, col, "login_password");
        if (password.isEmpty()) {
            return null;
        }
        if (name.isEmpty()) {
            name = deriveSiteName(url);
        }
        String notes = get(row, col, "notes");
        String folder = get(row, col, "folder");
        boolean fav = "1".equals(get(row, col, "favorite")) || "true".equalsIgnoreCase(get(row, col, "favorite"));
        String totp = get(row, col, "login_totp");
        return new ImportedEntry(name, url, username, password, notes, folder, fav, totp);
    }

    private static ImportedEntry parseFirefoxRow(List<String> row, Map<String, Integer> col) {
        String url = get(row, col, "url");
        String username = get(row, col, "username");
        String password = get(row, col, "password");
        if (password.isEmpty()) {
            return null;
        }
        String name = deriveSiteName(url);
        String autoCategory = CategoryAutoClassifier.classify(name, url);
        return new ImportedEntry(name, url, username, password, "", autoCategory, false, "");
    }

    private static ImportedEntry parseBrowserRow(List<String> row, Map<String, Integer> col) {
        String url = getFirst(row, col, "url", "origin", "website");
        String name = getFirst(row, col, "name", "title");
        String username = getFirst(row, col, "username", "email");
        String password = getFirst(row, col, "password");
        String notes = getFirst(row, col, "note", "notes", "extra");
        String category = getFirst(row, col, "folder", "group", "grouping", "category", "vault", "tags");
        String totp = getFirst(row, col, "totp", "otpauth", "otpsecret");
        String favRaw = getFirst(row, col, "favorite", "fav");
        boolean fav = "1".equals(favRaw) || "true".equalsIgnoreCase(favRaw);
        if (password.isEmpty()) {
            return null;
        }
        if (name.isEmpty()) {
            name = deriveSiteName(url);
        }
        if (category.isEmpty() || "Other".equalsIgnoreCase(category)) {
            category = CategoryAutoClassifier.classify(name, url);
        }
        return new ImportedEntry(name, url, username, password, notes, category, fav, totp);
    }

    private static String getFirst(List<String> row, Map<String, Integer> col, String... keys) {
        for (String key : keys) {
            String val = get(row, col, key);
            if (!val.isEmpty()) {
                return val;
            }
        }
        return "";
    }

    private static String get(List<String> row, Map<String, Integer> col, String key) {
        Integer idx = col.get(key);
        if (idx == null || idx < 0 || idx >= row.size()) {
            return "";
        }
        return row.get(idx).trim();
    }

    private static String deriveSiteName(String url) {
        if (url == null || url.isBlank()) {
            return "Imported Account";
        }
        try {
            String candidate = url.contains("://") ? url : "https://" + url;
            String host = URI.create(candidate).getHost();
            if (host != null && !host.isBlank()) {
                return host.startsWith("www.") ? host.substring(4) : host;
            }
        } catch (IllegalArgumentException ignored) {
        }
        return url.trim();
    }

    private static String dedupKey(String websiteName, String username, String password) {
        return norm(websiteName) + "\0" + norm(username) + "\0" + norm(password);
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim();
    }

    static List<List<String>> parseCsvRows(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(ch);
                }
            } else {
                if (ch == '"' && field.isEmpty()) {
                    inQuotes = true;
                } else if (ch == ',') {
                    currentRow.add(field.toString());
                    field.setLength(0);
                } else if (ch == '\r') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                        i++;
                    }
                    currentRow.add(field.toString());
                    field.setLength(0);
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                } else if (ch == '\n') {
                    currentRow.add(field.toString());
                    field.setLength(0);
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                } else {
                    field.append(ch);
                }
            }
        }

        if (field.length() > 0 || !currentRow.isEmpty()) {
            currentRow.add(field.toString());
            rows.add(currentRow);
        }
        return rows;
    }
}
