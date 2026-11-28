package net.rolibrt.itp_reminder.support;

import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/**
 * Base class for integration tests: the whole application with security, a real MariaDB, the
 * embedded server on a random port, {@link MockMvc} and a real HTTP client. Keep the annotations
 * identical in every subclass, so Spring can reuse one application context (and one database
 * container) for all of them.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestData.class})
@Tag("integration")
public abstract class IntegrationTest {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected TestData data;

    /** Real HTTP requests, for what MockMvc does not run: error pages, compression, response headers. */
    @Autowired
    protected TestRestTemplate http;

    @BeforeEach
    void resetDatabase() {
        data.reset();
    }

    /** Runs a MockMvc request as this user, without the login form. */
    protected static RequestPostProcessor loggedInAs(WebUser user) {
        return user(user.getUsername()).roles(user.getRoles().stream().map(Role::name).toArray(String[]::new));
    }
}
