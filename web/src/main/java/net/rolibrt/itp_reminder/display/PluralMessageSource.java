package net.rolibrt.itp_reminder.display;

import org.springframework.context.support.ResourceBundleMessageSource;

import java.text.MessageFormat;
import java.util.Locale;

/**
 * The texts from messages*.properties, with the plural rule that a choice format cannot express:
 * Romanian "de" by the last two digits of the number ({@link RomanianPlurals}).
 */
public class PluralMessageSource extends ResourceBundleMessageSource {

    @Override
    protected MessageFormat createMessageFormat(String msg, Locale locale) {
        MessageFormat format = super.createMessageFormat(msg, locale);
        return locale != null && "ro".equals(locale.getLanguage()) ? RomanianPlurals.apply(format) : format;
    }
}
