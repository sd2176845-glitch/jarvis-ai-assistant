package com.jarvis.assistant;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class ContinuityRestoreRecoveryTest {
    private static final class Store implements ContinuityRestoreRecovery.Persistence {
        Map<String, String> memory = new LinkedHashMap<>();
        boolean journalPresent = true;
        boolean failApply;
        boolean failClear;
        int applyCount;
        int clearCount;

        Store() {
            memory.put("notes", "partially replaced");
            memory.put("memory_timeline_v1", "new timeline");
        }

        @Override public boolean applyRollback(ContinuityRestoreJournalRules.Plan plan) {
            applyCount++;
            if (failApply) return false;
            for (String key : ContinuityRestoreJournalRules.keys()) {
                ContinuityRestoreJournalRules.Entry entry = plan.before.get(key);
                if (entry.present) memory.put(key, entry.value);
                else memory.remove(key);
            }
            return true;
        }

        @Override public boolean clearJournal() {
            clearCount++;
            if (failClear) return false;
            journalPresent = false;
            return true;
        }
    }

    private ContinuityRestoreJournalRules.Plan preparedPlan() {
        Map<String, ContinuityRestoreJournalRules.Entry> before = new LinkedHashMap<>();
        before.put("notes", new ContinuityRestoreJournalRules.Entry(true, "original notes"));
        before.put("jarvis_notes", new ContinuityRestoreJournalRules.Entry(false, null));
        before.put("memory_timeline_v1", new ContinuityRestoreJournalRules.Entry(true, "original timeline"));
        before.put("memory_graph_v1", new ContinuityRestoreJournalRules.Entry(false, null));
        before.put("idea_versions_v1", new ContinuityRestoreJournalRules.Entry(true, "[]"));
        return ContinuityRestoreJournalRules.evaluate(1, "PREPARED", before);
    }

    @Test public void repeatedPreparedRecoveryRestoresSameBeforeImage() {
        Store store = new Store();
        ContinuityRestoreJournalRules.Plan plan = preparedPlan();
        store.failClear = true;
        assertEquals(ContinuityRestoreRecovery.Result.ROLLBACK_CLEANUP_PENDING,
                ContinuityRestoreRecovery.recover(plan, store));
        assertEquals("original notes", store.memory.get("notes"));
        assertEquals("original timeline", store.memory.get("memory_timeline_v1"));

        store.failClear = false;
        assertEquals(ContinuityRestoreRecovery.Result.ROLLED_BACK,
                ContinuityRestoreRecovery.recover(plan, store));
        assertEquals("original notes", store.memory.get("notes"));
        assertEquals("original timeline", store.memory.get("memory_timeline_v1"));
        assertFalse(store.journalPresent);
        assertEquals(2, store.applyCount);
    }

    @Test public void failedRollbackKeepsJournalForNextAttempt() {
        Store store = new Store();
        store.failApply = true;
        assertEquals(ContinuityRestoreRecovery.Result.ROLLBACK_FAILED,
                ContinuityRestoreRecovery.recover(preparedPlan(), store));
        assertTrue(store.journalPresent);
        assertEquals(0, store.clearCount);
    }

    @Test public void committedRecoveryOnlyRetriesCleanupAndNeverTouchesMemory() {
        Store store = new Store();
        Map<String, ContinuityRestoreJournalRules.Entry> ignored = new LinkedHashMap<>();
        ContinuityRestoreJournalRules.Plan committed =
                ContinuityRestoreJournalRules.evaluate(1, "COMMITTED", ignored);
        Map<String, String> before = new LinkedHashMap<>(store.memory);
        store.failClear = true;
        assertEquals(ContinuityRestoreRecovery.Result.COMMITTED_CLEANUP_PENDING,
                ContinuityRestoreRecovery.recover(committed, store));
        store.failClear = false;
        assertEquals(ContinuityRestoreRecovery.Result.COMMITTED_CLEANED,
                ContinuityRestoreRecovery.recover(committed, store));
        assertEquals(before, store.memory);
        assertEquals(0, store.applyCount);
        assertFalse(store.journalPresent);
    }

    @Test public void malformedPlanFailsClosedWithoutPersistenceWrites() {
        Store store = new Store();
        ContinuityRestoreJournalRules.Plan blocked =
                ContinuityRestoreJournalRules.evaluate(9, "PREPARED", null);
        assertEquals(ContinuityRestoreRecovery.Result.BLOCKED,
                ContinuityRestoreRecovery.recover(blocked, store));
        assertEquals(0, store.applyCount);
        assertEquals(0, store.clearCount);
        assertTrue(store.journalPresent);
    }

    @Test public void nullInputsFailClosed() {
        Store store = new Store();
        assertEquals(ContinuityRestoreRecovery.Result.BLOCKED,
                ContinuityRestoreRecovery.recover(null, store));
        assertEquals(ContinuityRestoreRecovery.Result.BLOCKED,
                ContinuityRestoreRecovery.recover(preparedPlan(), null));
    }
}
