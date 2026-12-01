package net.rolibrt.itp_reminder.support;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/**
 * Base class for integration tests: the whole application with security, a real MariaDB, the
 * embedded server on a random port, {@link MockMvc}, a plain HTTP client and a password encoder that a test
 * can stop ({@link HoldablePasswordEncoder}). Keep the annotations
 * identical in every subclass, so Spring can reuse one application context (and one database
 * container) for all of them.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestData.class, HoldablePasswordEncoder.Config.class})
@Tag("integration")
public abstract class IntegrationTest {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected TestData data;

    @LocalServerPort
    private int port;

    @BeforeEach
    void resetDatabase() {
        data.reset();
    }

    /** Runs a MockMvc request as this user, without the login form. */
    protected static RequestPostProcessor loggedInAs(WebUser user) {
        return user(user.getUsername()).roles(user.getRoles().stream().map(Role::name).toArray(String[]::new));
    }

    /**
     * A request to the embedded server, for what MockMvc does not run: the servlet container's
     * error pages, compression and response headers.
     */
    protected HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
    }

    /** Sends a real HTTP request. Redirects are not followed and the body is not decompressed. */
    protected HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
