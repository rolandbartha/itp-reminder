package net.rolibrt.itp_reminder.services;

import jakarta.persistence.EntityManager;
import net.rolibrt.itp_reminder.dtos.DataEntryListDto;
import net.rolibrt.itp_reminder.dtos.VehicleCounts;
import net.rolibrt.itp_reminder.models.DataEntry;
import net.rolibrt.itp_reminder.repositories.DataEntryRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/** The bulk update of the reminded flag, which skips DataEntry.setReminded. */
class DataEntryServiceIT extends IntegrationTest {

    @Autowired
    private DataEntryService service;

    @Autowired
    private DataEntryRepository entries;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    private DataEntry reload(DataEntry entry) {
        return entries.findById(entry.getId()).orElseThrow();
    }

    /**
     * Runs the code in one transaction whose database session is in a time zone where CURDATE() is
     * another day than LocalDate.now(). UTC+13 and UTC-12 are 25 hours apart, so one of them always
     * has another date than Java.
     */
    private <T> T withAnotherDateInTheDatabase(Supplier<T> code) {
        return transactions.execute(status -> {
            LocalDate today = LocalDate.now();
            String zone = LocalDate.now(ZoneOffset.ofHours(13)).equals(today) ? "-12:00" : "+13:00";
            Session session = entityManager.unwrap(Session.class);
            session.doWork(connection -> {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("SET time_zone = '" + zone + "'");
                }
            });
            try {
                String databaseDate = session.doReturningWork(connection -> {
                    try (Statement statement = connection.createStatement();
                         ResultSet result = statement.executeQuery("SELECT CURDATE()")) {
                        result.next();
                        return result.getString(1);
                    }
                });
                assertThat(databaseDate).as("the database date in " + zone).isNotEqualTo(today.toString());
                return code.get();
            } finally {
                // The connection goes back to the pool
                session.doWork(connection -> {
                    try (Statement statement = connection.createStatement()) {
                        statement.execute("SET time_zone = DEFAULT");
                    }
                });
            }
        });
    }

    @Test
    void theDueVehiclesUseTheDateOfJavaAlsoWhenTheDatabaseIsInAnotherTimeZone() {
        // reminder_days = 10, so the window ends 11 days from today
        data.entryExpiringIn("LAST-DAY", 11, false);
        data.entryExpiringIn("DAY-AFTER", 12, false);

        List<String> due = withAnotherDateInTheDatabase(() ->
                service.getDueEntries().stream().map(DataEntryListDto::getTag).toList());
        VehicleCounts counts = withAnotherDateInTheDatabase(service::getVehicleCounts);

        // With CURDATE() the list moved by one day: LAST-DAY missing, or DAY-AFTER listed
        assertThat(due).containsExactly("LAST-DAY");
        assertThat(counts.getExpiringSoon()).isEqualTo(1);
    }

    @Test
    void theDueVehiclesStartFromTheGivenDay() {
        data.entryExpiringIn("IN-15-DAYS", 15, false);
        data.entryExpiringIn("IN-17-DAYS", 17, false);

        // Five days from now, a window of 11 days reaches 16 days from today
        assertThat(entries.findDue(11, LocalDate.now().plusDays(5))).extracting(DataEntry::getTag)
                .containsExactly("IN-15-DAYS");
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
