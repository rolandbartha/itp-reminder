package net.rolibrt.itp_reminder.templates;

import jakarta.servlet.http.Cookie;
import net.rolibrt.itp_reminder.models.Role;
import net.rolibrt.itp_reminder.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The vehicle and user lists in both designs: the sort, page and chip links keep the filters. */
class ListPagesIT extends IntegrationTest {

    private static final Cookie CLASSIC = new Cookie("design", "classic");
    private static final LocalDate INSPECTED = LocalDate.of(2025, 12, 2);

    private String page(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(loggedInAs(data.admin())).header("Accept-Language", "en"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static MockHttpServletRequestBuilder search(String path, String... params) {
        MockHttpServletRequestBuilder request = get(path);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return request;
    }

    // The start of each kind of link; the href value is the first group. Attributes can be on several lines.
    private static final String CLASSIC_SORT = "<a href=\"([^\"]*)\"\\s+class=\"text-white";
    private static final String CLASSIC_PAGE = "<a class=\"page-link\"\\s+href=\"([^\"]*)\"";
    private static final String SORT = "<a class=\"sort-link\"\\s+href=\"([^\"]*)\"";
    private static final String CHIP = "<a class=\"chip[^\"]*\"\\s+href=\"([^\"]*)\"";

    /** The href values of one kind of link, in page order. */
    private static List<String> links(String html, String link) {
        Matcher href = Pattern.compile(link).matcher(html);
        List<String> links = new ArrayList<>();
        while (href.find()) {
            links.add(HtmlUtils.htmlUnescape(href.group(1)));
        }
        return links;
    }

    /** The query parameters of a link as the server reads them. */
    private static Map<String, String> query(String link) {
        Map<String, String> query = new LinkedHashMap<>();
        UriComponentsBuilder.fromUriString(link).build().getQueryParams().forEach((name, values) ->
                query.put(name, URLDecoder.decode(values.get(0) == null ? "" : values.get(0), StandardCharsets.UTF_8)));
        return query;
    }

    private static Map<String, String> params(String... nameValuePairs) {
        Map<String, String> params = new LinkedHashMap<>();
        for (int i = 0; i < nameValuePairs.length; i += 2) {
            params.put(nameValuePairs[i], nameValuePairs[i + 1]);
        }
        return params;
    }

    private void vehicles(int count) {
        for (int i = 1; i <= count; i++) {
            data.entry(String.format("BH %02d", i), INSPECTED, 12, true);
        }
    }

    @Test
    void theClassicVehicleListKeepsTheFiltersInItsSortAndPageLinks() throws Exception {
        vehicles(25);
        Map<String, String> filters = params("size", "10", "phone", "+40700", "tag", "BH", "fromDate", "2025-01-01",
                "toDate", "2026-12-31", "reminded", "true");
        Map<String, String> sorted = new LinkedHashMap<>(filters);
        sorted.putAll(params("sortBy", "tag", "direction", "asc"));

        String html = page(search("/entries/search", "size", "10", "phone", "+40700", "tag", "BH", "fromDate", "2025-01-01",
                "toDate", "2026-12-31", "reminded", "true", "sortBy", "tag", "direction", "asc", "page", "2").cookie(CLASSIC));

        List<String> sortLinks = links(html, CLASSIC_SORT);
        assertThat(sortLinks).hasSize(4).allSatisfy(link -> {
            assertThat(link).startsWith("/entries/search?");
            assertThat(query(link)).containsAllEntriesOf(filters).containsEntry("page", "0");
        });
        assertThat(sortLinks).extracting(link -> query(link).get("sortBy") + " " + query(link).get("direction"))
                .containsExactly("id asc", "tag desc", "date asc", "reminded asc");

        List<String> pageLinks = links(html, CLASSIC_PAGE);
        assertThat(pageLinks).allSatisfy(link -> {
            assertThat(link).startsWith("/entries/search?");
            assertThat(query(link)).containsAllEntriesOf(sorted);
        });
        // Previous, pages 1 to 3, next
        assertThat(pageLinks).extracting(link -> query(link).get("page")).containsExactly("1", "1", "2", "3", "3");
        // "+" is encoded, else the server would read it as a space
        assertThat(html).contains("phone=%2B40700").doesNotContain("phone=+40700");
    }

    @Test
    void theNewVehicleListKeepsTheFiltersInItsChipAndSortLinks() throws Exception {
        Map<String, String> filters = params("query", "BH", "reminded", "false", "fromDate", "2025-01-01",
                "toDate", "2026-12-31", "size", "25");

        String html = page(search("/entries/search", "query", "BH", "status", "expiring", "reminded", "false",
                "fromDate", "2025-01-01", "toDate", "2026-12-31", "size", "25", "sortBy", "expiryDate", "direction", "asc"));

        List<String> chipLinks = links(html, CHIP);
        assertThat(chipLinks).allSatisfy(link -> assertThat(query(link)).containsAllEntriesOf(filters)
                .containsEntry("sortBy", "expiryDate").containsEntry("direction", "asc").doesNotContainKey("page"));
        assertThat(chipLinks).extracting(link -> query(link).get("status")).containsExactly("", "expiring", "expired", "valid");

        List<String> sortLinks = links(html, SORT);
        assertThat(sortLinks).allSatisfy(link -> assertThat(query(link)).containsAllEntriesOf(filters)
                .containsEntry("status", "expiring").doesNotContainKey("page"));
        assertThat(sortLinks).extracting(link -> query(link).get("sortBy") + " " + query(link).get("direction"))
                .containsExactly("tag asc", "date asc", "expiryDate desc", "reminded asc");
    }

    @Test
    void theClassicUsersListKeepsTheFiltersAndTheRoleInItsSortAndPageLinks() throws Exception {
        for (int i = 1; i <= 12; i++) {
            data.user(String.format("ion%02d", i), Role.MODERATOR);
        }
        // Matches every filter but the role
        data.user("ionadmin", Role.ADMIN);
        Map<String, String> filters = params("size", "5", "username", "ion", "email", "example", "role", "MODERATOR",
                "closed", "false", "locked", "false");

        String html = page(search("/users/search", "size", "5", "username", "ion", "email", "example", "role", "MODERATOR",
                "closed", "false", "locked", "false", "sortBy", "username", "direction", "desc", "page", "2").cookie(CLASSIC));

        List<String> sortLinks = links(html, CLASSIC_SORT);
        assertThat(sortLinks).allSatisfy(link -> assertThat(query(link)).containsAllEntriesOf(filters).containsEntry("page", "0"));
        assertThat(sortLinks).extracting(link -> query(link).get("sortBy") + " " + query(link).get("direction"))
                .containsExactly("id asc", "username asc", "email asc", "closed asc", "locked asc");

        List<String> pageLinks = links(html, CLASSIC_PAGE);
        assertThat(pageLinks).allSatisfy(link -> assertThat(query(link)).containsAllEntriesOf(filters)
                .containsEntry("sortBy", "username").containsEntry("direction", "desc"));
        assertThat(pageLinks).extracting(link -> query(link).get("page")).containsExactly("1", "1", "2", "3", "3");

        // Following the links keeps the admin out: the role filter stays
        List<String> followed = new ArrayList<>(sortLinks);
        followed.addAll(pageLinks);
        for (String link : followed) {
            assertThat(page(get(URI.create(link)).cookie(CLASSIC))).as(link).contains("ion0").doesNotContain(">ionadmin<");
        }
    }

    @Test
    void theNewUsersListKeepsTheFiltersInItsSortLinks() throws Exception {
        Map<String, String> filters = params("username", "ion", "email", "example", "role", "MODERATOR",
                "closed", "false", "locked", "true", "size", "25");

        String html = page(search("/users/search", "username", "ion", "email", "example", "role", "MODERATOR",
                "closed", "false", "locked", "true", "size", "25", "sortBy", "locked", "direction", "asc"));

        List<String> sortLinks = links(html, SORT);
        assertThat(sortLinks).allSatisfy(link -> {
            assertThat(link).startsWith("/users/search?");
            assertThat(query(link)).containsAllEntriesOf(filters).doesNotContainKey("page");
        });
        assertThat(sortLinks).extracting(link -> query(link).get("sortBy") + " " + query(link).get("direction"))
                .containsExactly("username asc", "locked desc");
    }

    @Test
    void theSearchFormsHaveNoFormTokenSoItDoesNotShowInTheUrl() throws Exception {
        vehicles(1);
        for (String url : new String[]{"/entries", "/entries/search?status=expiring", "/users"}) {
            for (Cookie design : new Cookie[]{new Cookie("design", "clarity"), CLASSIC}) {
                String html = page(get(url).cookie(design));
                int start = html.lastIndexOf("<form", html.indexOf("id=\"searchForm\""));
                String searchForm = html.substring(start, html.indexOf("</form>", start));

                // The POST forms of the page have the token, the GET search form does not
                assertThat(html).as(url + " " + design.getValue()).contains("name=\"_csrf\"");
                assertThat(searchForm).as(url + " " + design.getValue()).contains("method=\"get\"").doesNotContain("_csrf");
            }
        }
    }

    @Test
    void theListsWithoutAQueryLinkToTheSearchWithTheDefaultValues() throws Exception {
        vehicles(1);
        // The same links as before the refactoring, copied from the rendered pages; the classic
        // users links also keep the role now (empty here)
        assertThat(page(get("/entries").cookie(CLASSIC)))
                .contains("href=\"/entries/search?size=50&amp;phone=&amp;tag=&amp;fromDate=&amp;toDate=&amp;reminded=&amp;sortBy=tag&amp;direction=asc&amp;page=0\"")
                .contains("href=\"/entries/search?size=50&amp;phone=&amp;tag=&amp;fromDate=&amp;toDate=&amp;reminded=&amp;sortBy=id&amp;direction=asc&amp;page=1\"");
        assertThat(page(get("/entries")))
                .contains("href=\"/entries/search?query=&amp;status=expired&amp;reminded=&amp;fromDate=&amp;toDate=&amp;size=50&amp;sortBy=id&amp;direction=asc\"")
                .contains("href=\"/entries/search?query=&amp;status=&amp;reminded=&amp;fromDate=&amp;toDate=&amp;size=50&amp;sortBy=tag&amp;direction=asc\"");
        assertThat(page(get("/users").cookie(CLASSIC)))
                .contains("href=\"/users/search?size=50&amp;username=&amp;email=&amp;role=&amp;closed=&amp;locked=&amp;sortBy=id&amp;direction=desc&amp;page=0\"");
        assertThat(page(get("/users")))
                .contains("href=\"/users/search?username=&amp;email=&amp;role=&amp;closed=&amp;locked=&amp;size=50&amp;sortBy=username&amp;direction=asc\"");
    }
}
