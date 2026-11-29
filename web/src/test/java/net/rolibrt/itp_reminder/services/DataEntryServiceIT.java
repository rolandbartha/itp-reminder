package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.dtos.DataEntryListDto;
import net.rolibrt.itp_reminder.dtos.VehicleCounts;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The bulk update of the reminded flag, which skips DataEntry.setReminded. */
class DataEntryServiceIT extends IntegrationTest {

    @Autowired
    private DataEntryService service;

    @Autowired
    private DataEntryRepository entries;

    private DataEntry reload(DataEntry entry) {
        return entries.findById(entry.getId()).orElseThrow();
    }

    @Test
    void markingAsRemindedChangesOnlyEntriesThatWereNotRemindedYet() {
        DataEntry fresh = data.entryExpiringIn("FRESH", 4, false);
        DataEntry reminded = data.entryExpiringIn("REMINDED", 4, true);
        Instant firstReminder = reload(reminded).getRemindedAt();

        int changed = service.updateSomeFieldForEntries(Set.of(fresh.getId(), reminded.getId()), true);

        assertThat(changed).isEqualTo(1);
        assertThat(reload(fresh).isReminded()).isTrue();
        assertThat(reload(fresh).getRemindedAt()).isNotNull();
        assertThat(reload(reminded).getRemindedAt()).isEqualTo(firstReminder);
    }

    @Test
    void theHomeCountsUseTheExpiryDay() {
        data.entryExpiringIn("EXPIRED", -1, true);
        data.entryExpiringIn("TODAY", 0, false);
        data.entryExpiringIn("IN-7-DAYS", 7, false);
        data.entryExpiringIn("IN-8-DAYS", 8, false);
        data.entry("IN-3-YEARS", LocalDate.now(), 36, false);

        VehicleCounts counts = service.getVehicleCounts();

        assertThat(counts.getTotal()).isEqualTo(5);
        assertThat(counts.getExpired()).isEqualTo(1);
        assertThat(counts.getExpiringThisWeek()).isEqualTo(2);
        // The window is 11 days (reminder_days + 1): today, in 7 and in 8 days are inside it
        assertThat(counts.getExpiringSoon()).isEqualTo(3);
        assertThat(counts.getValid()).isEqualTo(1);
    }

    @Test
    void theExpiringCountEndsAtTheEdgeOfTheWindow() {
        // reminder_days = 10, so the window is 11 days
        data.entryExpiringIn("IN-11-DAYS", 11, false);
        data.entryExpiringIn("IN-12-DAYS", 12, false);

        VehicleCounts counts = service.getVehicleCounts();

        assertThat(counts.getExpiringSoon()).isEqualTo(1);
        assertThat(counts.getValid()).isEqualTo(1);
    }

    @Test
    void anEmptyDurationCountsAsTwelveMonths() {
        DataEntry entry = data.entry("NO-DURATION", LocalDate.now().minusMonths(12).plusDays(3), 12, false);
        entry.setDuration(null);
        entries.save(entry);

        assertThat(service.getVehicleCounts().getExpiringThisWeek()).isEqualTo(1);
        assertThat(service.getDueEntries()).extracting(DataEntryListDto::getTag).containsExactly("NO-DURATION");
    }

    @Test
    void theHomeCountsAreZeroWithoutVehicles() {
        VehicleCounts counts = service.getVehicleCounts();

        assertThat(counts.getTotal()).isZero();
        assertThat(counts.getExpired()).isZero();
        assertThat(counts.getExpiringThisWeek()).isZero();
    }

    @Test
    void unmarkingClearsTheReminderTime() {
        DataEntry reminded = data.entryExpiringIn("REMINDED", 4, true);

        int changed = service.updateSomeFieldForEntries(Set.of(reminded.getId()), false);

        assertThat(changed).isEqualTo(1);
        assertThat(reload(reminded).isReminded()).isFalse();
        assertThat(reload(reminded).getRemindedAt()).isNull();
    }
}
