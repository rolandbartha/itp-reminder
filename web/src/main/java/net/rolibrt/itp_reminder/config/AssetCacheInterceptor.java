package net.rolibrt.itp_reminder.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.util.regex.Pattern;

/**
 * Cache headers for static files. The content behind a URL with a content hash never changes, so
 * browsers may keep it for a year. A plain URL (no hash) can get new content, so browsers must
 * check it again each time; they get a fast 304 when the file did not change.
 *
 * <p>A request for a missing file ends on the error page, which sets {@code no-store} itself.
 */
class AssetCacheInterceptor implements HandlerInterceptor {

    static final String ONE_YEAR = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().getHeaderValue();
    static final String CHECK_EACH_TIME = CacheControl.noCache().getHeaderValue();

    /** The hash that VersionResourceResolver puts before the extension: style-[md5].css */
    private static final Pattern CONTENT_HASH = Pattern.compile("-[0-9a-f]{32}\\.[^/.]+$");

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        boolean hashed = CONTENT_HASH.matcher(request.getRequestURI()).find();
        response.setHeader(HttpHeaders.CACHE_CONTROL, hashed ? ONE_YEAR : CHECK_EACH_TIME);
        return true;
    }
}
