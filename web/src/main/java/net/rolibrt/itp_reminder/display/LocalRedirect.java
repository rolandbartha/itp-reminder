package net.rolibrt.itp_reminder.display;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;
import java.util.regex.Pattern;

/** Keeps redirects inside this site, so a form cannot send the visitor to another site. */
public final class LocalRedirect {

    /** A path on this site: one leading "/", then no "/" or "\" (which browsers read as another host). */
    private static final Pattern LOCAL_PATH = Pattern.compile("/(?![/\\\\])[^\\s\\\\]*");

    private LocalRedirect() {
    }

    /** The path when it is a path on this site, else "/". */
    public static String path(String target) {
        return isLocal(target) ? target : "/";
    }

    /**
     * The path and query of a Referer header when it is a page of this site: the Referer names the
     * host {@code host} (any port) or no host at all, and its path passes {@link #path(String)}.
     */
    public static Optional<String> fromReferer(String referer, String host) {
        if (referer == null || referer.isBlank()) {
            return Optional.empty();
        }
        try {
            URI uri = new URI(referer);
            if (uri.getRawAuthority() != null && (uri.getHost() == null || !uri.getHost().equalsIgnoreCase(host))) {
                return Optional.empty();
            }
            if (uri.getScheme() != null && !uri.getScheme().matches("(?i)https?")) {
                return Optional.empty();
            }
            String path = uri.getRawQuery() == null ? uri.getRawPath() : uri.getRawPath() + "?" + uri.getRawQuery();
            return isLocal(path) ? Optional.of(path) : Optional.empty();
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    private static boolean isLocal(String target) {
        return target != null && LOCAL_PATH.matcher(target).matches();
    }
}
