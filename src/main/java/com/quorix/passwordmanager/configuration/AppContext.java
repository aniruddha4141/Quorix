package com.quorix.passwordmanager.configuration;

import com.quorix.passwordmanager.database.DatabaseManager;
import com.quorix.passwordmanager.repositories.CategoryRepository;
import com.quorix.passwordmanager.repositories.CredentialRepository;
import com.quorix.passwordmanager.repositories.SettingsRepository;
import com.quorix.passwordmanager.repositories.VaultConfigRepository;
import com.quorix.passwordmanager.security.CryptoService;
import com.quorix.passwordmanager.security.PasswordGeneratorService;
import com.quorix.passwordmanager.security.VaultSession;
import com.quorix.passwordmanager.services.BackupService;
import com.quorix.passwordmanager.services.ClipboardService;
import com.quorix.passwordmanager.services.SecurityAuditService;
import com.quorix.passwordmanager.services.SettingsService;
import com.quorix.passwordmanager.services.VaultService;

import java.nio.file.Path;

/**
 * Dependency injection container wiring repositories, security services, and JavaFX state.
 */
public class AppContext {

    private final DatabaseManager databaseManager;
    private final CryptoService cryptoService;
    private final VaultSession vaultSession;
    private final VaultConfigRepository vaultConfigRepository;
    private final CategoryRepository categoryRepository;
    private final CredentialRepository credentialRepository;
    private final SettingsRepository settingsRepository;
    private final SettingsService settingsService;
    private final VaultService vaultService;
    private final SecurityAuditService securityAuditService;
    private final PasswordGeneratorService passwordGeneratorService;
    private final BackupService backupService;
    private final ClipboardService clipboardService;

    public AppContext() {
        this(AppPaths.resolveDatabasePath());
    }

    public AppContext(Path databasePath) {
        this.databaseManager = new DatabaseManager(databasePath);
        this.databaseManager.initialize();

        this.cryptoService = new CryptoService();
        this.vaultSession = new VaultSession();

        this.vaultConfigRepository = new VaultConfigRepository(databaseManager);
        this.categoryRepository = new CategoryRepository(databaseManager);
        this.credentialRepository = new CredentialRepository(databaseManager, cryptoService);
        this.settingsRepository = new SettingsRepository(databaseManager);

        this.settingsService = new SettingsService(settingsRepository);
        this.vaultService = new VaultService(
                cryptoService, vaultSession, vaultConfigRepository, credentialRepository, categoryRepository);
        this.securityAuditService = new SecurityAuditService();
        this.passwordGeneratorService = new PasswordGeneratorService();
        this.backupService = new BackupService(
                databaseManager, cryptoService, vaultSession, vaultService,
                categoryRepository, credentialRepository, settingsService);
        this.clipboardService = new ClipboardService();
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public CryptoService getCryptoService() {
        return cryptoService;
    }

    public VaultSession getVaultSession() {
        return vaultSession;
    }

    public SettingsService getSettingsService() {
        return settingsService;
    }

    public VaultService getVaultService() {
        return vaultService;
    }

    public SecurityAuditService getSecurityAuditService() {
        return securityAuditService;
    }

    public PasswordGeneratorService getPasswordGeneratorService() {
        return passwordGeneratorService;
    }

    public BackupService getBackupService() {
        return backupService;
    }

    public ClipboardService getClipboardService() {
        return clipboardService;
    }
}
