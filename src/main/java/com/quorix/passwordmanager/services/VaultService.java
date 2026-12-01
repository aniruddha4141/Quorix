package com.quorix.passwordmanager.services;

import com.quorix.passwordmanager.models.Category;
import com.quorix.passwordmanager.models.Credential;
import com.quorix.passwordmanager.models.TotpEntry;
import com.quorix.passwordmanager.models.VaultConfig;
import com.quorix.passwordmanager.repositories.CategoryRepository;
import com.quorix.passwordmanager.repositories.CredentialRepository;
import com.quorix.passwordmanager.repositories.TotpEntryRepository;
import com.quorix.passwordmanager.repositories.VaultConfigRepository;
import com.quorix.passwordmanager.security.CryptoException;
import com.quorix.passwordmanager.security.CryptoService;
import com.quorix.passwordmanager.security.PasswordStrengthAnalyzer;
import com.quorix.passwordmanager.security.TotpService;
import com.quorix.passwordmanager.security.VaultSession;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Core vault service coordinating authentication, encrypted credential CRUD, search, and categories.
 */
public class VaultService {

    public enum SortMode {
        RECENTLY_UPDATED("Sort: Recently updated"),
        NAME_ASC("Sort: Name (A–Z)"),
        SECURITY_STATUS("Sort: Security status");

        private final String label;

