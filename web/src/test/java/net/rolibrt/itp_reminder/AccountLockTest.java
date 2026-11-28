package net.rolibrt.itp_reminder;

import net.rolibrt.itp_reminder.models.Setting;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.SettingsRepository;
import net.rolibrt.itp_reminder.services.SettingsService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class AccountLockTest {

    private static WebUser lockedUser(Instant lockTime) {
        WebUser user = new WebUser();
        user.setLocked(true);
        user.setLockTime(lockTime);
        user.setFailedLoginAttempts(5);
        user.setFailed2FAAttempts(5);
        return user;
    }

    @Test
    void lockStaysWhileTheLockTimeHasNotPassed() {
        WebUser user = lockedUser(Instant.now().minus(Duration.ofMinutes(10)));
        assertTrue(user.isAccountLocked(Duration.ofMinutes(15)));
        assertTrue(user.isLocked());
    }

    @Test
    void lockEndsAndCountersResetOnceTheLockTimeHasPassed() {
        WebUser user = lockedUser(Instant.now().minus(Duration.ofMinutes(10)));
        assertFalse(user.isAccountLocked(Duration.ofMinutes(5)));
        assertFalse(user.isLocked());
        assertNull(user.getLockTime());
        assertEquals(0, user.getFailedLoginAttempts());
        assertEquals(0, user.getFailed2FAAttempts());
    }

    @Test
    void adminLockWithoutLockTimeNeverEnds() {
        WebUser user = lockedUser(null);
        assertTrue(user.isAccountLocked(Duration.ofMinutes(1)));
    }

    private static SettingsService settingsWith(String value) {
        SettingsRepository repository = Mockito.mock(SettingsRepository.class);
        Mockito.when(repository.findById(SettingsService.ACCOUNT_LOCK_MINUTES))
                .thenReturn(value == null ? Optional.empty() : Optional.of(new Setting(SettingsService.ACCOUNT_LOCK_MINUTES, value)));
        return new SettingsService(repository);
    }

    @Test
    void lockDurationComesFromTheSetting() {
        assertEquals(Duration.ofMinutes(30), settingsWith("30").getAccountLockDuration());
        assertEquals(Duration.ofMinutes(30), settingsWith(" 30 ").getAccountLockDuration());
    }

    @Test
    void lockDurationFallsBackForMissingOrWrongValues() {
        assertEquals(Duration.ofMinutes(15), settingsWith(null).getAccountLockDuration());
        assertEquals(Duration.ofMinutes(15), settingsWith("fifteen").getAccountLockDuration());
        assertEquals(Duration.ofMinutes(1), settingsWith("0").getAccountLockDuration());
        assertEquals(Duration.ofMinutes(1), settingsWith("-5").getAccountLockDuration());
    }
}
