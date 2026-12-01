package net.rolibrt.itp_reminder.dtos;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** The JSON body of an error of the phone API. */
class ApiErrorTest {

    @Test
    void theErrorIsTheStandardTextOfTheStatus() {
        assertThat(ApiError.of(400)).isEqualTo(new ApiError("Bad Request", 400));
        assertThat(ApiError.of(404)).isEqualTo(new ApiError("Not Found", 404));
        assertThat(ApiError.of(405)).isEqualTo(new ApiError("Method Not Allowed", 405));
        assertThat(ApiError.of(500)).isEqualTo(new ApiError("Internal Server Error", 500));
    }

    @Test
    void aStatusWithoutAStandardTextIsAnError() {
        assertThat(ApiError.of(499)).isEqualTo(new ApiError("Error", 499));
    }

    @Test
    void theJsonHasOnlyTheErrorAndTheStatus() throws Exception {
        assertThat(new ObjectMapper().writeValueAsString(ApiError.of(404))).isEqualTo("{\"error\":\"Not Found\",\"status\":404}");
    }
}
