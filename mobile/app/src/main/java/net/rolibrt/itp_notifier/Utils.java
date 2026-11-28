package net.rolibrt.itp_notifier;

import java.net.URI;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

public class Utils {

    public static DateTimeFormatter formatter;

    static {
        formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault());
    }

    /** The host of the API address, for a short summary ("itp.example.ro"); the whole text if it has no host. */
    public static String serverName(String apiUrl) {
        try {
            String host = new URI(apiUrl.trim()).getHost();
            return host != null ? host : apiUrl;
        } catch (Exception e) {
            return apiUrl;
        }
    }
}
