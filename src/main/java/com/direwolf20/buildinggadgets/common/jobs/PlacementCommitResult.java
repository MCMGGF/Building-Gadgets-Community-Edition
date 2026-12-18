package com.direwolf20.buildinggadgets.common.jobs;

public enum PlacementCommitResult {
    COMMITTED(true, false),
    SKIPPED_WORLD_CHANGED(false, false),
    SKIPPED_CHUNK_UNLOADED(false, false),
    SKIPPED_NO_MATERIAL(false, false),
    FAILED(false, true);

    private final boolean applied;
    private final boolean terminal;

    PlacementCommitResult(boolean applied, boolean terminal) {
        this.applied = applied;
        this.terminal = terminal;
    }

    public boolean didApply() {
        return applied;
    }

    public boolean isTerminal() {
        return terminal;
    }
}
