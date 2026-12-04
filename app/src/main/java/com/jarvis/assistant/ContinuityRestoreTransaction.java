package com.jarvis.assistant;

/**
 * Coordinates the durable phases of an owner-approved memory restore.
 * Persistence is supplied by the Android adapter; tests inject deterministic failures.
 */
public final class ContinuityRestoreTransaction {
    public enum Result {
        CHECKPOINT_FAILED,
        ROLLED_BACK,
        RECOVERY_PENDING,
        RESTORED,
        RESTORED_CLEANUP_PENDING
    }

    public interface Persistence {
        boolean writePreparedJournal();
        boolean applyReplacement();
        boolean markCommitted();
        boolean clearJournal();
        boolean rollbackFromJournal();
    }

    private ContinuityRestoreTransaction() { }

    public static Result execute(Persistence persistence) {
        if (persistence == null) throw new IllegalArgumentException("Persistence is required.");
        final boolean prepared;
        try {
            prepared = persistence.writePreparedJournal();
        } catch (RuntimeException failure) {
            return Result.CHECKPOINT_FAILED;
        }
        if (!prepared) return Result.CHECKPOINT_FAILED;

        final boolean replaced;
        try {
            replaced = persistence.applyReplacement();
        } catch (RuntimeException failure) {
            return rollbackOrPending(persistence);
        }
        if (!replaced) return rollbackOrPending(persistence);

        final boolean committed;
        try {
            committed = persistence.markCommitted();
        } catch (RuntimeException uncertainFailure) {
            // The commit result is ambiguous. Keep the journal for next-open recovery.
            return Result.RECOVERY_PENDING;
        }
        if (!committed) {
            // Do not guess whether COMMITTED reached durable storage.
            return Result.RECOVERY_PENDING;
        }

        try {
            return persistence.clearJournal()
                    ? Result.RESTORED : Result.RESTORED_CLEANUP_PENDING;
        } catch (RuntimeException cleanupFailure) {
            return Result.RESTORED_CLEANUP_PENDING;
        }
    }

    private static Result rollbackOrPending(Persistence persistence) {
        try {
            if (!persistence.rollbackFromJournal()) return Result.RECOVERY_PENDING;
            return Result.ROLLED_BACK;
        } catch (RuntimeException rollbackFailure) {
            return Result.RECOVERY_PENDING;
        }
    }
}
