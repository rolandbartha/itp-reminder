package net.rolibrt.itp_reminder.controllers;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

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

    /** The error dispatch: the container forwards to /error and keeps the raw URI of the failed request. */
    private static MockHttpServletRequest errorDispatch(String contextPath, String failedUri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", contextPath + "/error");
        request.setContextPath(contextPath);
        request.setAttribute(RequestDispatcher.ERROR_REQUEST_URI, failedUri);
        return request;
    }

    @ParameterizedTest
    @CsvSource({
            "'', /api/update, /api/update",
            "'', /%61pi/entries, /api/entries",
            "'', /%61%70%69, /api",
            "'', /api;jsessionid=1/update, /api/update",
            "'', /entries/edit/%31, /entries/edit/1",
            "/app, /app/%61pi/entries, /api/entries"})
    void theFailedPathIsDecodedAsTheRequestPathIsDecoded(String contextPath, String failedUri, String path) {
        assertThat(CustomErrorController.failedPath(errorDispatch(contextPath, failedUri))).isEqualTo(path);
    }

    @Test
    void aRequestThatIsNoErrorDispatchHasNoFailedPath() {
        assertThat(CustomErrorController.failedPath(new MockHttpServletRequest("GET", "/error"))).isNull();
    }
}
