package com.quorix.passwordmanager.configuration;

/**
 * Supported application themes corresponding to the Stitch design system exports.
 */
public enum AppTheme {
    QUORIX_DARK("QUORIX_DARK", "Quorix Dark (Default)", "/css/theme-dark.css",
            "Deep obsidian-navy surfaces with electric violet accents"),
    DAYLIGHT_PORCELAIN("DAYLIGHT_PORCELAIN", "Daylight Porcelain", "/css/theme-daylight-porcelain.css",
            "Crisp porcelain surfaces with cobalt-indigo primary actions"),
    EMERALD_CIPHER("EMERALD_CIPHER", "Emerald Cipher", "/css/theme-emerald-cipher.css",
            "Deep pine-charcoal surfaces with mint-emerald and amber accents"),
    NORDIC_FROST("NORDIC_FROST", "Nordic Frost", "/css/theme-nordic-frost.css",
            "Arctic fjord-slate surfaces with icy cyan-sky accents");

    private final String id;
    private final String displayName;
    private final String stylesheetPath;
    private final String description;

    AppTheme(String id, String displayName, String stylesheetPath, String description) {
        this.id = id;
        this.displayName = displayName;
        this.stylesheetPath = stylesheetPath;
        this.description = description;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getStylesheetPath() {
        return stylesheetPath;
    }

    public String getDescription() {
        return description;
    }

    public static AppTheme fromId(String id) {
        if (id == null || id.isBlank()) {
            return QUORIX_DARK;
        }
        for (AppTheme theme : values()) {
            if (theme.id.equalsIgnoreCase(id.trim()) || theme.displayName.equalsIgnoreCase(id.trim())) {
                return theme;
            }
        }
        return QUORIX_DARK;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
