package net.rolibrt.itp_reminder.display;

import java.util.regex.Pattern;

/** Keeps redirects inside this site, so a form cannot send the visitor to another site. */
public final class LocalRedirect {

    /** A path on this site: one leading "/", then no "/" or "\" (which browsers read as another host). */
    private static final Pattern LOCAL_PATH = Pattern.compile("/(?![/\\\\])[^\\s\\\\]*");

    private LocalRedirect() {
    }

    /** The path when it is a path on this site, else "/". */
    public static String path(String target) {
        return target != null && LOCAL_PATH.matcher(target).matches() ? target : "/";
    }
}
