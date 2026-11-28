package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.models.Setting;
import net.rolibrt.itp_reminder.repositories.SettingsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class SettingsService {
    private static final Logger logger = LoggerFactory.getLogger(SettingsService.class);

    /** How long an account stays locked after too many failed logins or 2FA codes. */
    public static final String ACCOUNT_LOCK_MINUTES = "account_lock_minutes";
    public static final int DEFAULT_ACCOUNT_LOCK_MINUTES = 15;

    private final SettingsRepository repository;

    @Autowired
    public SettingsService(SettingsRepository repository) {
        this.repository = repository;
    }

    public int getInt(String key, int value) {
        return repository.findById(key)
                .map(setting -> {
                    try {
                        return Integer.parseInt(setting.getValue().trim());
                    } catch (NumberFormatException | NullPointerException e) {
                        // A wrong value on the Settings page must not break login or the lists
                        logger.warn("Setting {} is not a whole number: '{}', using {}", key, setting.getValue(), value);
                        return value;
                    }
                })
                .orElse(value);
    }

    public Duration getAccountLockDuration() {
        return Duration.ofMinutes(Math.max(1, getInt(ACCOUNT_LOCK_MINUTES, DEFAULT_ACCOUNT_LOCK_MINUTES)));
    }

    public Setting get(String key, Setting defaultSetting) {
        return repository.findById(key)
                .orElse(defaultSetting);
    }

    public String getString(String key, String defaultSetting) {
        return repository.findById(key)
                .orElse(new Setting(key, defaultSetting))
                .getValue();
    }

    public void save(Setting setting) {
        repository.save(setting);
    }

    public List<Setting> getAllSettings() {
        return repository.findAll();
    }

    public void saveAll(List<Setting> settings) {
        repository.saveAll(settings);
    }

    public void updateSettings(Map<String, String> settingsMap) {
        settingsMap.forEach((key, value) -> {
            if (!key.equals("_csrf")) {
                save(new Setting(key, value));
            }
        });
    }
}