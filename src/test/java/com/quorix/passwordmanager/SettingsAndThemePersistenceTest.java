package com.quorix.passwordmanager;

import com.quorix.passwordmanager.configuration.AppContext;
import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.configuration.AppTheme;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SettingsAndThemePersistenceTest {

    @TempDir
    Path tempDir;

    @Test
    void allFourThemesAndSecuritySettingsPersistAcrossRestarts() {
        Path dbPath = tempDir.resolve("settings.db");
        AppContext ctx1 = new AppContext(dbPath);
        assertEquals(AppTheme.QUORIX_DARK, ctx1.getSettingsService().getSettings().getTheme());

        for (AppTheme theme : AppTheme.values()) {
            ctx1.getSettingsService().updateTheme(theme);
            AppContext reloaded = new AppContext(dbPath);
            assertEquals(theme, reloaded.getSettingsService().getSettings().getTheme());
        }

        AppSettings custom = ctx1.getSettingsService().getSettings();
        custom.setTheme(AppTheme.EMERALD_CIPHER);
        custom.setAutoLockMinutes(5);
        custom.setClipboardClearSeconds(60);
        custom.setLockOnMinimize(false);
        ctx1.getSettingsService().save(custom);

        AppContext ctx2 = new AppContext(dbPath);
        AppSettings loaded = ctx2.getSettingsService().getSettings();
        assertEquals(AppTheme.EMERALD_CIPHER, loaded.getTheme());
        assertEquals(5, loaded.getAutoLockMinutes());
        assertEquals(60, loaded.getClipboardClearSeconds());
        assertFalse(loaded.isLockOnMinimize());
    }
}
