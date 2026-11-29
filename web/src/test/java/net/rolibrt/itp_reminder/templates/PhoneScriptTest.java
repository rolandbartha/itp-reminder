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
}
