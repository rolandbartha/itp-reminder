package net.rolibrt.itp_reminder.display;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Gives every page the display preferences and the path the theme and language menus return to. */
@ControllerAdvice
public class DisplayModelAdvice {

    /** Where the menus return to when there is no better page. Every user can open it with GET. */
    static final String FALLBACK_PATH = "/home";

    private final DisplayCookies cookies;

    public DisplayModelAdvice(DisplayCookies cookies) {
        this.cookies = cookies;
    }

    @ModelAttribute("display")
    public DisplayPreferences display(HttpServletRequest request) {
        return cookies.read(request);
    }

    /**
     * The page that a menu choice reloads, with GET. For a GET request it is this page. On an error
     * page it is the path that failed (the error and access-denied pages are forwards), and the query
     * string is kept for a normal page only.
     * <p>
     * After a POST (an error dispatch keeps the method of the request that failed) the path can be
     * POST only, for example /entries/import, and a GET of it fails with 405. Then the menus return to
     * the page that sent the form (the Referer, when it is a page of this site), else to Home.
     */
    @ModelAttribute("returnTo")
    public String returnTo(HttpServletRequest request) {
        if (!HttpMethod.GET.matches(request.getMethod())) {
            return LocalRedirect.fromReferer(request.getHeader(HttpHeaders.REFERER), request.getServerName())
                    .orElse(FALLBACK_PATH);
        }
        for (String attribute : new String[]{RequestDispatcher.ERROR_REQUEST_URI, RequestDispatcher.FORWARD_REQUEST_URI}) {
            if (request.getAttribute(attribute) instanceof String failedPath) {
                return LocalRedirect.path(failedPath);
            }
        }
        String query = request.getQueryString();
        return LocalRedirect.path(query != null ? request.getRequestURI() + "?" + query : request.getRequestURI());
    }
}
