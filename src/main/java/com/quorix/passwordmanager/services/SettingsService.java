package com.quorix.passwordmanager.services;

import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.configuration.AppTheme;
import com.quorix.passwordmanager.repositories.SettingsRepository;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Manages persisted user settings and broadcasts theme/security updates to active UI listeners.
 */
public class SettingsService {

    private final SettingsRepository repository;
    private AppSettings cached;
    private final List<Consumer<AppSettings>> listeners = new CopyOnWriteArrayList<>();

    public SettingsService(SettingsRepository repository) {
        this.repository = repository;
        this.cached = copyOf(repository.load());
    }

    public synchronized AppSettings getSettings() {
        return copyOf(cached);
    }

    public synchronized AppSettings reload() {
        this.cached = copyOf(repository.load());
        return copyOf(cached);
    }

    public void save(AppSettings settings) {
        Objects.requireNonNull(settings, "settings must not be null");
        AppSettings snapshot;
        synchronized (this) {
            snapshot = copyOf(settings);
            repository.save(snapshot);
            this.cached = snapshot;
        }
        notifyListeners(snapshot);
    }

    public void updateTheme(AppTheme theme) {
        AppSettings snapshot;
        synchronized (this) {
            AppSettings next = copyOf(this.cached);
            next.setTheme(theme);
            repository.save(next);
            this.cached = next;
            snapshot = next;
        }
        notifyListeners(snapshot);
    }

    public void addListener(Consumer<AppSettings> listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(Consumer<AppSettings> listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    private void notifyListeners(AppSettings snapshot) {
        for (Consumer<AppSettings> listener : listeners) {
            listener.accept(copyOf(snapshot));
        }
    }

    private static AppSettings copyOf(AppSettings src) {
        if (src == null) {
            return new AppSettings();
        }
        AppSettings copy = new AppSettings(
                src.getTheme(),
                src.getAutoLockMinutes(),
                src.getClipboardClearSeconds(),
                src.isLockOnMinimize(),
                src.getLastBackupAt(),
                src.getLastBackupFilename()
        );
        copy.setQuickUnlockEnabled(src.isQuickUnlockEnabled());
        copy.setDpapiWrappedDek(src.getDpapiWrappedDek());
        copy.setCheckForUpdates(src.isCheckForUpdates());
        copy.setAuditSkipAll(src.isAuditSkipAll());
        copy.setAuditSkippedIds(src.getAuditSkippedIds());
        return copy;
    }
}
