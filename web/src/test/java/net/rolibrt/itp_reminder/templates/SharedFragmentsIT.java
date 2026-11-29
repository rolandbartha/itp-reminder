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

/** The badges of the classic lists render the same markup on every page that uses them. */
class SharedFragmentsIT extends IntegrationTest {

    private static final Cookie CLASSIC = new Cookie("design", "classic");
    private static final Pattern STATE_BADGE = Pattern.compile("class=\"badge bg-(success|danger|warning|secondary)\"");

    @Autowired
    private WebUserRepository users;

    private String page(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(loggedInAs(data.admin())).header("Accept-Language", "en"))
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
}
