package com.jarvis.assistant;

/**
 * Executes one idempotent recovery attempt for a validated restore journal.
 * Re-running with the same PREPARED snapshot is safe: applying the same before-image
 * repeatedly restores the same allowlisted values and presence bits.
 */
public final class ContinuityRestoreRecovery {
    public enum Result {
        NO_JOURNAL,
        ROLLED_BACK,
        ROLLBACK_CLEANUP_PENDING,
        ROLLBACK_FAILED,
        COMMITTED_CLEANED,
        COMMITTED_CLEANUP_PENDING,
        BLOCKED
    }

    public interface Persistence {
        boolean applyRollback(ContinuityRestoreJournalRules.Plan plan);
        boolean clearJournal();
    }

    private ContinuityRestoreRecovery() { }

    public static Result recover(ContinuityRestoreJournalRules.Plan plan,
                                 Persistence persistence) {
        if (plan == null || persistence == null) return Result.BLOCKED;
        if (plan.action == ContinuityRestoreJournalRules.Action.BLOCK) return Result.BLOCKED;

        if (plan.action == ContinuityRestoreJournalRules.Action.CLEANUP) {
            try {
                return persistence.clearJournal()
                        ? Result.COMMITTED_CLEANED : Result.COMMITTED_CLEANUP_PENDING;
            } catch (RuntimeException failure) {
                return Result.COMMITTED_CLEANUP_PENDING;
            }
        }

        if (plan.action != ContinuityRestoreJournalRules.Action.ROLLBACK) return Result.BLOCKED;
        try {
            if (!persistence.applyRollback(plan)) return Result.ROLLBACK_FAILED;
        } catch (RuntimeException failure) {
            return Result.ROLLBACK_FAILED;
        }
        try {
            return persistence.clearJournal()
                    ? Result.ROLLED_BACK : Result.ROLLBACK_CLEANUP_PENDING;
        } catch (RuntimeException failure) {
            return Result.ROLLBACK_CLEANUP_PENDING;
        }
    }
}
