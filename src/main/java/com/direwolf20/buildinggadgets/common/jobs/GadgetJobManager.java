package com.direwolf20.buildinggadgets.common.jobs;

import com.direwolf20.buildinggadgets.common.BuildingGadgets;
import com.direwolf20.buildinggadgets.common.config.SyncedConfig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

public final class GadgetJobManager {
    public static final GadgetJobManager INSTANCE = new GadgetJobManager();
    private static final String MODE_GLOBAL_SHARED = "GLOBAL_SHARED";
    private static final String MODE_PER_PLAYER = "PER_PLAYER";

    private final Map<UUID, RunningJob> runningJobs = new LinkedHashMap<>();
    private ExecutorService planningExecutor;
    private int planningThreads;
    private long tickCounter;
    private int captureCursor;
    private int commitCursor;
    private boolean registered;

    private GadgetJobManager() {
    }

    public static void register() {
        INSTANCE.registerInternal();
    }

    public static boolean submit(EntityPlayerMP player, ItemStack tool, GadgetJob job) {
        return submitResult(player, tool, job).isAccepted();
    }

    public static SubmitResult submit(EntityPlayerMP player, EnumHand hand, ItemStack tool, GadgetJob job) {
        return INSTANCE.submitInternal(player, hand, tool, job);
    }

    public static SubmitResult submitResult(EntityPlayerMP player, ItemStack tool, GadgetJob job) {
        return INSTANCE.submitInternal(player, null, tool, job);
    }

    public static void shutdown() {
        INSTANCE.shutdownInternal();
    }

    public static void onConfigReload() {
        INSTANCE.onConfigReloadInternal();
    }

    private void registerInternal() {
        if (registered)
            return;
        MinecraftForge.EVENT_BUS.register(this);
        registered = true;
    }

    private SubmitResult submitInternal(EntityPlayerMP player, EnumHand hand, ItemStack tool, GadgetJob job) {
        if (player == null || job == null)
            return SubmitResult.INVALID_PLAYER;
        if (!(player.world instanceof WorldServer) || player.world.isRemote)
            return SubmitResult.INVALID_WORLD;
        if (tool == null || tool.isEmpty())
            return SubmitResult.INVALID_TOOL;

        UUID playerId = player.getUniqueID();
        if (runningJobs.containsKey(playerId)) {
            player.sendStatusMessage(new TextComponentTranslation("message.gadget.jobbusy"), true);
            return SubmitResult.BUSY;
        }

        JobContext context = JobContext.capture(player, hand, tool, tickCounter);
        if (context == null)
            return SubmitResult.INVALID_TOOL;

        if (!SyncedConfig.enableAsyncPlanning) {
            runSynchronously(context, job);
            return SubmitResult.ACCEPTED;
        }

        runningJobs.put(playerId, new RunningJob(context, job));
        return SubmitResult.ACCEPTED;
    }

    private void runSynchronously(JobContext context, GadgetJob job) {
        Executor inline = new Executor() {
            @Override
            public void execute(Runnable runnable) {
                runnable.run();
            }
        };
        try {
            while (true) {
                StepResult capture = job.capture(context, JobBudget.snapshotOnly(Integer.MAX_VALUE));
                if (capture.getStatus() == StepResult.Status.BLOCKED)
                    break;
                if (capture.getStatus() == StepResult.Status.FAILED || capture.getStatus() == StepResult.Status.CANCELLED)
                    return;
                if (capture.getStatus() == StepResult.Status.DONE)
                    break;
            }

            CompletableFuture<PlacementPlan> planFuture = job.planAsync(context, inline);
            PlacementPlan plan = planFuture.get();
            if (plan == null)
                plan = PlacementPlan.empty();

            while (true) {
                StepResult commit = job.commit(context, JobBudget.commitOnly(Integer.MAX_VALUE));
                if (commit.getStatus() == StepResult.Status.BLOCKED)
                    break;
                if (commit.getStatus() == StepResult.Status.FAILED || commit.getStatus() == StepResult.Status.CANCELLED)
                    return;
                if (commit.getStatus() == StepResult.Status.DONE)
                    break;
            }
        } catch (Exception e) {
            BuildingGadgets.logger.error("Failed to run gadget job synchronously", e);
            job.cancel(context, CancelReason.ERROR);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END)
            return;

        tickCounter++;
        if (runningJobs.isEmpty())
            return;

        ensureExecutor();
        SchedulerMode mode = SchedulerMode.fromConfig(SyncedConfig.schedulerMode);
        if (mode == SchedulerMode.GLOBAL_SHARED) {
            tickSharedCapture();
            tickPlanning();
            tickSharedCommit();
        } else {
            tickPerPlayer();
        }
        cleanupFinishedJobs();
    }

