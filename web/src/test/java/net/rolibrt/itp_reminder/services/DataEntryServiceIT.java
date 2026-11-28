package net.rolibrt.itp_reminder.services;

import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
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
    void unmarkingClearsTheReminderTime() {
        DataEntry reminded = data.entryExpiringIn("REMINDED", 4, true);

        int changed = service.updateSomeFieldForEntries(Set.of(reminded.getId()), false);

        assertThat(changed).isEqualTo(1);
        assertThat(reload(reminded).isReminded()).isFalse();
        assertThat(reload(reminded).getRemindedAt()).isNull();
    }
}
