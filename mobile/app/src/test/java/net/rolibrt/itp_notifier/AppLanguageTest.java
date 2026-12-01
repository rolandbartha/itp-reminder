package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AppLanguageTest {

    @Test
    public void noLanguageTagsMeansThePhoneLanguage() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTags(null));
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTags(""));
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTags("  "));
    }

    @Test
    public void theFirstTagSelectsTheLanguage() {
        assertEquals(AppLanguage.ROMANIAN, AppLanguage.fromTags("ro"));
        assertEquals(AppLanguage.HUNGARIAN, AppLanguage.fromTags("hu-HU,en"));
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTags("en_GB"));
        assertEquals(AppLanguage.ROMANIAN, AppLanguage.fromTags("RO-ro"));
    }

    @Test
    public void aLanguageTheAppDoesNotHaveMeansThePhoneLanguage() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTags("de-DE"));
    }

    @Test
    public void eachLanguageIsReadBackFromItsTag() {
        for (AppLanguage language : AppLanguage.values()) {
            assertEquals(language, AppLanguage.fromTags(language.tag()));
        }
    }
}