    private void tickSharedCapture() {
        List<RunningJob> jobs = snapshotJobs(JobState.CAPTURING);
        if (jobs.isEmpty())
            return;

        int remaining = Math.max(1, SyncedConfig.globalSnapshotBlocksPerTick);
        long deadline = deadlineFromMicros(SyncedConfig.globalSnapshotTimeBudgetMicros);
        int start = Math.floorMod(captureCursor, jobs.size());
        int visited = 0;
        while (visited < jobs.size() && remaining > 0 && System.nanoTime() < deadline) {
            RunningJob job = jobs.get((start + visited) % jobs.size());
            int slice = Math.min(remaining, Math.max(1, SyncedConfig.snapshotBlocksPerTick));
            int processed = job.stepCapture(slice, Math.min(deadline, deadlineFromMicros(SyncedConfig.snapshotTimeBudgetMicros)));
            remaining -= Math.max(1, processed);
            visited++;
        }
        captureCursor = (start + Math.max(1, visited)) % jobs.size();
    }

    private void tickSharedCommit() {
        List<RunningJob> jobs = snapshotJobs(JobState.COMMITTING);
        if (jobs.isEmpty())
            return;

        int remaining = Math.max(1, SyncedConfig.globalCommitBlocksPerTick);
        long deadline = deadlineFromMicros(SyncedConfig.globalCommitTimeBudgetMicros);
        int start = Math.floorMod(commitCursor, jobs.size());
        int visited = 0;
        while (visited < jobs.size() && remaining > 0 && System.nanoTime() < deadline) {
            RunningJob job = jobs.get((start + visited) % jobs.size());
            int slice = Math.min(remaining, Math.max(1, SyncedConfig.commitBlocksPerTick));
            int processed = job.stepCommit(slice, Math.min(deadline, deadlineFromMicros(SyncedConfig.commitTimeBudgetMicros)));
            remaining -= Math.max(1, processed);
            visited++;
        }
        commitCursor = (start + Math.max(1, visited)) % jobs.size();
    }

    private void tickPerPlayer() {
        List<RunningJob> jobs = snapshotJobs(null);
        for (RunningJob job : jobs) {
            if (job.state == JobState.CAPTURING) {
                job.stepCapture(
                        Math.max(1, SyncedConfig.snapshotBlocksPerTick),
                        deadlineFromMicros(SyncedConfig.snapshotTimeBudgetMicros));
            }
            if (job.state == JobState.PLANNING) {
                job.pollPlanning();
            }
            if (job.state == JobState.COMMITTING) {
                job.stepCommit(
                        Math.max(1, SyncedConfig.commitBlocksPerTick),
                        deadlineFromMicros(SyncedConfig.commitTimeBudgetMicros));
            }
        }
    }

    private void tickPlanning() {
        List<RunningJob> jobs = snapshotJobs(JobState.PLANNING);
        for (RunningJob job : jobs) {
            job.pollPlanning();
        }
    }

    private List<RunningJob> snapshotJobs(JobState state) {
        List<RunningJob> jobs = new ArrayList<>();
        for (RunningJob job : runningJobs.values()) {
            if (state == null || job.state == state) {
                jobs.add(job);
            }
        }
        return jobs;
    }

    private void cleanupFinishedJobs() {
        Iterator<Map.Entry<UUID, RunningJob>> iterator = runningJobs.entrySet().iterator();
        while (iterator.hasNext()) {
            RunningJob job = iterator.next().getValue();
            if (job.state.isTerminal()) {
                iterator.remove();
            }
        }
    }

    private void shutdownInternal() {
        for (RunningJob job : new ArrayList<>(runningJobs.values())) {
            job.cancel(CancelReason.SHUTDOWN);
        }
        runningJobs.clear();

        if (planningExecutor != null) {
            planningExecutor.shutdownNow();
            try {
                planningExecutor.awaitTermination(2, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            planningExecutor = null;
            planningThreads = 0;
        }
    }

    private void onConfigReloadInternal() {
        if (!hasPlanningJobs())
            ensureExecutor();
    }

    private boolean hasPlanningJobs() {
        for (RunningJob job : runningJobs.values()) {
            if (job.state == JobState.PLANNING)
                return true;
        }
        return false;
    }

    private static long deadlineFromMicros(int micros) {
        long now = System.nanoTime();
        long deadline = now + Math.max(1L, micros) * 1000L;
        return deadline < now ? Long.MAX_VALUE : deadline;
    }

    private void ensureExecutor() {
        int wantedThreads = Math.max(1, SyncedConfig.planningThreads);
        if (planningExecutor != null && !planningExecutor.isShutdown() && planningThreads == wantedThreads)
            return;

        if (planningExecutor != null && hasPlanningJobs())
            return;

        if (planningExecutor != null) {
            planningExecutor.shutdownNow();
        }

        planningThreads = wantedThreads;
        planningExecutor = Executors.newFixedThreadPool(planningThreads, new ThreadFactory() {
            private int id;

            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "BuildingGadgets-Plan-" + id++);
                thread.setDaemon(true);
                return thread;
            }
        });
    }

