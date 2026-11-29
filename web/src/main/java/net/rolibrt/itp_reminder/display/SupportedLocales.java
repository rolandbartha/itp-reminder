package net.rolibrt.itp_reminder.display;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** The languages of the web app: English (the default), Romanian and Hungarian. */
public final class SupportedLocales {

    public static final Locale ENGLISH = Locale.ENGLISH;
    public static final Locale ROMANIAN = Locale.forLanguageTag("ro");
    public static final Locale HUNGARIAN = Locale.forLanguageTag("hu");
    public static final List<Locale> ALL = List.of(ENGLISH, ROMANIAN, HUNGARIAN);

    private SupportedLocales() {
    }

    /** The supported language for a tag such as "ro"; empty for any other value. */
    public static Optional<Locale> parse(String tag) {
        return ALL.stream().filter(locale -> locale.getLanguage().equals(tag)).findFirst();
    }

    /**
     * The best supported language from the browser's Accept-Language header (the device
     * language), or English when the header is missing, malformed or has no supported language.
     */
    public static Locale fromBrowser(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.ACCEPT_LANGUAGE);
        if (header == null || header.isBlank()) {
            return ENGLISH;
        }
        try {
            Locale match = Locale.lookup(Locale.LanguageRange.parse(header), ALL);
            return match != null ? match : ENGLISH;
        } catch (IllegalArgumentException malformedHeader) {
            return ENGLISH;
        }
    }
}
