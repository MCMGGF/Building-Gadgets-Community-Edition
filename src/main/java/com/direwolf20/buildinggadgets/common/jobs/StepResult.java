package com.direwolf20.buildinggadgets.common.jobs;

public final class StepResult {
    public enum Status {
        MORE,
        DONE,
        BLOCKED,
        FAILED,
        CANCELLED
    }

    private final Status status;
    private final int processed;
    private final int succeeded;
    private final int skipped;
    private final String failure;

    private StepResult(Status status, int processed, int succeeded, int skipped, String failure) {
        this.status = status;
        this.processed = Math.max(0, processed);
        this.succeeded = Math.max(0, succeeded);
        this.skipped = Math.max(0, skipped);
        this.failure = failure;
    }

    public static StepResult more(int processed, int succeeded, int skipped) {
        return new StepResult(Status.MORE, processed, succeeded, skipped, null);
    }

    public static StepResult done(int processed, int succeeded, int skipped) {
        return new StepResult(Status.DONE, processed, succeeded, skipped, null);
    }

    public static StepResult blocked() {
        return new StepResult(Status.BLOCKED, 0, 0, 0, null);
    }

    public static StepResult failed(String failure) {
        return new StepResult(Status.FAILED, 0, 0, 0, failure);
    }

    public static StepResult cancelled() {
        return new StepResult(Status.CANCELLED, 0, 0, 0, null);
    }

    public Status getStatus() {
        return status;
    }

    public int getProcessed() {
        return processed;
    }

    public int getSucceeded() {
        return succeeded;
    }

    public int getSkipped() {
        return skipped;
    }

    public String getFailure() {
        return failure;
    }

    public boolean madeProgress() {
        return processed > 0 || status == Status.DONE;
    }

    public boolean isTerminal() {
        return status == Status.DONE || status == Status.FAILED || status == Status.CANCELLED;
    }
}
