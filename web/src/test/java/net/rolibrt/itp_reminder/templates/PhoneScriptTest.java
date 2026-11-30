package net.rolibrt.itp_reminder.templates;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** The phone field starts with Romania and sends nothing about the visitor to another service. */
class PhoneScriptTest {

    @Test
    void thePhoneFieldStartsWithRomaniaWithoutALookupByIpAddress() throws IOException {
        String script = new ClassPathResource("static/js/phone.js").getContentAsString(StandardCharsets.UTF_8);

        assertThat(script).contains("const COUNTRY = 'ro';", "initialCountry: COUNTRY", "preferredCountries: [COUNTRY]")
                .doesNotContain("geoIpLookup", "fetch(", "initialCountry: 'auto'");
    }

    @Test
    void theCountryNamesAreInThePageLanguageExceptOnEnglishPages() throws IOException {
        String script = new ClassPathResource("static/js/phone.js").getContentAsString(StandardCharsets.UTF_8);

        // The browser names every country of the library's list; English pages keep the library's names
        assertThat(script).contains("const lang = document.documentElement.lang;", "lang === 'en'",
                "new Intl.DisplayNames([lang], { type: 'region', fallback: 'none' })",
                "window.intlTelInputGlobals.getCountryData()",
                // Old browsers without Intl.DisplayNames keep the English names instead of an error
                "!Intl.DisplayNames",
                // In the order of the page language; the localizedCountries option sorts by character codes
                "countries.sort((a, b) => a.name.localeCompare(b.name, lang))")
                .doesNotContain("localizedCountries:", "iti__country-list");
        // The library reads its country data when the field is made, so the names change before that,
        // also on phones (where the list is in a box at the end of <body>, outside the field's box)
        assertThat(script.indexOf("translateCountries();")).isPositive()
                .isLessThan(script.indexOf("window.intlTelInput(input, {"));
    }
}
