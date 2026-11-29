package net.rolibrt.itp_reminder.display;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Gives every page the display preferences and the path the theme and language menus return to. */
@ControllerAdvice
public class DisplayModelAdvice {

    private final DisplayCookies cookies;

    public DisplayModelAdvice(DisplayCookies cookies) {
        this.cookies = cookies;
    }

    @ModelAttribute("display")
    public DisplayPreferences display(HttpServletRequest request) {
        return cookies.read(request);
    }

    /**
     * This page, so a menu choice reloads it. On an error page it is the path that failed (the
     * error and access-denied pages are forwards), and the query string is kept for GET only.
     */
    @ModelAttribute("returnTo")
    public String returnTo(HttpServletRequest request) {
        for (String attribute : new String[]{RequestDispatcher.ERROR_REQUEST_URI, RequestDispatcher.FORWARD_REQUEST_URI}) {
            if (request.getAttribute(attribute) instanceof String failedPath) {
                return LocalRedirect.path(failedPath);
            }
        }
        String query = request.getQueryString();
        boolean keepQuery = query != null && "GET".equalsIgnoreCase(request.getMethod());
        return LocalRedirect.path(keepQuery ? request.getRequestURI() + "?" + query : request.getRequestURI());
    }
}
