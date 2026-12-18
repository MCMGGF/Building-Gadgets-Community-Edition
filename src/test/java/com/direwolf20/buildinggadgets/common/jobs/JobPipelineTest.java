package com.direwolf20.buildinggadgets.common.jobs;

import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class JobPipelineTest {

    @Test
    void actionBatchJobPlansSortAndCommitsInChunks() {
        List<PlacementAction> source = Arrays.asList(
                new PlacementAction(PlacementAction.Type.BUILD, new BlockPos(3, 0, 0)),
                new PlacementAction(PlacementAction.Type.BUILD, new BlockPos(1, 0, 0)),
                new PlacementAction(PlacementAction.Type.BUILD, new BlockPos(2, 0, 0))
        );
        List<BlockPos> committedPositions = new ArrayList<>();
        AtomicInteger finished = new AtomicInteger();
        AtomicInteger canceled = new AtomicInteger();

        ActionBatchJob job = new ActionBatchJob(
                source,
                (world, player, action) -> {
                    committedPositions.add(action.getPos());
                    return true;
                },
                finished::incrementAndGet,
                canceled::incrementAndGet,
                Comparator.comparingInt(action -> action.getPos().getX())
        );

        PlacementPlan plan = job.planAsync(Runnable::run).join();

        assertEquals(3, plan.size());
        assertEquals(Arrays.asList(
                new BlockPos(1, 0, 0),
                new BlockPos(2, 0, 0),
                new BlockPos(3, 0, 0)
        ), plan.getActions().stream().map(PlacementAction::getPos).collect(java.util.stream.Collectors.toList()));

        assertTrue(job.commitStep(null, null, 2));
        assertFalse(job.commitStep(null, null, 2));
        assertEquals(Arrays.asList(
                new BlockPos(1, 0, 0),
                new BlockPos(2, 0, 0),
                new BlockPos(3, 0, 0)
        ), committedPositions);
        assertEquals(1, finished.get());

        job.cancel(CancelReason.SHUTDOWN);
        assertEquals(1, canceled.get());
    }

    @Test
    void positionBatchJobCapturesPlansAndCommitsWithHooks() {
        List<BlockPos> positions = Arrays.asList(
                new BlockPos(3, 0, 0),
                new BlockPos(1, 0, 0),
                new BlockPos(2, 0, 0)
        );
        List<BlockPos> committedPositions = new ArrayList<>();
        AtomicInteger beforeCommitCount = new AtomicInteger();
        AtomicInteger beforeCommitStepCount = new AtomicInteger();
        AtomicInteger finished = new AtomicInteger();
        AtomicInteger canceled = new AtomicInteger();

        TrackingPositionBatchJob job = new TrackingPositionBatchJob(
                positions.iterator(),
                pos -> new PlacementAction(PlacementAction.Type.EXCHANGE, pos),
                (world, player, action) -> {
                    committedPositions.add(action.getPos());
                    return true;
                },
                finished::incrementAndGet,
                canceled::incrementAndGet,
                Comparator.comparingInt(action -> action.getPos().getX()),
                beforeCommitCount,
                beforeCommitStepCount
        );

        assertTrue(job.captureStep(null, null, 1));
        assertFalse(job.captureStep(null, null, 10));

        PlacementPlan plan = job.planAsync(Runnable::run).join();

        assertEquals(3, plan.size());
        assertEquals(Arrays.asList(
                new BlockPos(1, 0, 0),
                new BlockPos(2, 0, 0),
                new BlockPos(3, 0, 0)
        ), plan.getActions().stream().map(PlacementAction::getPos).collect(java.util.stream.Collectors.toList()));

        assertTrue(job.commitStep(null, null, 2));
        assertFalse(job.commitStep(null, null, 2));

        assertEquals(Arrays.asList(
                new BlockPos(1, 0, 0),
                new BlockPos(2, 0, 0),
                new BlockPos(3, 0, 0)
        ), committedPositions);
        assertEquals(1, beforeCommitCount.get());
        assertEquals(2, beforeCommitStepCount.get());
        assertEquals(1, finished.get());

        job.cancel(CancelReason.ERROR);
        assertEquals(1, canceled.get());
        assertFalse(job.stillValid(null, null));
    }

    private static final class TrackingPositionBatchJob extends PositionBatchJob {
        private final AtomicInteger beforeCommitCount;
        private final AtomicInteger beforeCommitStepCount;

        private TrackingPositionBatchJob(
                Iterator<BlockPos> source,
                java.util.function.Function<BlockPos, PlacementAction> actionFactory,
                PlacementCommitter committer,
                Runnable finisher,
                Runnable cancelHandler,
                Comparator<PlacementAction> sorter,
                AtomicInteger beforeCommitCount,
                AtomicInteger beforeCommitStepCount) {
            super(source, actionFactory, committer, finisher, cancelHandler, sorter);
            this.beforeCommitCount = beforeCommitCount;
            this.beforeCommitStepCount = beforeCommitStepCount;
        }

        @Override
        protected void beforeCommit(net.minecraft.world.WorldServer world, net.minecraft.entity.player.EntityPlayerMP player, PlacementPlan plan) {
            beforeCommitCount.incrementAndGet();
        }

        @Override
        protected void beforeCommitStep(net.minecraft.world.WorldServer world, net.minecraft.entity.player.EntityPlayerMP player, PlacementPlan plan) {
            beforeCommitStepCount.incrementAndGet();
        }
    }
}
