package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

/** The saved text of the vehicles that wait for their mark on the server. */
public class PendingMarksTest {

    @Test
    public void theIdsKeepTheirOrder() {
        assertEquals(Arrays.asList(3L, 1L, 2L), new ArrayList<>(PendingMarks.parse("3,1,2")));
        assertEquals("3,1,2", PendingMarks.format(Arrays.asList(3L, 1L, 2L)));
    }

    @Test
    public void formatAndParseGiveTheSameIds() {
        assertEquals(Arrays.asList(2L, 30L, 400L),
                new ArrayList<>(PendingMarks.parse(PendingMarks.format(Arrays.asList(2L, 30L, 400L)))));
    }

    @Test
    public void noTextMeansNoIds() {
        assertTrue(PendingMarks.parse("").isEmpty());
        assertTrue(PendingMarks.parse(null).isEmpty());
        assertEquals("", PendingMarks.format(Collections.emptyList()));
    }

    @Test
    public void aDamagedPartIsLeftOutAndAnIdCountsOnce() {
        assertEquals(Arrays.asList(2L, 5L), new ArrayList<>(PendingMarks.parse(" 2, x,,5,2")));
    }
}
