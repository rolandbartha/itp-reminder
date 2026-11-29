package net.rolibrt.itp_reminder.utils;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ListPagesTest {

    private static final Sort BY_ID = Sort.by("id");

    /** A list of {@code rows} numbers that records each page it is asked for. */
    private static final class FakeList implements Function<Pageable, Page<Integer>> {
        private final List<Integer> rows;
        private final List<Pageable> requests = new ArrayList<>();

        FakeList(int rows) {
            this.rows = IntStream.rangeClosed(1, rows).boxed().toList();
        }

        @Override
        public Page<Integer> apply(Pageable pageable) {
            requests.add(pageable);
            int from = (int) Math.min(pageable.getOffset(), rows.size());
            int to = Math.min(from + pageable.getPageSize(), rows.size());
            return new PageImpl<>(rows.subList(from, to), pageable, rows.size());
        }
    }

    @Test
    void aPageInsideTheListIsReadOnce() {
        FakeList list = new FakeList(71);

        Page<Integer> page = ListPages.find(3, 10, BY_ID, list);

        assertThat(page.getNumber()).isEqualTo(2);
        assertThat(page.getContent()).first().isEqualTo(21);
        assertThat(list.requests).hasSize(1);
        assertThat(list.requests.get(0).getSort()).isEqualTo(BY_ID);
    }

    @Test
    void aPageAfterTheEndGivesTheLastPage() {
        FakeList list = new FakeList(71);

        Page<Integer> page = ListPages.find(999, 10, BY_ID, list);

        // Not "9,981–9,980 of 71" and "999 / 8"
        assertThat(page.getNumber()).isEqualTo(7);
        assertThat(page.getContent()).containsExactly(71);
        assertThat(page.getTotalPages()).isEqualTo(8);
        assertThat(list.requests).hasSize(2);
    }

    @Test
    void anEmptyListGivesTheFirstPage() {
        Page<Integer> page = ListPages.find(5, 10, BY_ID, new FakeList(0));

        assertThat(page.getNumber()).isZero();
        assertThat(page.getContent()).isEmpty();
    }

    @Test
    void pageNumbersStartAtOneAndSizesStayBetweenOneAndOneHundred() {
        assertThat(ListPages.find(0, 10, BY_ID, new FakeList(71)).getNumber()).isZero();
        assertThat(ListPages.find(-4, 10, BY_ID, new FakeList(71)).getNumber()).isZero();
        assertThat(ListPages.find(1, 0, BY_ID, new FakeList(71)).getSize()).isEqualTo(1);
        assertThat(ListPages.find(1, 5000, BY_ID, new FakeList(71)).getSize()).isEqualTo(ListPages.MAX_SIZE);
    }

    @Test
    void theSmallestPageNumberGivesTheFirstPage() {
        // Integer.MIN_VALUE - 1 would overflow to Integer.MAX_VALUE: the last page instead of the first
        FakeList list = new FakeList(71);

        Page<Integer> page = ListPages.find(Integer.MIN_VALUE, 10, BY_ID, list);

        assertThat(page.getNumber()).isZero();
        assertThat(page.getContent()).first().isEqualTo(1);
        assertThat(list.requests).hasSize(1);
    }

    @Test
    void aHugePageNumberDoesNotOverflowTheRowOffset() {
        FakeList list = new FakeList(71);

        Page<Integer> page = ListPages.find(Integer.MAX_VALUE, 100, BY_ID, list);

        assertThat(list.requests.get(0).getOffset()).isLessThanOrEqualTo(Integer.MAX_VALUE);
        assertThat(page.getNumber()).isZero();
        assertThat(page.getContent()).hasSize(71);
    }
}
