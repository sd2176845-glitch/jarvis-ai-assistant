package com.jarvis.assistant;

import org.junit.Test;
import static org.junit.Assert.*;

public class ContinuityRestoreTransactionTest {
    private static final class FakePersistence implements ContinuityRestoreTransaction.Persistence {
        boolean prepared;
        boolean replacement;
        boolean committed;
        boolean journalCleared;
        boolean rollback;
        boolean failPrepare;
        boolean failReplacement;
        boolean failCommit;
        boolean failCleanup;
        boolean failRollback;

        @Override public boolean writePreparedJournal() {
            if (failPrepare) return false;
            prepared = true;
            return true;
        }
        @Override public boolean applyReplacement() {
            if (failReplacement) return false;
            replacement = true;
            return true;
        }
        @Override public boolean markCommitted() {
            if (failCommit) return false;
            committed = true;
            return true;
        }
        @Override public boolean clearJournal() {
            if (failCleanup) return false;
            journalCleared = true;
            return true;
        }
        @Override public boolean rollbackFromJournal() {
            if (failRollback) return false;
            rollback = true;
            replacement = false;
            journalCleared = true;
            return true;
        }
    }

    @Test public void checkpointFailureNeverStartsReplacement() {
        FakePersistence store = new FakePersistence();
        store.failPrepare = true;
        assertEquals(ContinuityRestoreTransaction.Result.CHECKPOINT_FAILED,
                ContinuityRestoreTransaction.execute(store));
        assertFalse(store.replacement);
        assertFalse(store.committed);
    }

    @Test public void partialReplacementFailureRollsBackAndClearsJournal() {
        FakePersistence store = new FakePersistence();
        store.failReplacement = true;
        assertEquals(ContinuityRestoreTransaction.Result.ROLLED_BACK,
                ContinuityRestoreTransaction.execute(store));
        assertTrue(store.prepared);
        assertTrue(store.rollback);
        assertFalse(store.replacement);
        assertTrue(store.journalCleared);
    }

    @Test public void failedRollbackLeavesPreparedJournalForRecoveryRetry() {
        FakePersistence store = new FakePersistence();
        store.failReplacement = true;
        store.failRollback = true;
        assertEquals(ContinuityRestoreTransaction.Result.RECOVERY_PENDING,
                ContinuityRestoreTransaction.execute(store));
        assertTrue(store.prepared);
        assertFalse(store.journalCleared);
    }

    @Test public void ambiguousCommitFailureKeepsJournalForNextOpenRecovery() {
        FakePersistence store = new FakePersistence();
        store.failCommit = true;
        assertEquals(ContinuityRestoreTransaction.Result.RECOVERY_PENDING,
                ContinuityRestoreTransaction.execute(store));
        assertTrue(store.replacement);
        assertFalse(store.journalCleared);
    }

    @Test public void successfulRestoreWithCleanupFailureRemainsCommitted() {
        FakePersistence store = new FakePersistence();
        store.failCleanup = true;
        assertEquals(ContinuityRestoreTransaction.Result.RESTORED_CLEANUP_PENDING,
                ContinuityRestoreTransaction.execute(store));
        assertTrue(store.replacement);
        assertTrue(store.committed);
        assertFalse(store.journalCleared);
        assertFalse(store.rollback);
    }

    @Test public void fullRestoreCompletesAllPhases() {
        FakePersistence store = new FakePersistence();
        assertEquals(ContinuityRestoreTransaction.Result.RESTORED,
                ContinuityRestoreTransaction.execute(store));
        assertTrue(store.prepared);
        assertTrue(store.replacement);
        assertTrue(store.committed);
        assertTrue(store.journalCleared);
    }
}
