package net.rolibrt.itp_reminder.dtos;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DataEntryListDtoTest {

    private static DataEntryListDto expiringIn(int days, boolean soon) {
        LocalDate expiry = LocalDate.now().plusDays(days);
        return new DataEntryListDto(1L, "+40700000000", "BH 12 KLM", expiry.minusMonths(12), expiry, "admin",
                false, days < 0, soon, null, null);
    }

    @Test
    void daysLeftCountsFromToday() {
        assertThat(expiringIn(0, true).getDaysLeft()).isZero();
        assertThat(expiringIn(4, true).getDaysLeft()).isEqualTo(4);
        assertThat(expiringIn(-3, false).getDaysLeft()).isEqualTo(-3);
    }

    @Test
    void monthsLeftAreWholeMonths() {
        DataEntryListDto inSevenMonths = new DataEntryListDto(1L, "", "T", LocalDate.now(),
                LocalDate.now().plusMonths(7).plusDays(3), "", false, false, false, null, null);

        assertThat(inSevenMonths.getMonthsLeft()).isEqualTo(7);
    }

    @Test
    void theToneShowsHowUrgentTheVehicleIs() {
        assertThat(expiringIn(-3, false).getTone()).isEqualTo("danger");
        assertThat(expiringIn(0, true).getTone()).isEqualTo("danger");
        assertThat(expiringIn(4, true).getTone()).isEqualTo("warn");
        assertThat(expiringIn(60, false).getTone()).isEqualTo("ok");
    }

    @Test
    void thePageOnlyValuesAreNotInThePhoneApi() throws Exception {
        String json = new ObjectMapper().registerModule(new JavaTimeModule()).writeValueAsString(expiringIn(4, true));

        assertThat(json).contains("\"tag\"", "\"soon\"").doesNotContain("daysLeft", "monthsLeft", "tone");
    }
}
