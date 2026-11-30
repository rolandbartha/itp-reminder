package net.rolibrt.itp_notifier;

import android.content.Context;
import android.content.res.Configuration;

import androidx.core.app.LocaleManagerCompat;
import androidx.core.os.ConfigurationCompat;

import java.net.URI;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;

public final class Utils {

    private Utils() {
    }

    /** Medium date format of a language, for example "2 dec. 2026" in Romanian. */
    public static DateTimeFormatter dateFormatter(Locale locale) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
    }

    /** Dates on screen, in the app's language. */
    public static DateTimeFormatter screenDates(Context context) {
        return dateFormatter(firstLocale(context.getResources().getConfiguration()));
    }

    /** Short dates on screen, in the app's language ("2 dec."). */
    public static DateTimeFormatter shortScreenDates(Context context) {
        return DateTimeFormatter.ofPattern("d MMM", firstLocale(context.getResources().getConfiguration()));
    }

    /** The phone number for the dialer: digits and a leading plus only ("+40 744 123 456" → "+40744123456"). */
    public static String dialNumber(String phone) {
        return phone == null ? "" : phone.replaceAll("[^0-9+]", "");
    }

    /**
     * Whether two texts are the same phone number. A Romanian number has several common forms, and
     * they are one number: "0744 123 456", "+40 744 123 456", "0040744123456" and "40744123456".
     * A missing number is never the same as another one.
     */
    public static boolean samePhone(String a, String b) {
        return hasPhone(a) && hasPhone(b) && internationalNumber(a).equals(internationalNumber(b));
    }

    /** "+40744123456" for every form of a Romanian number; other numbers as dialNumber() gives them. */
    static String internationalNumber(String phone) {
        String number = dialNumber(phone);
        if (number.startsWith("00")) {
            return "+" + number.substring(2);
        }
        if (number.startsWith("+")) {
            return number;
        }
        if (number.startsWith("0")) {
            return "+40" + number.substring(1); // a national number: 07xx xxx xxx
        }
        if (number.startsWith("40") && number.length() == 11) {
            return "+" + number; // 40 7xx xxx xxx without the plus
        }
        return number;
    }

    /**
     * Whether a vehicle has a phone number to call or to send an SMS to. No number: null, empty,
     * "null" (a JSON null read as text) or a text without digits.
     */
    public static boolean hasPhone(String phone) {
        return dialNumber(phone).matches(".*[0-9].*");
    }

    /**
     * Dates in the SMS text, in the phone's own language, as before. The customer gets the same SMS
     * whatever language the app uses. (On Android 13+ Resources.getSystem() follows the app's
     * language, so it cannot be used here; LocaleManagerCompat gives the phone's languages.)
     */
    public static DateTimeFormatter smsDates(Context context) {
        Locale phone = LocaleManagerCompat.getSystemLocales(context).get(0);
        return dateFormatter(phone != null ? phone : Locale.getDefault());
    }

    private static Locale firstLocale(Configuration configuration) {
        Locale locale = ConfigurationCompat.getLocales(configuration).get(0);
        return locale != null ? locale : Locale.getDefault();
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
