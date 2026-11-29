package net.rolibrt.itp_reminder.display;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.text.MessageFormat;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class RomanianPluralsTest {

    private static final Locale ROMANIAN = Locale.forLanguageTag("ro");

    @ParameterizedTest
    @CsvSource({"0, false", "1, false", "2, false", "19, false", "20, true", "99, true", "100, true", "101, false",
            "119, false", "120, true", "200, true", "1000, true", "1001, false", "1019, false", "1020, true"})
    void deStandsBeforeTheNounWhenTheLastTwoDigitsAre00Or20To99(long number, boolean takesDe) {
        assertThat(RomanianPlurals.takesDe(number)).isEqualTo(takesDe);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "1   | un vehicul",
            "2   | 2 vehicule",
            "19  | 19 vehicule",
            "20  | 20 de vehicule",
            "100 | 100 de vehicule",
            "101 | 101 vehicule",
            "119 | 119 vehicule",
            "120 | 120 de vehicule"})
    void aRomanianChoiceFormatUsesTheRightForm(long number, String expected) {
        MessageFormat format = RomanianPlurals.apply(new MessageFormat(
                "{0,choice,0#niciun vehicul|1#un vehicul|1<{0} vehicule|19<{0} de vehicule}", ROMANIAN));

        assertThat(format.format(new Object[]{number})).isEqualTo(expected);
    }

    @Test
    void anIntArgumentAndOtherArgumentsWorkTheSameWay() {
        MessageFormat format = RomanianPlurals.apply(
                new MessageFormat("{1}: {0,choice,1#o zi|1<{0} zile|19<{0} de zile}", ROMANIAN));

        assertThat(format.format(new Object[]{101, "Expiră"})).isEqualTo("Expiră: 101 zile");
        assertThat(format.format(new Object[]{120, "Expiră"})).isEqualTo("Expiră: 120 de zile");
    }

    @Test
    void aPlainChoiceFormatGives101DeWhichIsWrong() {
        // Why the helper exists: ChoiceFormat picks by ranges only
        assertThat(new MessageFormat("{0,choice,1#o zi|1<{0} zile|19<{0} de zile}", ROMANIAN).format(new Object[]{101}))
                .isEqualTo("101 de zile");
    }

    @Test
    void numbersThatAreNotWholeOrBelow20AreNotChanged() {
        assertThat(RomanianPlurals.choiceNumber(1.5)).isEqualTo(1.5);
        assertThat(RomanianPlurals.choiceNumber(101.5)).isEqualTo(101.5);
        assertThat(RomanianPlurals.choiceNumber(7)).isEqualTo(7);
        assertThat(RomanianPlurals.choiceNumber(-101)).isEqualTo(-101);
        assertThat(RomanianPlurals.choiceNumber(Double.POSITIVE_INFINITY)).isEqualTo(Double.POSITIVE_INFINITY);
    }

    @Test
    void theMessageSourceAppliesTheRuleOnlyToRomanian() {
        PluralMessageSource messages = new PluralMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);

        assertThat(messages.getMessage("entries.count", new Object[]{101}, ROMANIAN)).isEqualTo("101 vehicule");
        assertThat(messages.getMessage("entries.count", new Object[]{120}, ROMANIAN)).isEqualTo("120 de vehicule");
        assertThat(messages.getMessage("entries.count", new Object[]{101}, Locale.ENGLISH)).isEqualTo("101 vehicles");
    }
}
