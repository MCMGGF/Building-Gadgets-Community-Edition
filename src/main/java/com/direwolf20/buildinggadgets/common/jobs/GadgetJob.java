package com.direwolf20.buildinggadgets.common.jobs;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public interface GadgetJob {
    boolean captureStep(WorldServer world, EntityPlayerMP player, int budget);

    default StepResult capture(JobContext context, JobBudget budget) {
        if (context == null || budget == null || !budget.hasSnapshotBudget())
            return StepResult.blocked();
        int requested = budget.getSnapshotBlocks();
        return captureStep(context.getWorld(), context.getPlayer(), requested)
                ? StepResult.more(requested, 0, 0)
                : StepResult.done(requested, 0, 0);
    }

    CompletableFuture<PlacementPlan> planAsync(Executor executor);

    default CompletableFuture<PlacementPlan> planAsync(JobContext context, Executor executor) {
        return planAsync(executor);
    }

    boolean commitStep(WorldServer world, EntityPlayerMP player, int budget);

    default StepResult commit(JobContext context, JobBudget budget) {
        if (context == null || budget == null || !budget.hasCommitBudget())
            return StepResult.blocked();
        int requested = budget.getCommitBlocks();
        return commitStep(context.getWorld(), context.getPlayer(), requested)
                ? StepResult.more(requested, 0, 0)
                : StepResult.done(requested, 0, 0);
    }

    void cancel(CancelReason reason);

    default void cancel(JobContext context, CancelReason reason) {
        cancel(reason);
    }

    default boolean stillValid(EntityPlayerMP player, ItemStack originalTool) {
        return player != null && !player.isDead;
    }

    default boolean stillValid(JobContext context) {
        return context != null && stillValid(context.getPlayer(), context.getOriginalTool());
    }
}
