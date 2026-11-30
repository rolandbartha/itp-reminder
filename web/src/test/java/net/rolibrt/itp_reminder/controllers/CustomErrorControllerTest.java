package net.rolibrt.itp_reminder.controllers;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** Which failed paths get the JSON error of the phone API in place of an HTML error page. */
class CustomErrorControllerTest {

    @ParameterizedTest
    @ValueSource(strings = {"/api", "/api/", "/api/entries", "/api/update", "/api/no/such/path"})
    void thePathsOfThePhoneApiGetJson(String path) {
        assertThat(CustomErrorController.isApiPath(path)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/entries", "/apiary", "/api-docs", "/entries/api", "/API/entries", "api/entries"})
    void theOtherPathsGetAPage(String path) {
        assertThat(CustomErrorController.isApiPath(path)).isFalse();
    }
}
