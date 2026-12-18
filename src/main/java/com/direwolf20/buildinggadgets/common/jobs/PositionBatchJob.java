package com.direwolf20.buildinggadgets.common.jobs;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.function.Predicate;

public class PositionBatchJob implements GadgetJob {
    private final Iterator<BlockPos> source;
    private final Predicate<BlockPos> captureFilter;
    private final Function<BlockPos, PlacementAction> actionFactory;
    private final PlacementCommitter committer;
    private final Runnable finisher;
    private final Runnable cancelHandler;
    private final Comparator<PlacementAction> sorter;
    private final List<BlockPos> captured;

    private volatile PlacementPlan plan;
    private Iterator<PlacementAction> commitIterator;
    private boolean captureFinished;
    private boolean commitStarted;
    private boolean finished;
    private boolean cancelled;

    public PositionBatchJob(
            Iterator<BlockPos> source,
            Function<BlockPos, PlacementAction> actionFactory,
            PlacementCommitter committer,
            Runnable finisher,
            Runnable cancelHandler,
            Comparator<PlacementAction> sorter) {
        this(source, pos -> true, actionFactory, committer, finisher, cancelHandler, sorter);
    }

    public PositionBatchJob(
            Iterator<BlockPos> source,
            Predicate<BlockPos> captureFilter,
            Function<BlockPos, PlacementAction> actionFactory,
            PlacementCommitter committer,
            Runnable finisher,
            Runnable cancelHandler,
            Comparator<PlacementAction> sorter) {
        this.source = Objects.requireNonNull(source);
        this.captureFilter = Objects.requireNonNull(captureFilter);
        this.actionFactory = Objects.requireNonNull(actionFactory);
        this.committer = Objects.requireNonNull(committer);
        this.finisher = finisher == null ? () -> { } : finisher;
        this.cancelHandler = cancelHandler == null ? () -> { } : cancelHandler;
        this.sorter = sorter;
        this.captured = new ArrayList<>();
    }

    @Override
    public boolean captureStep(WorldServer world, EntityPlayerMP player, int budget) {
        if (captureFinished)
            return false;

        int remaining = Math.max(1, budget);
        while (remaining-- > 0 && source.hasNext()) {
            BlockPos next = new BlockPos(source.next());
            if (captureFilter.test(next))
                captured.add(next);
        }

        captureFinished = !source.hasNext();
        return !captureFinished;
    }

    @Override
    public StepResult capture(JobContext context, JobBudget budget) {
        if (captureFinished)
            return StepResult.done(0, 0, 0);
        if (budget == null || !budget.hasSnapshotBudget())
            return StepResult.blocked();

        int processed = 0;
        while (budget.canProcessSnapshot(processed) && source.hasNext()) {
            BlockPos next = new BlockPos(source.next());
            processed++;
            if (captureFilter.test(next))
                captured.add(next);
        }

        captureFinished = !source.hasNext();
        return captureFinished
                ? StepResult.done(processed, processed, 0)
                : StepResult.more(processed, processed, 0);
    }

    @Override
    public CompletableFuture<PlacementPlan> planAsync(Executor executor) {
        return CompletableFuture.supplyAsync(() -> {
            List<PlacementAction> actions = new ArrayList<>(captured.size());
            for (BlockPos pos : captured) {
                actions.add(actionFactory.apply(pos));
            }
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
        beforeCommitStep(world, player, currentPlan);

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
        beforeCommitStep(world, player, currentPlan);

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

    @Override
    public boolean stillValid(EntityPlayerMP player, ItemStack originalTool) {
        return player != null && !player.isDead;
    }

    protected void beforeCommit(WorldServer world, EntityPlayerMP player, PlacementPlan plan) {
    }

    protected void beforeCommitStep(WorldServer world, EntityPlayerMP player, PlacementPlan plan) {
    }

    private void finishOnce() {
        if (!finished) {
            finished = true;
            finisher.run();
        }
    }
}
