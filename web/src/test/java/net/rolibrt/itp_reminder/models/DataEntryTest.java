package net.rolibrt.itp_reminder.models;

import net.rolibrt.itp_reminder.dtos.DataEntryCSV;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DataEntryTest {

    private static DataEntry entry(LocalDate inspected, int months) {
        DataEntry entry = new DataEntry();
        entry.setDate(inspected);
        entry.setDuration(months);
        return entry;
    }

    /** A duration of 0 makes the expiry equal the inspection date, so these tests do not depend on month lengths. */
    private static DataEntry expiringIn(int days) {
        return entry(LocalDate.now().plusDays(days), 0);
    }

    private static DataEntryCSV importRow(String details) {
        DataEntryCSV row = new DataEntryCSV();
        row.setPhone("+40700000000");
        row.setTag("BH 12 KLM");
        row.setDate(LocalDate.of(2025, 12, 2));
        row.setDuration(12);
        row.setDetails(details);
        return row;
    }

    @Test
    void expiryIsTheInspectionDatePlusTheDuration() {
        assertThat(entry(LocalDate.of(2025, 12, 2), 12).getExpiry()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(entry(LocalDate.of(2025, 12, 2), 36).getExpiry()).isEqualTo(LocalDate.of(2028, 12, 2));
    }

    @Test
    void anEntryExpiresOnlyAfterItsExpiryDay() {
        assertThat(expiringIn(0).isExpired()).isFalse();
        assertThat(expiringIn(-1).isExpired()).isTrue();
    }

    @Test
    void soonMeansInsideTheReminderWindowAndNotYetExpired() {
        assertThat(expiringIn(5).isSoon(10)).isTrue();
        assertThat(expiringIn(15).isSoon(10)).isFalse();
        assertThat(expiringIn(-1).isSoon(10)).isFalse();
    }

    @Test
    void theReminderTimeIsSetWhenRemindedTurnsOnAndClearedWhenItTurnsOff() {
        DataEntry entry = new DataEntry();

        entry.setReminded(true);
        Instant firstReminder = entry.getRemindedAt();
        entry.setReminded(true);

        assertThat(firstReminder).isNotNull();
        assertThat(entry.getRemindedAt()).isEqualTo(firstReminder);

        entry.setReminded(false);
        assertThat(entry.getRemindedAt()).isNull();
    }

    @Test
    void detailsAreTrimmedAndBlankDetailsBecomeNoDetails() {
        DataEntry entry = new DataEntry();

        entry.setDetails("  Dacia Logan  ");
        assertThat(entry.getDetails()).isEqualTo("Dacia Logan");

        entry.setDetails("   ");
        assertThat(entry.getDetails()).isNull();

        entry.setDetails(null);
        assertThat(entry.getDetails()).isNull();
    }

    @Test
    void detailsKeepLineBreaksAsLf() {
        DataEntry entry = new DataEntry();

        entry.setDetails("Dacia Logan\r\nCall after 17:00");

        assertThat(entry.getDetails()).isEqualTo("Dacia Logan\nCall after 17:00");
    }

    @Test
    void anImportWithoutRemindedKeepsTheFlagAndItsTime() {
        DataEntry entry = importedOn(LocalDate.of(2025, 12, 2));
        entry.setReminded(true);
        Instant remindedAt = entry.getRemindedAt();

        entry.importCSV(importRow(null));

        assertThat(entry.isReminded()).isTrue();
        assertThat(entry.getRemindedAt()).isEqualTo(remindedAt);
    }

    @Test
    void anImportWithANewInspectionDateStartsANewReminderCycle() {
        DataEntry entry = importedOn(LocalDate.of(2024, 12, 2));
        entry.setReminded(true);
        DataEntryCSV row = importRow(null);
        // The file still says TRUE from the last cycle, as in an exported file with a changed date
        row.setReminded(true);

        entry.importCSV(row);

        assertThat(entry.isReminded()).isFalse();
        assertThat(entry.getRemindedAt()).isNull();
    }

    @Test
    void anImportWithTheSameDateTakesRemindedFromTheFile() {
        DataEntry entry = importedOn(LocalDate.of(2025, 12, 2));
        DataEntryCSV row = importRow(null);
        row.setReminded(true);

        entry.importCSV(row);

        assertThat(entry.isReminded()).isTrue();
    }

    @Test
    void anImportWithFalseDoesNotClearAStoredTrue() {
        // An export made before the phone app sent its SMS still says FALSE
        DataEntry entry = importedOn(LocalDate.of(2025, 12, 2));
        entry.setReminded(true);
        DataEntryCSV row = importRow(null);
        row.setReminded(false);

        entry.importCSV(row);

        assertThat(entry.isReminded()).isTrue();
    }

    @Test
    void aNewVehicleTakesTrueFromTheFile() {
        // For example a backup file imported into an empty database
        DataEntry entry = new DataEntry();
        DataEntryCSV row = importRow(null);
        row.setReminded(true);

        entry.importCSV(row);

        assertThat(entry.isReminded()).isTrue();
    }

    /** A stored vehicle with this inspection date (importRow uses 2 Dec 2025). */
    private static DataEntry importedOn(LocalDate date) {
        DataEntry entry = new DataEntry();
        entry.setId(7L);
        entry.setTag("BH 12 KLM");
        entry.setDate(date);
        entry.setDuration(12);
        return entry;
    }

    @Test
    void anImportWithoutDetailsKeepsTheExistingDetails() {
        DataEntry entry = expiringIn(5);
        entry.setDetails("Old note");

        entry.importCSV(importRow(null));
        assertThat(entry.getDetails()).isEqualTo("Old note");

        entry.importCSV(importRow("New note"));
        assertThat(entry.getDetails()).isEqualTo("New note");
    }
}
