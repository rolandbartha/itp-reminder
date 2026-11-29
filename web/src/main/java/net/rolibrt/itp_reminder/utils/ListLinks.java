package net.rolibrt.itp_reminder.utils;

import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the sort, page and filter links of a list page. A link repeats the current search of the
 * list (filters, page size, sort order) and changes one or two values, so a click on a column
 * header, a page number or a status chip keeps the other filters.
 *
 * <p>A template names the search fields its links keep once, and then uses the result:
 * <pre>
 * th:with="listLink=${@listLinks.of('/entries/search', search, 'size', 'phone', 'sortBy', 'direction', 'page')}"
 * th:href="@{${listLink.sort('tag')}}"   th:href="@{${listLink.page(2)}}"   th:href="@{${listLink.with('status', 'expired')}}"
 * </pre>
 * The values come from the search object, not from the request: the list shows the same search
 * on "/entries" (no query) and on "/entries/search?...", and the links must carry it in both cases.
 */
@Component
public class ListLinks {

    /**
     * The link of a list.
     *
     * @param path   the list's search path without the context path, for example "/entries/search";
     *               the template wraps the result in @{...}, which adds the context path
     * @param search the form object of the list, for example a DataEntrySearchDto
     * @param names  the search fields the links keep, in the order they appear in the URL;
     *               "sortBy" and "direction" go together
     * @throws IllegalArgumentException when only one of "sortBy" and "direction" is given: a second
     *               click on a column header could not reverse the order
     */
    public Link of(String path, Object search, String... names) {
        List<String> kept = Arrays.asList(names);
        if (kept.contains(Link.SORT_BY) != kept.contains(Link.DIRECTION)) {
            throw new IllegalArgumentException("Keep both 'sortBy' and 'direction' in the links of "
                    + path + ", or neither; the names are " + kept);
        }
        BeanWrapper fields = PropertyAccessorFactory.forBeanPropertyAccess(search);
        Map<String, String> params = new LinkedHashMap<>();
        for (String name : names) {
            params.put(name, text(fields.getPropertyValue(name)));
        }
        return new Link(path, params);
    }

    /** An empty filter stays in the link as "name=", as Thymeleaf writes a null link parameter. */
    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }

    /**
     * A list path with the query parameters of the current search. with(), page() and sort() return
     * a URL; value(), sortedBy() and ascending() tell the fragments what the list shows now.
     */
    public static final class Link {

        private static final String SORT_BY = "sortBy";
        private static final String DIRECTION = "direction";
        private static final String PAGE = "page";

        private final String path;
        private final Map<String, String> params;

        Link(String path, Map<String, String> params) {
            this.path = path;
            this.params = Collections.unmodifiableMap(new LinkedHashMap<>(params));
        }

        /** The current search with one value changed. A parameter the link does not have is added. */
        public String with(String name, Object value) {
            Map<String, String> changed = new LinkedHashMap<>(params);
            changed.put(name, text(value));
            return url(changed);
        }

        /** The given page; pages are numbered from 1 in the URL. */
        public String page(int number) {
            return with(PAGE, number);
        }

        /**
         * Sorted by "field": up first, and down when the list is already sorted up by it. The link
         * goes back to the first page. A link without a page parameter shows the first page anyway.
         */
        public String sort(String field) {
            Map<String, String> changed = new LinkedHashMap<>(params);
            changed.put(SORT_BY, field);
            changed.put(DIRECTION, sortedBy(field) && ascending() ? "desc" : "asc");
            changed.computeIfPresent(PAGE, (name, value) -> "0");
            return url(changed);
        }

        /** The current value of a kept parameter; an empty filter is "". */
        public String value(String name) {
            if (!params.containsKey(name)) {
                throw new IllegalArgumentException("The link does not keep '" + name + "'; add it to listLinks.of(...)");
            }
            return params.get(name);
        }

        /** True when the list is sorted by "field" now. */
        public boolean sortedBy(String field) {
            return field.equals(params.get(SORT_BY));
        }

        /** True when the list is sorted up now. */
        public boolean ascending() {
            return "asc".equals(params.get(DIRECTION));
        }

        /**
         * Encodes every value strictly (all but letters, digits and "-._~"). A query-param encoding
         * would keep "+", and the server reads a "+" as a space: "+40712" would become " 40712".
         */
        private String url(Map<String, String> query) {
            UriComponentsBuilder url = UriComponentsBuilder.fromPath(path);
            query.forEach((name, value) -> url.queryParam(name, UriUtils.encode(value, StandardCharsets.UTF_8)));
            return url.build(true).toUriString();
        }
    }
}
