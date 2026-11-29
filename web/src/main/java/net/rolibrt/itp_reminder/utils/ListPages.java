package net.rolibrt.itp_reminder.utils;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.function.Function;

/** One page of a paged list. In the URL and the search forms the pages are numbered from 1. */
public final class ListPages {

    /** The largest page size a list shows. */
    public static final int MAX_SIZE = 100;

    private ListPages() {
    }

    /**
     * The page {@code page} (from 1) with {@code size} rows (1 to {@link #MAX_SIZE}), or the last page
     * when {@code page} is after it: an old link, a list that became shorter, a number typed in the URL.
     * The query runs a second time only in that case. An empty list gives the first page.
     */
    public static <T> Page<T> find(int page, int size, Sort sort, Function<Pageable, Page<T>> query) {
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        // From 0; max() first, so page - 1 cannot overflow for Integer.MIN_VALUE. Spring Data refuses a
        // row offset above Integer.MAX_VALUE.
        int safePage = Math.min(Math.max(1, page) - 1, Integer.MAX_VALUE / safeSize - 1);
        Page<T> result = query.apply(PageRequest.of(safePage, safeSize, sort));
        if (result.getNumber() > 0 && result.getNumber() >= result.getTotalPages()) {
            return query.apply(PageRequest.of(Math.max(result.getTotalPages() - 1, 0), safeSize, sort));
        }
        return result;
    }
}
