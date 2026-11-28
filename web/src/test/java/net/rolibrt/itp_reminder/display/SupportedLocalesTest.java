package net.rolibrt.itp_reminder.display;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class SupportedLocalesTest {

    private static Locale fromBrowser(String acceptLanguage) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (acceptLanguage != null) {
            request.addHeader("Accept-Language", acceptLanguage);
        }
        return SupportedLocales.fromBrowser(request);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "ro-RO,ro;q=0.9,en-US;q=0.8 | ro",
            "hu-HU                      | hu",
            "en-GB,en;q=0.9             | en",
            "de-DE,hu;q=0.5             | hu",
            "de-DE,fr;q=0.8             | en",
            "en;q=0.2,ro;q=0.9          | ro"})
    void theDeviceLanguageIsUsedWhenTheAppHasIt(String acceptLanguage, String expected) {
        assertThat(fromBrowser(acceptLanguage).getLanguage()).isEqualTo(expected);
    }

    @Test
    void withoutAUsableBrowserLanguageTheAppIsInEnglish() {
        assertThat(fromBrowser(null)).isEqualTo(Locale.ENGLISH);
        assertThat(fromBrowser("  ")).isEqualTo(Locale.ENGLISH);
        assertThat(fromBrowser(";;;q=abc")).isEqualTo(Locale.ENGLISH);
    }

    @Test
    void onlyTheThreeLanguagesAreParsed() {
        assertThat(SupportedLocales.parse("ro")).contains(SupportedLocales.ROMANIAN);
        assertThat(SupportedLocales.parse("hu")).contains(SupportedLocales.HUNGARIAN);
        assertThat(SupportedLocales.parse("en")).contains(SupportedLocales.ENGLISH);
        assertThat(SupportedLocales.parse("de")).isEmpty();
        assertThat(SupportedLocales.parse("RO")).isEmpty();
        assertThat(SupportedLocales.parse(null)).isEmpty();
    }
}
