package net.rolibrt.itp_reminder.controllers;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import net.rolibrt.itp_reminder.dtos.ApiError;
import org.springframework.http.HttpHeaders;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.View;
import org.springframework.web.util.UrlPathHelper;

@Controller
@RequestMapping("/error")
public class CustomErrorController implements ErrorController {

    private final ObjectMapper objectMapper;

    public CustomErrorController(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    // The servlet container forwards every error (sendError, uncaught exception) to /error.
    // This class replaces Spring Boot's BasicErrorController, so it must handle /error itself.
    @RequestMapping
    public ModelAndView error(HttpServletRequest request, HttpServletResponse response) {
        // Never cache an error. A missing static file has already got a cache header for files.
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int code = status instanceof Integer value ? value : 500;
        // The phone app reads JSON, not a page. The status stays the status of the error.
        String failedPath = failedPath(request);
        if (failedPath != null && isApiPath(failedPath)) {
            return new ModelAndView(json(ApiError.of(code)));
        }
        if (code == 404) {
            return new ModelAndView("error/404");
        }
        if (code == 403) {
            return new ModelAndView("error/403");
        }
        return new ModelAndView("error/error", "status", code);
    }

    /**
     * The path of the request that failed, decoded and without the context path, as TrafficFilter and the
     * handler mappings read it: "/%61pi/entries" is /api/entries. Null when the request is no error dispatch.
     */
    static String failedPath(HttpServletRequest request) {
        if (!(request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String failedUri)) {
            return null;
        }
        // The attribute has the raw URI. UrlPathHelper decodes it as it decodes the URI of a request.
        HttpServletRequest failed = new HttpServletRequestWrapper(request) {
            @Override
            public String getRequestURI() {
                return failedUri;
            }
        };
        return UrlPathHelper.defaultInstance.getPathWithinApplication(failed);
    }

    /** The REST API of the phone app, as SecurityConfig names it: /api/** (/api itself too). */
    static boolean isApiPath(String path) {
        return path.equals("/api") || path.startsWith("/api/");
    }

    /** Writes the error as JSON. The model of the pages (display, returnTo) is not sent. */
    private View json(ApiError error) {
        return (model, request, response) -> {
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getOutputStream().write(objectMapper.writeValueAsBytes(error));
        };
    }

    @GetMapping("/account-closed")
    public String accountClosed() {
        return "error/account-closed";
    }

    @GetMapping("/account-locked")
    public String accountLocked() {
        return "error/account-locked";
    }

    @GetMapping("/403")
    public String error403() {
        return "error/403";
    }

    @PostMapping("/403")
    public String errorPost403() {
        return "redirect:/error/403";
    }
}