package net.rolibrt.itp_notifier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

/** Which list answers count, and which marked vehicles they must not bring back. */
public class ListLoadsTest {

    private static final String SERVER_A = "a.example.ro/api/update";

    @Test
    public void onlyTheAnswerOfTheNewestLoadCounts() {
        ListLoads loads = new ListLoads();
        int pullToRefresh = loads.start();
        int afterTheUpdate = loads.start();

        assertFalse("an older load: its answer is ignored", loads.isNewest(pullToRefresh));
        assertTrue(loads.isNewest(afterTheUpdate));
    }

    @Test
    public void anAnswerOfALoadFromBeforeTheUpdateHidesTheMarkedVehicles() {
        ListLoads loads = new ListLoads();
        int before = loads.start();
        loads.marked(SERVER_A, Arrays.asList(2L, 3L));

        assertEquals(new HashSet<>(Arrays.asList(2L, 3L)), loads.hiddenFor(before, SERVER_A));
        assertEquals("another server: other vehicles", Collections.emptySet(), loads.hiddenFor(before, "b.example.ro/api/update"));
    }

    @Test
    public void theAnswerOfALoadFromAfterTheUpdateForgetsThem() {
        ListLoads loads = new ListLoads();
        int before = loads.start();
        loads.marked(SERVER_A, Arrays.asList(2L));
        int after = loads.start();

        assertEquals(Collections.emptySet(), loads.hiddenFor(after, SERVER_A));
        assertEquals("forgotten", Collections.emptySet(), loads.hiddenFor(before, SERVER_A));
    }

    @Test
    public void marksOfAnotherServerReplaceTheOldOnes() {
        ListLoads loads = new ListLoads();
        int load = loads.start();
        loads.marked(SERVER_A, Arrays.asList(2L));
        loads.marked("b.example.ro/api/update", Arrays.asList(5L));

        assertEquals(Collections.emptySet(), loads.hiddenFor(load, SERVER_A));
        assertEquals(Collections.singleton(5L), loads.hiddenFor(load, "b.example.ro/api/update"));
    }
}
