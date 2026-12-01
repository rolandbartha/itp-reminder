package net.rolibrt.itp_reminder.templates;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.models.WebUser;
import net.rolibrt.itp_reminder.repositories.WebUserRepository;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The shared badges and main menu links render the same markup as before they were fragments. */
class SharedFragmentsIT extends IntegrationTest {

    private static final Cookie CLASSIC = new Cookie("design", "classic");
    private static final Pattern STATE_BADGE = Pattern.compile("class=\"badge bg-(success|danger|warning|secondary)\"");

    @Autowired
    private WebUserRepository users;

    /** The page as the admin sees it. */
    private String page(MockHttpServletRequestBuilder request) throws Exception {
        return send(request.with(loggedInAs(data.admin())));
    }

    /** The page as the request is: anonymous, or with the user it was given. */
    private String send(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Accept-Language", "en"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** The table row that shows "text" in a cell of its own. */
    private static String row(String html, String text) {
        int cell = html.indexOf(">" + text + "<");
        assertThat(cell).as(text).isPositive();
        return html.substring(html.lastIndexOf("<tr", cell), html.indexOf("</tr>", cell));
    }

    private static long stateBadges(String row) {
        return STATE_BADGE.matcher(row).results().count();
    }

    @Test
    void theClassicVehicleBadgesShowTheStatusAndTheReminder() throws Exception {
        data.entryExpiringIn("GONE", -3, false);
        data.entryExpiringIn("SOON", 4, false);
        data.entryExpiringIn("LATER", 90, true);

        String list = page(get("/entries").cookie(CLASSIC));
        String home = page(get("/home").cookie(CLASSIC));

        for (String html : List.of(list, home)) {
            assertThat(row(html, "GONE")).containsPattern(
                    "<td>\\s*<span class=\"badge bg-danger\">No</span>\\s*</td>\\s*<td>\\s*<span class=\"badge bg-danger\">Expired</span>\\s*</td>");
            assertThat(row(html, "SOON")).containsPattern(
                    "<td>\\s*<span class=\"badge bg-danger\">No</span>\\s*</td>\\s*<td>\\s*<span class=\"badge bg-warning\">Expiring</span>\\s*</td>");
            assertThat(stateBadges(row(html, "GONE"))).isEqualTo(2);
            assertThat(stateBadges(row(html, "SOON"))).isEqualTo(2);
        }
        // Home shows only the vehicles that need a reminder
        assertThat(row(list, "LATER")).containsPattern(
                "<td>\\s*<span class=\"badge bg-success\">Yes</span>\\s*</td>\\s*<td>\\s*<span class=\"badge bg-success\">Valid</span>\\s*</td>");
        assertThat(stateBadges(row(list, "LATER"))).isEqualTo(2);
        assertThat(home).doesNotContain(">LATER<");
    }

    @Test
    void theClassicUserBadgesShowWhetherTheAccountIsClosedAndLocked() throws Exception {
        data.user("ion", Role.MODERATOR);
        WebUser vlad = data.user("vlad", Role.MODERATOR);
        vlad.setClosed(true);
        vlad.setLocked(true);
        users.save(vlad);

        String list = page(get("/users").cookie(CLASSIC));

        assertThat(row(list, "ion")).containsPattern(
                "<td>\\s*<span class=\"badge bg-success\">Active</span>\\s*</td>\\s*<td>\\s*<span class=\"badge bg-success\">Unlocked</span>\\s*</td>");
        assertThat(row(list, "vlad")).containsPattern(
                "<td>\\s*<span class=\"badge bg-danger\">Closed</span>\\s*</td>\\s*<td>\\s*<span class=\"badge bg-danger\">Locked</span>\\s*</td>");
        assertThat(stateBadges(row(list, "ion"))).isEqualTo(2);
        assertThat(stateBadges(row(list, "vlad"))).isEqualTo(2);
    }

    @Test
    void theNewMenuShowsAnAdminEveryLinkAndMarksTheSectionOfThePage() throws Exception {
        // The vehicle form is in the vehicles section, so "Vehicles" is the active link
        String html = page(get("/entries/add"));

        assertThat(html).containsPattern("<ul class=\"navbar-nav gap-lg-1 me-auto\">\\s*"
                + "<li class=\"nav-item\">\\s*<a class=\"nav-link\" href=\"/home\">Home</a>\\s*</li>\\s*"
                + "<li class=\"nav-item\">\\s*<a class=\"nav-link active\" href=\"/entries\" aria-current=\"page\">Vehicles</a>\\s*</li>\\s*"
                + "<li class=\"nav-item\">\\s*<a class=\"nav-link\" href=\"/users\">Users</a>\\s*</li>\\s*"
                + "<li class=\"nav-item\">\\s*<a class=\"nav-link\" href=\"/admin/settings\">Settings</a>\\s*</li>\\s*</ul>");
    }

    @Test
    void theClassicMenuShowsAnAdminEveryLink() throws Exception {
        String html = page(get("/home").cookie(CLASSIC));

        assertThat(html).containsPattern("<nav class=\"nav\">\\s*"
                + "<a class=\"nav-link px-2 text-dark\" href=\"/home\">Home</a>\\s*"
                + "<a class=\"nav-link px-2 text-dark\" href=\"/entries\">Data Entries</a>\\s*"
                + "<a class=\"nav-link px-2 text-dark\" href=\"/users\">Users</a>\\s*"
                + "<a class=\"nav-link px-2 text-dark\" href=\"/admin/settings\">Settings</a>\\s*</nav>");
    }

    @Test
    void aModeratorSeesOnlyHomeAndVehiclesInBothDesigns() throws Exception {
        WebUser maria = data.user("maria", Role.MODERATOR);

        String clarity = send(get("/home").with(loggedInAs(maria)));
        String classic = send(get("/home").with(loggedInAs(maria)).cookie(CLASSIC));

        assertThat(clarity).containsPattern("<ul class=\"navbar-nav gap-lg-1 me-auto\">\\s*"
                + "<li class=\"nav-item\">\\s*<a class=\"nav-link active\" href=\"/home\" aria-current=\"page\">Home</a>\\s*</li>\\s*"
                + "<li class=\"nav-item\">\\s*<a class=\"nav-link\" href=\"/entries\">Vehicles</a>\\s*</li>\\s*</ul>");
        assertThat(classic).containsPattern("<nav class=\"nav\">\\s*"
                + "<a class=\"nav-link px-2 text-dark\" href=\"/home\">Home</a>\\s*"
                + "<a class=\"nav-link px-2 text-dark\" href=\"/entries\">Data Entries</a>\\s*</nav>");
        for (String html : List.of(clarity, classic)) {
            assertThat(html).doesNotContain("href=\"/users\"", "href=\"/admin/settings\"");
        }
    }

    @Test
    void theLoginPageHasNoMenuLinks() throws Exception {
        for (String html : List.of(send(get("/login")), send(get("/login").cookie(CLASSIC)))) {
            assertThat(html).doesNotContain("nav-link", "nav-item");
        }
    }
}
