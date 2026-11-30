package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Locale;

public class UtilsTest {

    @Test
    public void theServerNameIsTheHostOfTheApiAddress() {
        assertEquals("itp.example.ro", Utils.serverName("https://itp.example.ro/api"));
        assertEquals("192.0.2.10", Utils.serverName("http://192.0.2.10:8000/api"));
        assertEquals("localhost", Utils.serverName(" http://localhost/api "));
    }

    @Test
    public void datesUseTheFormatOfTheLanguage() {
        LocalDate date = LocalDate.of(2026, 12, 2);

        assertEquals("Dec 2, 2026", Utils.dateFormatter(Locale.ENGLISH).format(date));
        assertTrue(Utils.dateFormatter(new Locale("ro")).format(date).startsWith("2 dec"));
        assertTrue(Utils.dateFormatter(new Locale("hu")).format(date).startsWith("2026."));
    }

    @Test
    public void theDialerGetsOnlyDigitsAndTheLeadingPlus() {
        assertEquals("+40744123456", Utils.dialNumber("+40 744 123 456"));
        assertEquals("0744123456", Utils.dialNumber("0744-123-456"));
        assertEquals("+40744123456", Utils.dialNumber("(+40) 744.123.456"));
    }

    @Test
    public void theFormsOfOneRomanianNumberAreTheSameNumber() {
        for (String form : new String[]{"0744 123 456", "+40 744 123 456", "0040744123456", "40744123456",
                "(+40) 744.123.456", "+40744123456"}) {
            assertTrue(form, Utils.samePhone(form, "+40744123456"));
            assertTrue(form, Utils.samePhone("0744123456", form));
        }
        assertFalse("another number", Utils.samePhone("0744 123 456", "0744 123 457"));
        assertFalse("another country", Utils.samePhone("+36 30 123 4567", "+40 30 123 4567"));
        assertTrue("a foreign number in two forms", Utils.samePhone("+36301234567", "0036 30 123 4567"));
        assertFalse("no number is never the same", Utils.samePhone("", ""));
        assertFalse(Utils.samePhone(null, "0744123456"));
    }

    @Test
    public void noPhoneNumberGivesNothingToDial() {
        assertEquals("", Utils.dialNumber(null));
        assertEquals("", Utils.dialNumber(""));
        assertEquals("", Utils.dialNumber("null")); // a JSON null read with getString()
    }

    @Test
    public void onlyANumberWithDigitsCountsAsAPhone() {
        assertTrue(Utils.hasPhone("+40 744 123 456"));
        assertTrue(Utils.hasPhone("0744123456"));
        assertFalse(Utils.hasPhone(null));
        assertFalse(Utils.hasPhone(""));
        assertFalse(Utils.hasPhone("   "));
        assertFalse(Utils.hasPhone("null"));
        assertFalse(Utils.hasPhone("+"));
    }

    @Test
    public void anAddressWithoutAHostIsShownAsItIs() {
        assertEquals("itp.example.ro/api", Utils.serverName("itp.example.ro/api"));
        assertEquals("http://bad host/api", Utils.serverName("http://bad host/api"));
    }
}
