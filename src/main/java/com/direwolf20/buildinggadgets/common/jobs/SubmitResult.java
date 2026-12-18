package com.direwolf20.buildinggadgets.common.jobs;

public enum SubmitResult {
    ACCEPTED(true),
    BUSY(false),
    INVALID_PLAYER(false),
    INVALID_TOOL(false),
    INVALID_WORLD(false),
    FAILED(false);

    private final boolean accepted;

    SubmitResult(boolean accepted) {
        this.accepted = accepted;
    }

    public boolean isAccepted() {
        return accepted;
    }
}
