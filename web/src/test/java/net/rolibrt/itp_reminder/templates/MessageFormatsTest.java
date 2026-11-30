package net.rolibrt.itp_reminder.templates;

import net.rolibrt.itp_reminder.config.MessagesConfig;
import net.rolibrt.itp_reminder.display.SupportedLocales;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.context.MessageSourceProperties;
import org.springframework.context.MessageSource;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** The texts with numbers: the plural forms differ in English, Romanian and Hungarian. */
class MessageFormatsTest {

    private static final MessageSource MESSAGES;

    static {
        // The message source of the application, with the settings of application.properties
        MessageSourceProperties settings = new MessageSourceProperties();
        settings.setFallbackToSystemLocale(false);
        MESSAGES = new MessagesConfig().messageSource(settings);
    }

    private static String text(String language, String key, Object... args) {
        Locale locale = SupportedLocales.parse(language).orElseThrow();
        return MESSAGES.getMessage(key, args, locale);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "en | expiry.daysLeft         | 1  | 1 day",
            "en | expiry.daysLeft         | 4  | 4 days",
            "en | expiry.monthsLeft       | 1  | 1 month",
            "en | expiry.expiredDaysAgo   | 3  | Expired 3 days ago",
            "en | expiry.expiredMonthsAgo | 1  | Expired 1 month ago",
            "ro | expiry.daysLeft         | 1  | o zi",
            "ro | expiry.daysLeft         | 4  | 4 zile",
            "ro | expiry.daysLeft         | 19 | 19 zile",
            "ro | expiry.daysLeft         | 20 | 20 de zile",
            "ro | expiry.monthsLeft       | 27 | 27 de luni",
            "ro | expiry.expiredDaysAgo   | 1  | Expirat de o zi",
            "ro | expiry.expiredDaysAgo   | 13 | Expirat de 13 zile",
            "hu | expiry.daysLeft         | 4  | 4 nap",
            "hu | expiry.monthsLeft       | 7  | 7 hónap",
            "hu | expiry.expiredDaysAgo   | 3  | Lejárt 3 napja",
            "en | twofa.trustDevice       | 0  | Trust this device for 0 days",
            "en | twofa.trustDevice       | 7  | Trust this device for 7 days",
            "ro | twofa.trustDevice       | 7  | Ai încredere în acest dispozitiv pentru 7 zile",
            // Romanian "de" goes by the last two digits: 101 zile, 120 de zile
            "ro | expiry.monthsLeft       | 101 | 101 luni",
            "ro | expiry.expiredMonthsAgo | 112 | Expirat de 112 luni",
            "ro | expiry.expiredMonthsAgo | 120 | Expirat de 120 de luni",
            "ro | twofa.trustDevice       | 101 | Ai încredere în acest dispozitiv pentru 101 zile",
            "ro | twofa.trustDevice       | 365 | Ai încredere în acest dispozitiv pentru 365 de zile"})
    void daysAndMonthsUseTheRightPluralForm(String language, String key, long number, String expected) {
        assertThat(text(language, key, number)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "en | 0   | no vehicles",
            "en | 1   | 1 vehicle",
            "en | 101 | 101 vehicles",
            "ro | 0   | niciun vehicul",
            "ro | 1   | un vehicul",
            "ro | 2   | 2 vehicule",
            "ro | 19  | 19 vehicule",
            "ro | 20  | 20 de vehicule",
            "ro | 100 | 100 de vehicule",
            "ro | 101 | 101 vehicule",
            "ro | 119 | 119 vehicule",
            "ro | 120 | 120 de vehicule",
            "hu | 101 | 101 jármű"})
    void theVehicleCountUsesTheRightPluralForm(String language, long count, String expected) {
        assertThat(text(language, "entries.count", count)).isEqualTo(expected);
    }

    @Test
    void theHomeSubtitleShowsTheDateAndTheLastDayOfTheReminderWindow() {
        // The last day is the date, not a number of days: a number hid that the window is reminder_days + 1
        assertThat(text("en", "home.subtitle", "Sunday, 29 November 2026", "10 Dec 2026"))
                .isEqualTo("Sunday, 29 November 2026 · reminder window: until 10 Dec 2026");
        assertThat(text("ro", "home.subtitle", "duminică, 29 noiembrie 2026", "10 dec. 2026"))
                .isEqualTo("duminică, 29 noiembrie 2026 · fereastra de reamintire: până la 10 dec. 2026");
        assertThat(text("hu", "home.subtitle", "2026. november 29., vasárnap", "2026. dec. 10."))
                .isEqualTo("2026. november 29., vasárnap · emlékeztetési időszak vége: 2026. dec. 10.");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // English is day first, as the date fields (dd/mm/yyyy) and the new design: not "September 30, 2025"
            "en | format.dateLong | 30 September 2025",
            "en | format.dateTime | 30 September 2025, 14:05",
            "ro | format.dateLong | 30 septembrie 2025",
            "ro | format.dateTime | 30 septembrie 2025, 14:05",
            "hu | format.dateLong | 2025. szeptember 30.",
            "hu | format.dateTime | 2025. szeptember 30. 14:05"})
    void theClassicDatesUseTheDateOrderOfThePageLanguage(String language, String key, String expected) {
        Locale locale = SupportedLocales.parse(language).orElseThrow();
        DateTimeFormatter format = DateTimeFormatter.ofPattern(MESSAGES.getMessage(key, null, locale), locale);

        assertThat(format.format(LocalDateTime.of(2025, 9, 30, 14, 5))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "en | © 2026 Roland-Mark Bartha. All rights reserved.",
            "ro | © 2026 Roland-Mark Bartha. Toate drepturile rezervate.",
            "hu | © 2026 Roland-Mark Bartha. Minden jog fenntartva."})
    void theFooterShowsTheYearItIsGivenWithoutAThousandsSeparator(String language, String expected) {
        // The footer passes the year as a number (#temporals.year); a plain {0} would write 2,026 or 2.026
        assertThat(text(language, "footer.copyright", 2026)).isEqualTo(expected);
    }

    @Test
    void theHungarianDateProblemOfTheImportUsesTheInformalYou() {
        assertThat(text("hu", "import.problem.badDate", "31.02.2025"))
                .isEqualTo("A(z) „31.02.2025” nem dátum. Használd az év-hónap-nap formátumot, például 2025-12-02.");
    }

    @Test
    void aTextWithoutATranslationFallsBackToEnglishNotToTheServerLanguage() {
        Locale german = Locale.GERMAN;

        assertThat(MESSAGES.getMessage("expiry.today", null, german)).isEqualTo("Today");
    }
}
