package net.rolibrt.itp_reminder.utils;

import net.rolibrt.itp_reminder.dtos.DataEntrySearchDto;
import net.rolibrt.itp_reminder.dtos.WebUserSearchDto;
import net.rolibrt.itp_reminder.models.Role;
import org.junit.jupiter.api.Test;
import org.springframework.beans.NotReadablePropertyException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ListLinksTest {

    private final ListLinks links = new ListLinks();

    private ListLinks.Link entries(DataEntrySearchDto search) {
        return links.of("/entries/search", search, "size", "phone", "tag", "sortBy", "direction", "page");
    }

    /** The value of one parameter as the server reads it: decoded, and a raw "+" read as a space. */
    private static String param(String url, String name) {
        String raw = UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
        return raw == null ? null : URLDecoder.decode(raw, StandardCharsets.UTF_8);
    }

    @Test
    void keepsTheNamedFieldsInTheGivenOrder() {
        DataEntrySearchDto search = new DataEntrySearchDto();
        search.setPhone("0744");
        search.setTag("BH");
        search.setPage(3);

        assertThat(entries(search).page(3))
                .isEqualTo("/entries/search?size=50&phone=0744&tag=BH&sortBy=id&direction=asc&page=3");
    }

    @Test
    void anEmptyFilterStaysAsAnEmptyValue() {
        DataEntrySearchDto search = new DataEntrySearchDto();
        search.setTag("");

        // phone is null, tag is empty: both are written as "name=", as Thymeleaf wrote them
        assertThat(entries(search).page(1))
                .isEqualTo("/entries/search?size=50&phone=&tag=&sortBy=id&direction=asc&page=1");
    }

    @Test
    void fieldsThatAreNotNamedAreLeftOut() {
        DataEntrySearchDto search = new DataEntrySearchDto();
        search.setQuery("BH 12");
        search.setStatus("expired");

        assertThat(entries(search).page(1)).doesNotContain("query", "status");
    }

    @Test
    void withChangesOneValueAndKeepsTheOthers() {
        DataEntrySearchDto search = new DataEntrySearchDto();
        search.setStatus("expired");
        search.setQuery("BH");
        ListLinks.Link link = links.of("/entries/search", search, "query", "status", "size");

        assertThat(link.with("status", "valid")).isEqualTo("/entries/search?query=BH&status=valid&size=50");
        assertThat(link.with("status", "")).isEqualTo("/entries/search?query=BH&status=&size=50");
    }

    @Test
    void withAddsAParameterTheLinkDoesNotHave() {
        ListLinks.Link link = links.of("/entries/search", new DataEntrySearchDto(), "size");

        assertThat(link.with("status", "expiring")).isEqualTo("/entries/search?size=50&status=expiring");
        assertThat(link.with("reminded", null)).isEqualTo("/entries/search?size=50&reminded=");
    }

    @Test
    void sortingByANewFieldSortsUpFromTheFirstPage() {
        DataEntrySearchDto search = new DataEntrySearchDto();
        search.setPage(4);

        assertThat(entries(search).sort("tag"))
                .isEqualTo("/entries/search?size=50&phone=&tag=&sortBy=tag&direction=asc&page=0");
    }

    @Test
    void sortingByTheCurrentFieldReversesIt() {
        DataEntrySearchDto up = new DataEntrySearchDto();
        up.setSortBy("tag");
        up.setDirection("asc");
        DataEntrySearchDto down = new DataEntrySearchDto();
        down.setSortBy("tag");
        down.setDirection("desc");

        assertThat(param(entries(up).sort("tag"), "direction")).isEqualTo("desc");
        assertThat(param(entries(down).sort("tag"), "direction")).isEqualTo("asc");
        assertThat(param(entries(up).sort("phone"), "direction")).isEqualTo("asc");
    }

    @Test
    void aSortLinkWithoutAPageDoesNotGetOne() {
        ListLinks.Link link = links.of("/entries/search", new DataEntrySearchDto(), "status", "sortBy", "direction");

        assertThat(link.sort("expiryDate")).isEqualTo("/entries/search?status=&sortBy=expiryDate&direction=asc");
    }

    @Test
    void valuesAreEncodedSoThePlusSignAndSeparatorsSurvive() {
        DataEntrySearchDto search = new DataEntrySearchDto();
        search.setPhone("+40 744");
        search.setTag("a&b=c#d?e/f");
        String url = entries(search).page(1);

        assertThat(url).contains("phone=%2B40%20744", "tag=a%26b%3Dc%23d%3Fe%2Ff");
        assertThat(param(url, "phone")).isEqualTo("+40 744");
        assertThat(param(url, "tag")).isEqualTo("a&b=c#d?e/f");
    }

    @Test
    void lettersOutsideAsciiAreEncodedAsUtf8() {
        WebUserSearchDto search = new WebUserSearchDto();
        search.setUsername("Ștefan");

        String url = links.of("/users/search", search, "username").page(1);

        assertThat(url).isEqualTo("/users/search?username=%C8%98tefan&page=1");
        assertThat(param(url, "username")).isEqualTo("Ștefan");
    }

    @Test
    void datesBooleansAndRolesAreWrittenAsTheFormSendsThem() {
        DataEntrySearchDto entrySearch = new DataEntrySearchDto();
        entrySearch.setFromDate(LocalDate.of(2026, 2, 3));
        entrySearch.setReminded(false);
        WebUserSearchDto userSearch = new WebUserSearchDto();
        userSearch.setRole(Role.MODERATOR);
        userSearch.setLocked(true);

        assertThat(links.of("/entries/search", entrySearch, "fromDate", "reminded").page(1))
                .isEqualTo("/entries/search?fromDate=2026-02-03&reminded=false&page=1");
        assertThat(links.of("/users/search", userSearch, "role", "locked").page(1))
                .isEqualTo("/users/search?role=MODERATOR&locked=true&page=1");
    }

    @Test
    void aLinkDoesNotChangeWhenAnotherLinkIsBuiltFromIt() {
        ListLinks.Link link = entries(new DataEntrySearchDto());

        link.sort("tag");
        link.with("phone", "0744");

        assertThat(link.page(1)).isEqualTo("/entries/search?size=50&phone=&tag=&sortBy=id&direction=asc&page=1");
    }

    @Test
    void theLinkTellsTheCurrentValuesAndSortOrder() {
        DataEntrySearchDto search = new DataEntrySearchDto();
        search.setStatus("expired");
        search.setSortBy("tag");
        search.setDirection("desc");
        ListLinks.Link link = links.of("/entries/search", search, "query", "status", "sortBy", "direction");

        assertThat(link.value("status")).isEqualTo("expired");
        assertThat(link.value("query")).isEmpty();
        assertThat(link.sortedBy("tag")).isTrue();
        assertThat(link.sortedBy("phone")).isFalse();
        assertThat(link.ascending()).isFalse();
    }

    @Test
    void askingForAParameterTheLinkDoesNotKeepIsAnError() {
        ListLinks.Link link = links.of("/entries/search", new DataEntrySearchDto(), "size");

        assertThatThrownBy(() -> link.value("status"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("'status'");
    }

    @Test
    void theSortFieldAndTheDirectionMustBeKeptTogether() {
        DataEntrySearchDto search = new DataEntrySearchDto();

        assertThatThrownBy(() -> links.of("/entries/search", search, "size", "sortBy"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("'sortBy' and 'direction'").hasMessageContaining("/entries/search");
        assertThatThrownBy(() -> links.of("/entries/search", search, "size", "direction"))
                .isInstanceOf(IllegalArgumentException.class);
        // Both or neither is fine; without them a link sorts up from the first click
        assertThat(links.of("/entries/search", search, "size").sort("tag"))
                .isEqualTo("/entries/search?size=50&sortBy=tag&direction=asc");
    }

    @Test
    void anUnknownFieldNameIsAnError() {
        assertThatThrownBy(() -> links.of("/entries/search", new DataEntrySearchDto(), "plate"))
                .isInstanceOf(NotReadablePropertyException.class);
    }
}
