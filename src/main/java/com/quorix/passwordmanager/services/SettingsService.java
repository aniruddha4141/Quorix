package com.quorix.passwordmanager.services;

import com.quorix.passwordmanager.configuration.AppSettings;
import com.quorix.passwordmanager.configuration.AppTheme;
import com.quorix.passwordmanager.repositories.SettingsRepository;

import java.util.List;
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
        this.cached = repository.load();
    }

    public synchronized AppSettings getSettings() {
        return cached;
    }

    public synchronized AppSettings reload() {
        this.cached = repository.load();
        return cached;
    }

    public synchronized void save(AppSettings settings) {
        repository.save(settings);
        this.cached = settings;
        for (Consumer<AppSettings> listener : listeners) {
            listener.accept(settings);
        }
    }

    public void updateTheme(AppTheme theme) {
        AppSettings settings = getSettings();
        settings.setTheme(theme);
        save(settings);
    }

    public void addListener(Consumer<AppSettings> listener) {
        listeners.add(listener);
    }
}