        SortMode(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final CryptoService crypto;
    private final VaultSession session;
    private final VaultConfigRepository vaultRepo;
    private final CredentialRepository credentialRepo;
    private final CategoryRepository categoryRepo;
    private TotpEntryRepository totpEntryRepo;

    public VaultService(CryptoService crypto, VaultSession session,
                        VaultConfigRepository vaultRepo,
                        CredentialRepository credentialRepo,
                        CategoryRepository categoryRepo) {
        this.crypto = crypto;
        this.session = session;
        this.vaultRepo = vaultRepo;
        this.credentialRepo = credentialRepo;
        this.categoryRepo = categoryRepo;
    }

    public void setTotpEntryRepository(TotpEntryRepository totpEntryRepo) {
        this.totpEntryRepo = totpEntryRepo;
    }

    public boolean isVaultInitialized() {
        return vaultRepo.vaultExists();
    }

    public Optional<VaultConfig> getVaultConfig() {
        return vaultRepo.find();
    }

    public int getCredentialCountLockedSafe() {
        return credentialRepo.countAll();
    }

    public VaultSession getSession() {
        return session;
    }

    /**
     * Initializes a brand-new encrypted vault with a master password and random DEK.
     */
    public void createVault(String ownerEmail, char[] masterPassword, String passwordHint) {
        if (vaultRepo.vaultExists()) {
            throw new IllegalStateException("A vault already exists on this machine.");
        }
        String cleanOwner = (ownerEmail == null || ownerEmail.isBlank()) ? "Quorix User" : ownerEmail.trim();
        if (masterPassword == null || masterPassword.length < 8) {
            throw new IllegalArgumentException("Master password must be at least 8 characters.");
        }

        byte[] salt = crypto.generateSalt();
        SecretKey kek = crypto.deriveKey(masterPassword, salt, CryptoService.DEFAULT_PBKDF2_ITERATIONS);
        SecretKey dek = crypto.generateDataEncryptionKey();
        try {
            String wrappedDek = crypto.wrapDataKey(dek, kek);
            Instant now = Instant.now();
            VaultConfig config = new VaultConfig(
                    cleanOwner,
                    passwordHint == null ? "" : passwordHint.trim(),
                    CryptoService.KDF_ALGORITHM,
                    CryptoService.DEFAULT_PBKDF2_ITERATIONS,
                    Base64.getEncoder().encodeToString(salt),
                    wrappedDek,
                    now,
                    now
            );
            vaultRepo.saveInitial(config);
            session.unlock(dek, config.getOwnerEmail(), config.getPasswordHint());
        } finally {
            CryptoService.wipeSecretKey(kek);
        }
    }

    /**
     * Authenticates the master password and loads the DEK into the active {@link VaultSession}.
     */
    public void unlockVault(char[] masterPassword) {
        if (masterPassword == null || masterPassword.length == 0) {
            throw new CryptoException("Please enter your master password.");
        }
        VaultConfig config = vaultRepo.find()
                .orElseThrow(() -> new IllegalStateException("No vault has been created yet."));
        byte[] salt = Base64.getDecoder().decode(config.getKdfSaltBase64());
        SecretKey kek = crypto.deriveKey(masterPassword, salt, config.getKdfIterations());
        try {
            SecretKey dek = crypto.unwrapDataKey(config.getWrappedDek(), kek);
            session.unlock(dek, config.getOwnerEmail(), config.getPasswordHint());
        } catch (CryptoException e) {
            throw new CryptoException("Incorrect master password. Please try again.", e);
        } finally {
            CryptoService.wipeSecretKey(kek);
        }
    }

    /**
     * Unlocks the vault using a DEK previously unwrapped by Windows DPAPI + Windows Hello.
     */
    public void unlockWithQuickUnlock(com.quorix.passwordmanager.security.WindowsHelloService helloService,
                                      String dpapiWrappedDek) {
        VaultConfig config = vaultRepo.find()
                .orElseThrow(() -> new IllegalStateException("No vault has been created yet."));
        SecretKey dek = helloService.verifyAndUnprotectDek(dpapiWrappedDek);
        session.unlock(dek, config.getOwnerEmail(), config.getPasswordHint());
    }

    /**
     * Verifies a candidate master password without modifying the active session.
     */
    public boolean verifyMasterPassword(char[] candidatePassword) {
        if (candidatePassword == null || candidatePassword.length == 0) {
            return false;
        }
        VaultConfig config = vaultRepo.find().orElse(null);
        if (config == null) {
            return false;
        }
        byte[] salt = Base64.getDecoder().decode(config.getKdfSaltBase64());
        SecretKey kek = crypto.deriveKey(candidatePassword, salt, config.getKdfIterations());
        try {
            SecretKey unwrapped = crypto.unwrapDataKey(config.getWrappedDek(), kek);
            CryptoService.wipeSecretKey(unwrapped);
            return true;
        } catch (CryptoException e) {
            return false;
        } finally {
            CryptoService.wipeSecretKey(kek);
        }
    }

    /**
     * Re-wraps the DEK with a new Master Password and fresh salt inside an atomic transaction.
     */
    public void changeMasterPassword(char[] currentPassword, char[] newPassword, String newHint) {
        if (!session.isUnlocked()) {
            throw new IllegalStateException("Vault must be unlocked to change master password.");
        }
        if (newPassword == null || newPassword.length < 8) {
            throw new IllegalArgumentException("New master password must be at least 8 characters.");
        }
        VaultConfig config = vaultRepo.find()
                .orElseThrow(() -> new IllegalStateException("Vault configuration not found."));
        byte[] oldSalt = Base64.getDecoder().decode(config.getKdfSaltBase64());
        SecretKey oldKek = crypto.deriveKey(currentPassword, oldSalt, config.getKdfIterations());
        SecretKey dek;
        try {
            dek = crypto.unwrapDataKey(config.getWrappedDek(), oldKek);
        } catch (CryptoException e) {
            throw new CryptoException("Current master password is incorrect.", e);
        } finally {
            CryptoService.wipeSecretKey(oldKek);
        }

        byte[] newSalt = crypto.generateSalt();
        SecretKey newKek = crypto.deriveKey(newPassword, newSalt, CryptoService.DEFAULT_PBKDF2_ITERATIONS);
        try {
            String newWrappedDek = crypto.wrapDataKey(dek, newKek);
            String hintToSave = newHint != null ? newHint.trim() : config.getPasswordHint();
            vaultRepo.updateWrappedKey(
                    Base64.getEncoder().encodeToString(newSalt),
                    CryptoService.DEFAULT_PBKDF2_ITERATIONS,
                    newWrappedDek,
                    hintToSave
            );
            session.unlock(dek, config.getOwnerEmail(), hintToSave);
        } finally {
            CryptoService.wipeSecretKey(newKek);
        }
    }

    public void lockVault() {
        session.lock();
    }

    public void resetVaultCompletely() {
        session.lock();
        vaultRepo.resetVault();
    }

    public List<Credential> listAllCredentials() {
        session.touch();
        return credentialRepo.findAll(session.requireKey());
    }

    public List<Credential> listFavorites() {
        return listAllCredentials().stream()
                .filter(Credential::isFavorite)
                .toList();
    }

    public List<Credential> searchAndFilter(String query, Long categoryId, SortMode sortMode) {
        return filterAndSort(listAllCredentials(), query, categoryId, sortMode);
    }

    public List<Credential> filterAndSort(List<Credential> source, String query, Long categoryId, SortMode sortMode) {
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        SortMode effectiveSort = sortMode != null ? sortMode : SortMode.RECENTLY_UPDATED;

        List<Credential> filtered = source.stream()
                .filter(c -> categoryId == null || c.getCategoryId() == categoryId)
                .filter(c -> normalizedQuery.isEmpty() || matchesQuery(c, normalizedQuery))
                .toList();

        Comparator<Credential> comparator = switch (effectiveSort) {
            case NAME_ASC -> Comparator.comparing(
                    c -> c.getWebsiteName() == null ? "" : c.getWebsiteName().toLowerCase(Locale.ROOT));
            case SECURITY_STATUS -> Comparator.comparingInt(
                    c -> PasswordStrengthAnalyzer.analyze(c.getPassword()).scorePercent());
            case RECENTLY_UPDATED -> Comparator.comparing(
                    Credential::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
        };

        return filtered.stream().sorted(comparator).toList();
    }

    public Optional<Credential> getCredentialAndRecordAccess(long id) {
        session.touch();
        Optional<Credential> found = credentialRepo.findById(id, session.requireKey());
        if (found.isPresent()) {
            credentialRepo.recordAccess(id);
            found.get().setLastAccessedAt(Instant.now());
        }
        return found;
    }

    public Optional<Credential> getCredential(long id) {
        session.touch();
        return credentialRepo.findById(id, session.requireKey());
    }

    public Credential addCredential(String websiteName, String websiteUrl, String username,
                                    String password, long categoryId, boolean favorite, String notes) {
        return addCredential(websiteName, websiteUrl, username, password, categoryId, favorite, notes, "");
    }

    public Credential addCredential(String websiteName, String websiteUrl, String username,
                                    String password, long categoryId, boolean favorite,
                                    String notes, String totpSecret) {
        validateCredentialInputs(websiteName, username, password);
        String normalizedTotp = TotpService.normalizeForStorage(totpSecret);
        session.touch();
        Credential credential = new Credential();
        credential.setWebsiteName(websiteName.trim());
        credential.setWebsiteUrl(normalizeUrl(websiteUrl));
        credential.setUsername(username == null ? "" : username.trim());
        credential.setPassword(password);
        credential.setCategoryId(categoryId);
        credential.setFavorite(favorite);
        credential.setNotes(notes == null ? "" : notes.trim());
        credential.setTotpSecret(normalizedTotp);

        Credential saved = credentialRepo.insert(credential, session.requireKey());
        categoryRepo.findById(categoryId).ifPresent(cat -> saved.setCategoryName(cat.getName()));
        return saved;
    }

    public void updateCredential(long id, String websiteName, String websiteUrl, String username,
                                 String password, long categoryId, boolean favorite, String notes) {
        updateCredentialInternal(id, websiteName, websiteUrl, username, password, categoryId, favorite, notes, null, true);
    }

    public void updateCredential(long id, String websiteName, String websiteUrl, String username,
                                 String password, long categoryId, boolean favorite,
                                 String notes, String totpSecret) {
        updateCredentialInternal(id, websiteName, websiteUrl, username, password, categoryId, favorite, notes, totpSecret, false);
    }

    private void updateCredentialInternal(long id, String websiteName, String websiteUrl, String username,
                                          String password, long categoryId, boolean favorite,
                                          String notes, String totpSecret, boolean preserveExistingTotp) {
        validateCredentialInputs(websiteName, username, password);
        String normalizedTotp = preserveExistingTotp ? null : TotpService.normalizeForStorage(totpSecret);
        session.touch();
        Credential existing = credentialRepo.findById(id, session.requireKey())
                .orElseThrow(() -> new IllegalArgumentException("Credential not found."));
        existing.setWebsiteName(websiteName.trim());
        existing.setWebsiteUrl(normalizeUrl(websiteUrl));
        existing.setUsername(username == null ? "" : username.trim());
        existing.setPassword(password);
        existing.setCategoryId(categoryId);
        existing.setFavorite(favorite);
        existing.setNotes(notes == null ? "" : notes.trim());
        if (!preserveExistingTotp) {
            existing.setTotpSecret(normalizedTotp);
        }
        credentialRepo.update(existing, session.requireKey());
    }

    public void toggleFavorite(long id, boolean favorite) {
        session.touch();
        credentialRepo.setFavorite(id, favorite);
    }

    public void deleteCredential(long id) {
        session.touch();
        credentialRepo.deleteById(id);
    }

    public List<TotpEntry> listTotpEntries() {
        session.touch();
        if (totpEntryRepo == null) {
            return List.of();
        }
        return totpEntryRepo.findAll(session.requireKey());
    }

    public TotpEntry addTotpEntry(String issuer, String accountName, String secretOrUri) {
        if (totpEntryRepo == null) {
            throw new IllegalStateException("TOTP repository is not configured.");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException("Service / issuer name is required.");
        }
        String normalizedSecret = TotpService.normalizeForStorage(secretOrUri);
        session.touch();
        TotpEntry entry = new TotpEntry();
        entry.setIssuer(issuer.trim());
        entry.setAccountName(accountName == null ? "" : accountName.trim());
        entry.setSecret(normalizedSecret);
        return totpEntryRepo.insert(entry, session.requireKey());
    }

    public void updateTotpEntry(long id, String issuer, String accountName, String secretOrUri) {
        if (totpEntryRepo == null) {
            throw new IllegalStateException("TOTP repository is not configured.");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException("Service / issuer name is required.");
        }
        String normalizedSecret = TotpService.normalizeForStorage(secretOrUri);
        session.touch();
        TotpEntry entry = new TotpEntry();
        entry.setId(id);
        entry.setIssuer(issuer.trim());
        entry.setAccountName(accountName == null ? "" : accountName.trim());
        entry.setSecret(normalizedSecret);
        totpEntryRepo.update(entry, session.requireKey());
    }

    public void deleteTotpEntry(long id) {
        session.touch();
        if (totpEntryRepo != null) {
            totpEntryRepo.deleteById(id);
        }
    }

    public List<Category> listCategories() {
        return categoryRepo.findAllWithCounts();
    }

    public Category createCategory(String name, String description, String iconName) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name is required.");
        }
        if (categoryRepo.findByName(name).isPresent()) {
            throw new IllegalArgumentException("A category with that name already exists.");
        }
        return categoryRepo.create(name, description, iconName);
    }

