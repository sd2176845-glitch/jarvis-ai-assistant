package com.jarvis.assistant;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class ContinuityRestoreJournalRulesTest {
    private Map<String, ContinuityRestoreJournalRules.Entry> completeSnapshot() {
        Map<String, ContinuityRestoreJournalRules.Entry> before = new LinkedHashMap<>();
        before.put("notes", new ContinuityRestoreJournalRules.Entry(true, "old notes"));
        before.put("jarvis_notes", new ContinuityRestoreJournalRules.Entry(false, null));
        before.put("memory_timeline_v1", new ContinuityRestoreJournalRules.Entry(true, "[]"));
        before.put("memory_graph_v1", new ContinuityRestoreJournalRules.Entry(true, "[old graph]"));
        before.put("idea_versions_v1", new ContinuityRestoreJournalRules.Entry(false, null));
        return before;
    }

    @Test public void preparedJournalProducesRollbackWithExactPreviousValuesAndPresence() {
        ContinuityRestoreJournalRules.Plan plan = ContinuityRestoreJournalRules.evaluate(
                1, "PREPARED", completeSnapshot());

        assertEquals(ContinuityRestoreJournalRules.Action.ROLLBACK, plan.action);
        assertEquals("old notes", plan.before.get("notes").value);
        assertTrue(plan.before.get("notes").present);
        assertFalse(plan.before.get("jarvis_notes").present);
        assertNull(plan.before.get("jarvis_notes").value);
        assertTrue(plan.before.get("memory_timeline_v1").present);
        assertEquals("[old graph]", plan.before.get("memory_graph_v1").value);
        assertFalse(plan.before.get("idea_versions_v1").present);
    }

    @Test public void committedJournalOnlyCleansUpAndNeverRollsBack() {
        ContinuityRestoreJournalRules.Plan plan = ContinuityRestoreJournalRules.evaluate(
                1, "COMMITTED", null);

        assertEquals(ContinuityRestoreJournalRules.Action.CLEANUP, plan.action);
        assertTrue(plan.before.isEmpty());
    }

    @Test public void unknownVersionOrStateFailsClosed() {
        assertEquals(ContinuityRestoreJournalRules.Action.BLOCK,
                ContinuityRestoreJournalRules.evaluate(2, "PREPARED", completeSnapshot()).action);
        assertEquals(ContinuityRestoreJournalRules.Action.BLOCK,
                ContinuityRestoreJournalRules.evaluate(1, "UNKNOWN", completeSnapshot()).action);
        assertEquals(ContinuityRestoreJournalRules.Action.BLOCK,
                ContinuityRestoreJournalRules.evaluate(1, null, completeSnapshot()).action);
    }

    @Test public void missingOrIncompletePreparedSnapshotFailsClosed() {
        Map<String, ContinuityRestoreJournalRules.Entry> incomplete = completeSnapshot();
        incomplete.remove("memory_graph_v1");

        assertEquals(ContinuityRestoreJournalRules.Action.BLOCK,
                ContinuityRestoreJournalRules.evaluate(1, "PREPARED", incomplete).action);
        assertEquals(ContinuityRestoreJournalRules.Action.BLOCK,
                ContinuityRestoreJournalRules.evaluate(1, "PREPARED", null).action);
    }

    @Test public void unknownKeysAndNullValuesForPresentKeysFailClosed() {
        Map<String, ContinuityRestoreJournalRules.Entry> extra = completeSnapshot();
        extra.put("contacts", new ContinuityRestoreJournalRules.Entry(false, null));
        assertEquals(ContinuityRestoreJournalRules.Action.BLOCK,
                ContinuityRestoreJournalRules.evaluate(1, "PREPARED", extra).action);

        Map<String, ContinuityRestoreJournalRules.Entry> nullValue = completeSnapshot();
        nullValue.put("notes", new ContinuityRestoreJournalRules.Entry(true, null));
        assertEquals(ContinuityRestoreJournalRules.Action.BLOCK,
                ContinuityRestoreJournalRules.evaluate(1, "PREPARED", nullValue).action);
    }

    @Test public void absentKeysMayHaveNoValueAndAllowlistIsStable() {
        assertTrue(ContinuityRestoreJournalRules.isAllowedKey("notes"));
        assertTrue(ContinuityRestoreJournalRules.isAllowedKey("idea_versions_v1"));
        assertFalse(ContinuityRestoreJournalRules.isAllowedKey("contacts"));
        assertFalse(ContinuityRestoreJournalRules.isAllowedKey(null));

        String[] keys = ContinuityRestoreJournalRules.keys();
        keys[0] = "contacts";
        assertTrue(ContinuityRestoreJournalRules.isAllowedKey("notes"));
    }


    @Test public void malformedNullEntryAndUnmodifiablePlanFailClosedOrStayImmutable() {
        Map<String, ContinuityRestoreJournalRules.Entry> malformed = completeSnapshot();
        malformed.put("memory_graph_v1", null);
        assertEquals(ContinuityRestoreJournalRules.Action.BLOCK,
                ContinuityRestoreJournalRules.evaluate(1, "PREPARED", malformed).action);

        Map<String, ContinuityRestoreJournalRules.Entry> source = completeSnapshot();
        ContinuityRestoreJournalRules.Plan plan =
                ContinuityRestoreJournalRules.evaluate(1, "PREPARED", source);
        source.put("notes", new ContinuityRestoreJournalRules.Entry(true, "changed later"));
        assertEquals("old notes", plan.before.get("notes").value);
        try {
            plan.before.put("contacts", new ContinuityRestoreJournalRules.Entry(false, null));
            fail("A validated recovery plan must be immutable.");
        } catch (UnsupportedOperationException expected) { }
    }
}
