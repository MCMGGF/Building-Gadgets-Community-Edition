package com.direwolf20.buildinggadgets.common.jobs;

public final class JobBudget {
    private final int snapshotBlocks;
    private final int commitBlocks;
    private final long deadlineNanos;

    private JobBudget(int snapshotBlocks, int commitBlocks, long deadlineNanos) {
        this.snapshotBlocks = Math.max(0, snapshotBlocks);
        this.commitBlocks = Math.max(0, commitBlocks);
        this.deadlineNanos = deadlineNanos;
    }

    public static JobBudget snapshotOnly(int blocks, int timeBudgetMicros) {
        return new JobBudget(blocks, 0, deadline(timeBudgetMicros));
    }

    public static JobBudget commitOnly(int blocks, int timeBudgetMicros) {
        return new JobBudget(0, blocks, deadline(timeBudgetMicros));
    }

    static JobBudget snapshotUntil(int blocks, long deadlineNanos) {
        return new JobBudget(blocks, 0, deadlineNanos);
    }

    static JobBudget commitUntil(int blocks, long deadlineNanos) {
        return new JobBudget(0, blocks, deadlineNanos);
    }

    public static JobBudget snapshotOnly(int blocks) {
        return snapshotOnly(blocks, Integer.MAX_VALUE);
    }

    public static JobBudget commitOnly(int blocks) {
        return commitOnly(blocks, Integer.MAX_VALUE);
    }

    private static long deadline(int micros) {
        if (micros == Integer.MAX_VALUE)
            return Long.MAX_VALUE;
        long nanos = Math.max(1L, micros) * 1000L;
        long now = System.nanoTime();
        long deadline = now + nanos;
        return deadline < now ? Long.MAX_VALUE : deadline;
    }

    public int getSnapshotBlocks() {
        return snapshotBlocks;
    }

    public int getCommitBlocks() {
        return commitBlocks;
    }

    public boolean hasSnapshotBudget() {
        return snapshotBlocks > 0 && hasTimeRemaining();
    }

    public boolean hasCommitBudget() {
        return commitBlocks > 0 && hasTimeRemaining();
    }

    public boolean canProcessSnapshot(int processed) {
        return processed < snapshotBlocks && hasTimeRemaining();
    }

    public boolean canProcessCommit(int processed) {
        return processed < commitBlocks && hasTimeRemaining();
    }

    public boolean hasTimeRemaining() {
        return System.nanoTime() < deadlineNanos;
    }
}
