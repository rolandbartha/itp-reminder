package net.rolibrt.itp_reminder.display;

import java.text.ChoiceFormat;
import java.text.FieldPosition;
import java.text.Format;
import java.text.MessageFormat;

/**
 * Romanian plural forms for the {n,choice,...} texts in messages_ro.properties.
 * <p>
 * Romanian puts "de" between a number and the noun when the last two digits of the number are 00 or
 * 20 to 99, but never for 0 to 19: "19 zile", "20 de zile", "100 de zile", "101 zile", "119 zile",
 * "120 de zile". ChoiceFormat picks a form only by ranges, so it gives "101 de zile". The Romanian
 * texts use the ranges 1 (one), 1&lt; (2 to 19, without "de") and 19&lt; (with "de"); this class makes
 * a number from 20 up whose last two digits are 01 to 19 take the form of 19.
 */
public final class RomanianPlurals {

    /** The number that picks the form without "de" in a Romanian choice format */
    private static final double FORM_WITHOUT_DE = 19;

    private RomanianPlurals() {
    }

    /** True when Romanian puts "de" between this whole number and the noun. */
    public static boolean takesDe(long number) {
        long lastTwoDigits = number % 100;
        return number >= 20 && (lastTwoDigits == 0 || lastTwoDigits >= 20);
    }

    /** The number that picks the form in a Romanian choice format; the text still shows the real number. */
    static double choiceNumber(double number) {
        boolean wholeNumber = number == Math.rint(number) && !Double.isInfinite(number);
        return wholeNumber && number >= 20 && !takesDe((long) number) ? FORM_WITHOUT_DE : number;
    }

    /** Makes every choice format of the message follow the Romanian rule. Returns the same message. */
    public static MessageFormat apply(MessageFormat message) {
        Format[] formats = message.getFormats();
        for (int i = 0; i < formats.length; i++) {
            if (formats[i] instanceof ChoiceFormat choice) {
                message.setFormat(i, new RomanianChoiceFormat(choice));
            }
        }
        return message;
    }

    /**
     * A ChoiceFormat that picks its form with {@link #choiceNumber(double)}. MessageFormat then fills
     * {0} in the chosen form with the real argument, so "101 zile" keeps its number.
     */
    private static final class RomanianChoiceFormat extends ChoiceFormat {

        private static final long serialVersionUID = 1L;

        RomanianChoiceFormat(ChoiceFormat original) {
            super(original.toPattern());
        }

        // ChoiceFormat.format(long, ...) calls this method too.
        @Override
        public StringBuffer format(double number, StringBuffer toAppendTo, FieldPosition status) {
            return super.format(choiceNumber(number), toAppendTo, status);
        }
    }
}