    private enum SchedulerMode {
        GLOBAL_SHARED,
        PER_PLAYER;

        static SchedulerMode fromConfig(String value) {
            if (value == null)
                return GLOBAL_SHARED;
            for (SchedulerMode mode : values()) {
                if (mode.name().equalsIgnoreCase(value.trim()))
                    return mode;
            }
            return GLOBAL_SHARED;
        }
    }

    private enum JobState {
        CAPTURING,
        PLANNING,
        COMMITTING,
        DONE,
        CANCELLED,
        FAILED;

        boolean isTerminal() {
            return this == DONE || this == CANCELLED || this == FAILED;
        }
    }

    private final class RunningJob {
        private final JobContext context;
        private final GadgetJob job;
        private CompletableFuture<PlacementPlan> planFuture;
        private JobState state = JobState.CAPTURING;
        private long lastProgressTick = tickCounter;
        private boolean cancelNotified;

        private RunningJob(JobContext context, GadgetJob job) {
            this.context = context;
            this.job = job;
        }

        private boolean isTimedOut() {
            return tickCounter - lastProgressTick > Math.max(20, SyncedConfig.jobTimeoutTicks);
        }

        private boolean validate() {
            return context.matchesCurrentTool() && job.stillValid(context);
        }

        private int stepCapture(int budget, long deadlineNanos) {
            if (state != JobState.CAPTURING)
                return 0;
            if (!validate()) {
                cancel(CancelReason.PLAYER_INVALID);
                return 0;
            }
            if (isTimedOut()) {
                cancel(CancelReason.TIMEOUT);
                return 0;
            }

            StepResult result = job.capture(context, JobBudget.snapshotUntil(budget, deadlineNanos));
            if (result.madeProgress())
                lastProgressTick = tickCounter;
            if (result.getStatus() == StepResult.Status.DONE) {
                state = JobState.PLANNING;
                startPlanning();
            } else if (result.getStatus() == StepResult.Status.FAILED || result.getStatus() == StepResult.Status.CANCELLED) {
                cancel(CancelReason.ERROR);
            }
            return result.getProcessed();
        }

        private void startPlanning() {
            if (state != JobState.PLANNING)
                return;
            ensureExecutor();
            planFuture = job.planAsync(context, planningExecutor);
            if (planFuture != null && planFuture.isDone()) {
                pollPlanning();
            }
        }

        private void pollPlanning() {
            if (state != JobState.PLANNING || planFuture == null)
                return;
            if (!validate()) {
                cancel(CancelReason.PLAYER_INVALID);
                return;
            }
            if (!planFuture.isDone())
                return;
            try {
                PlacementPlan plan = planFuture.get();
                if (plan == null)
                    plan = PlacementPlan.empty();
                lastProgressTick = tickCounter;
                state = JobState.COMMITTING;
            } catch (Exception e) {
                BuildingGadgets.logger.error("Failed to plan gadget job", e);
                cancel(CancelReason.ERROR);
            }
        }

        private int stepCommit(int budget, long deadlineNanos) {
            if (state != JobState.COMMITTING)
                return 0;
            if (!validate()) {
                cancel(CancelReason.PLAYER_INVALID);
                return 0;
            }
            if (isTimedOut()) {
                cancel(CancelReason.TIMEOUT);
                return 0;
            }

            StepResult result = job.commit(context, JobBudget.commitUntil(budget, deadlineNanos));
            if (result.madeProgress())
                lastProgressTick = tickCounter;
            if (result.getStatus() == StepResult.Status.DONE) {
                state = JobState.DONE;
            } else if (result.getStatus() == StepResult.Status.FAILED || result.getStatus() == StepResult.Status.CANCELLED) {
                cancel(CancelReason.ERROR);
            }
            return result.getProcessed();
        }

        private void cancel(CancelReason reason) {
            if (state.isTerminal())
                return;
            state = reason == CancelReason.ERROR ? JobState.FAILED : JobState.CANCELLED;
            if (planFuture != null) {
                planFuture.cancel(true);
            }
            if (!cancelNotified) {
                cancelNotified = true;
                job.cancel(context, reason);
            }
        }
    }
}
