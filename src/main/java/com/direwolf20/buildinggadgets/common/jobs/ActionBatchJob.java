package com.direwolf20.buildinggadgets.common.jobs;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class ActionBatchJob implements GadgetJob {
    private final Collection<PlacementAction> source;
    private final PlacementCommitter committer;
    private final Runnable finisher;
    private final Runnable cancelHandler;
    private final Comparator<PlacementAction> sorter;

    private volatile PlacementPlan plan;
    private Iterator<PlacementAction> commitIterator;
    private boolean commitStarted;
    private boolean finished;
    private boolean cancelled;

    public ActionBatchJob(Collection<PlacementAction> source, PlacementCommitter committer, Runnable finisher, Runnable cancelHandler, Comparator<PlacementAction> sorter) {
        this.source = source;
        this.committer = committer;
        this.finisher = finisher == null ? () -> { } : finisher;
        this.cancelHandler = cancelHandler == null ? () -> { } : cancelHandler;
        this.sorter = sorter;
    }

    @Override
    public boolean captureStep(WorldServer world, EntityPlayerMP player, int budget) {
        return false;
    }

    @Override
    public CompletableFuture<PlacementPlan> planAsync(Executor executor) {
        return CompletableFuture.supplyAsync(() -> {
            List<PlacementAction> actions = new ArrayList<>(source);
            if (sorter != null)
                actions.sort(sorter);
            return PlacementPlan.copyOf(actions);
        }, executor).thenApply(placementPlan -> {
            plan = placementPlan;
            return placementPlan;
        });
    }

    @Override
    public boolean commitStep(WorldServer world, EntityPlayerMP player, int budget) {
        PlacementPlan currentPlan = plan;
        if (currentPlan == null)
            return true;

        if (!commitStarted) {
            beforeCommit(world, player, currentPlan);
            commitIterator = currentPlan.iterator();
            commitStarted = true;
        }

        int remaining = Math.max(1, budget);
        while (remaining-- > 0 && commitIterator.hasNext()) {
            committer.commit(world, player, commitIterator.next());
        }

        boolean hasMore = commitIterator.hasNext();
        if (!hasMore)
            finisher.run();
        return hasMore;
    }

    @Override
    public StepResult commit(JobContext context, JobBudget budget) {
        PlacementPlan currentPlan = plan;
        if (currentPlan == null || budget == null || !budget.hasCommitBudget())
            return StepResult.blocked();

        WorldServer world = context.getWorld();
        EntityPlayerMP player = context.getPlayer();
        if (!commitStarted) {
            beforeCommit(world, player, currentPlan);
            commitIterator = currentPlan.iterator();
            commitStarted = true;
        }

        int processed = 0;
        int succeeded = 0;
        int skipped = 0;
        while (budget.canProcessCommit(processed) && commitIterator.hasNext()) {
            PlacementAction action = commitIterator.next();
            processed++;
            if (!world.isBlockLoaded(action.getPos())) {
                skipped++;
                continue;
            }
            PlacementCommitResult result = committer.commitResult(world, player, action);
            if (result.didApply())
                succeeded++;
            else
                skipped++;
            if (result.isTerminal())
                return StepResult.failed("Placement commit failed");
        }

        boolean hasMore = commitIterator.hasNext();
        if (!hasMore)
            finishOnce();
        return hasMore
                ? StepResult.more(processed, succeeded, skipped)
                : StepResult.done(processed, succeeded, skipped);
    }

    @Override
    public void cancel(CancelReason reason) {
        if (!cancelled) {
            cancelled = true;
            cancelHandler.run();
        }
    }

    protected void beforeCommit(WorldServer world, EntityPlayerMP player, PlacementPlan plan) {
    }

    private void finishOnce() {
        if (!finished) {
            finished = true;
            finisher.run();
        }
    }
}
