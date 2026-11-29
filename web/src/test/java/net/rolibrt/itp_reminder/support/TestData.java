package net.rolibrt.itp_reminder.support;

import net.rolibrt.itp_reminder.components.SettingsInitializer;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.repositories.SettingsRepository;
import net.rolibrt.itp_reminder.repositories.TrustedDeviceRepository;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDate;
import java.util.List;

/** Creates test data and puts the database back into its start state before each test. */
@TestComponent
public class TestData {

    public static final String ADMIN = "admin";
    public static final String ADMIN_PASSWORD = "admin123";
    public static final String PASSWORD = "Passw0rd1";

    private final WebUserRepository users;
    private final DataEntryRepository entries;
    private final TrustedDeviceRepository devices;
    private final SettingsRepository settings;
    private final SettingsInitializer settingsInitializer;
    private final BCryptPasswordEncoder passwordEncoder;

    public TestData(WebUserRepository users, DataEntryRepository entries, TrustedDeviceRepository devices,
                    SettingsRepository settings, SettingsInitializer settingsInitializer,
                    BCryptPasswordEncoder passwordEncoder) {
        this.users = users;
        this.entries = entries;
        this.devices = devices;
        this.settings = settings;
        this.settingsInitializer = settingsInitializer;
        this.passwordEncoder = passwordEncoder;
    }

    /** Empties the tables, keeps the default admin (unlocked, no 2FA) and restores the default settings. */
    public void reset() {
        devices.deleteAll();
        entries.deleteAll();
        users.deleteAll(users.findAll().stream().filter(user -> !ADMIN.equals(user.getUsername())).toList());
        WebUser admin = users.findByUsername(ADMIN).orElseThrow();
        admin.setLocked(false);
        admin.setLockTime(null);
        admin.setFailedLoginAttempts(0);
        admin.setFailed2FAAttempts(0);
        admin.setTwoFactorEnabled(false);
        admin.setSecret(null);
        admin.setClosed(false);
        users.save(admin);
        settings.deleteAll();
        settingsInitializer.run();
    }

    public WebUser admin() {
        return users.findByUsername(ADMIN).orElseThrow();
    }

    /** A user with the password {@link #PASSWORD}. */
    public WebUser user(String username, Role... roles) {
        WebUser user = new WebUser();
        user.setUsername(username);
        user.setEmail(username + "@example.test");
        user.setPassword(passwordEncoder.encode(PASSWORD));
        user.setRoles(List.of(roles));
        return users.save(user);
    }

    public DataEntry entry(String tag, LocalDate inspected, int months, boolean reminded) {
        DataEntry entry = new DataEntry();
        entry.setTag(tag);
        entry.setPhone("+40700000000");
        entry.setDate(inspected);
        entry.setDuration(months);
        entry.setReminded(reminded);
        return entries.save(entry);
    }

    /**
     * An entry whose expiry is {@code days} days from today (negative: already expired). A duration of
     * 0 months makes the expiry equal the inspection date, so the result never depends on month lengths
     * (for example 29 February).
     */
    public DataEntry entryExpiringIn(String tag, int days, boolean reminded) {
        return entry(tag, LocalDate.now().plusDays(days), 0, reminded);
    }
}
