package net.rolibrt.itp_reminder.utils;

import org.springframework.data.domain.Sort;

import java.util.Set;

/** The sort order of a paged list, built from the sortBy and direction of a search form. */
public final class ListSort {

    private static final String ID = "id";

    private ListSort() {
    }

    /**
     * Sorts by "sortBy" when the list allows that column, else by id. "asc" sorts up, anything else
     * down. The id comes last as a tie-breaker, so rows with the same value keep one order and no row
     * shows on two pages or on none.
     */
    public static Sort of(String sortBy, String direction, Set<String> allowed) {
        String column = sortBy != null && allowed.contains(sortBy) ? sortBy : ID;
        Sort.Direction order = "asc".equalsIgnoreCase(direction) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Sort sort = Sort.by(order, column);
        return ID.equals(column) ? sort : sort.and(Sort.by(order, ID));
    }
}
