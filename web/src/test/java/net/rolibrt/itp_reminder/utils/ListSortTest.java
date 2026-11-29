package net.rolibrt.itp_reminder.utils;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ListSortTest {

    private static final Set<String> ALLOWED = Set.of("id", "tag", "expiryDate");

    @Test
    void anAllowedColumnSortsWithTheIdAsTieBreaker() {
        assertThat(ListSort.of("expiryDate", "asc", ALLOWED))
                .isEqualTo(Sort.by(Sort.Direction.ASC, "expiryDate").and(Sort.by(Sort.Direction.ASC, "id")));
        assertThat(ListSort.of("tag", "desc", ALLOWED))
                .isEqualTo(Sort.by(Sort.Direction.DESC, "tag").and(Sort.by(Sort.Direction.DESC, "id")));
    }

    @Test
    void anyOtherColumnSortsById() {
        assertThat(ListSort.of("createdBy.password", "asc", ALLOWED)).isEqualTo(Sort.by(Sort.Direction.ASC, "id"));
        assertThat(ListSort.of(null, "asc", ALLOWED)).isEqualTo(Sort.by(Sort.Direction.ASC, "id"));
    }

    @Test
    void onlyAscSortsUp() {
        assertThat(ListSort.of("id", "ASC", ALLOWED)).isEqualTo(Sort.by(Sort.Direction.ASC, "id"));
        assertThat(ListSort.of("id", null, ALLOWED)).isEqualTo(Sort.by(Sort.Direction.DESC, "id"));
        assertThat(ListSort.of("id", "sideways", ALLOWED)).isEqualTo(Sort.by(Sort.Direction.DESC, "id"));
    }
}
