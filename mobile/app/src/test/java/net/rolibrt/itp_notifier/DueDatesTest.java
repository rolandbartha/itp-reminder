package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class DueDatesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 29);

    @Test
    public void daysLeftCountsFromTodayAndIsNegativeWhenExpired() {
        assertEquals(0, DueDates.daysLeft(TODAY, TODAY));
        assertEquals(4, DueDates.daysLeft(LocalDate.of(2026, 12, 3), TODAY));
        assertEquals(-3, DueDates.daysLeft(LocalDate.of(2026, 11, 26), TODAY));
        assertEquals(366, DueDates.daysLeft(LocalDate.of(2027, 11, 30), TODAY));
    }

    @Test
    public void allShowsEveryVehicle() {
        assertTrue(DueDates.Filter.ALL.matches(-30));
        assertTrue(DueDates.Filter.ALL.matches(300));
    }

    @Test
    public void todayShowsVehiclesDueTodayOrAlreadyExpired() {
        assertTrue(DueDates.Filter.TODAY.matches(0));
        assertTrue(DueDates.Filter.TODAY.matches(-3));
        assertFalse(DueDates.Filter.TODAY.matches(1));
    }

    @Test
    public void thisWeekShowsTheNextSevenDaysAndExpiredVehicles() {
        assertTrue(DueDates.Filter.THIS_WEEK.matches(-3));
        assertTrue(DueDates.Filter.THIS_WEEK.matches(0));
        assertTrue(DueDates.Filter.THIS_WEEK.matches(7));
        assertFalse(DueDates.Filter.THIS_WEEK.matches(8));
    }
}