    public void renameCategory(long categoryId, String newName, String newDescription) {
        if (newName == null || newName.isBlank()) {
            throw new IllegalArgumentException("Category name is required.");
        }
        Category target = categoryRepo.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Category not found."));
        if (target.isDefaultCategory()) {
            throw new IllegalArgumentException("Default categories cannot be renamed.");
        }
        Optional<Category> conflict = categoryRepo.findByName(newName);
        if (conflict.isPresent() && conflict.get().getId() != categoryId) {
            throw new IllegalArgumentException("Another category already uses that name.");
        }
        categoryRepo.rename(categoryId, newName, newDescription);
    }

    public void deleteCategory(long categoryId) {
        Category target = categoryRepo.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Category not found."));
        if (target.isDefaultCategory()) {
            throw new IllegalArgumentException("Default categories cannot be deleted.");
        }
        Category fallback = categoryRepo.findByName("Other")
                .orElseThrow(() -> new IllegalStateException("Fallback 'Other' category missing."));
        categoryRepo.deleteAndReassign(categoryId, fallback.getId());
    }

    public record AutoCategorizeResult(int scanned, int updated, Map<String, Integer> movedPerCategory) {
    }

    /**
     * Automatically sorts credentials into appropriate built-in categories based on website URL and name.
     *
     * @param onlyUncategorized when true, only credentials currently in "Other" (or unknown) are reassigned;
     *                          when false, all credentials are evaluated and moved to their best match.
     */
    public AutoCategorizeResult autoCategorizeCredentials(boolean onlyUncategorized) {
        session.touch();
        session.requireKey();

        List<Category> categories = listCategories();
        Map<String, Category> byLowerName = new HashMap<>();
        for (Category cat : categories) {
            if (cat.getName() != null) {
                byLowerName.put(cat.getName().trim().toLowerCase(Locale.ROOT), cat);
            }
        }
        Category otherCat = byLowerName.get("other");

        List<Credential> all = listAllCredentials();
        Map<Long, Long> updates = new LinkedHashMap<>();
        Map<String, Integer> movedCounts = new LinkedHashMap<>();

        for (Credential c : all) {
            boolean isCurrentlyOther = otherCat != null && c.getCategoryId() == otherCat.getId();
            boolean isUnknown = c.getCategoryName() == null || c.getCategoryName().isBlank();
            if (onlyUncategorized && !isCurrentlyOther && !isUnknown) {
                continue;
            }
            String predicted = CategoryAutoClassifier.classify(c.getWebsiteName(), c.getWebsiteUrl());
            Category target = byLowerName.get(predicted.toLowerCase(Locale.ROOT));
            if (target == null) {
                continue;
            }
            if (target.getId() != c.getCategoryId()) {
                updates.put(c.getId(), target.getId());
                movedCounts.merge(target.getName(), 1, Integer::sum);
            }
        }

        if (!updates.isEmpty()) {
            credentialRepo.updateCategoriesBatch(updates);
        }
        return new AutoCategorizeResult(all.size(), updates.size(), movedCounts);
    }

    private static boolean matchesQuery(Credential c, String q) {
        return containsIgnoreCase(c.getWebsiteName(), q)
                || containsIgnoreCase(c.getWebsiteUrl(), q)
                || containsIgnoreCase(c.getUsername(), q)
                || containsIgnoreCase(c.getCategoryName(), q)
                || containsIgnoreCase(c.getNotes(), q);
    }

    private static boolean containsIgnoreCase(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q);
    }

    private static void validateCredentialInputs(String websiteName, String username, String password) {
        if (websiteName == null || websiteName.isBlank()) {
            throw new IllegalArgumentException("Website name is required.");
        }
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Password is required.");
        }
    }

    private static String normalizeUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return "";
        }
        String trimmed = rawUrl.trim();
        if (!trimmed.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) {
            return "https://" + trimmed;
        }
        return trimmed;
    }
}
