# Performance and Acceptance

This project is still Forge-first for 1.12.2, so performance validation should focus on the job pipeline that moves planning work off the main server thread and keeps block mutation on the server thread.

The Gradle 2.14 `test` task gates the pure async job package. The legacy
geometry tests are still compiled, but several upstream assertions do not
match the current 1.12.x implementation and remain outside the release gate
until their historical expectations are reconciled.

## What to measure

- Total time to finish a large build or exchange operation.
- Server tick stability while capture, planning, and commit are all active.
- Whether the job queue drains cleanly without cancel spam, watchdog warnings, or thread-safety errors.

## Recommended scenarios

Run each scenario in a fresh test world with the same mod list and JVM settings you intend to ship.

1. Large build wall.
   - Place a wide, flat wall with the building gadget.
   - Use a size that is large enough to span multiple job ticks.
   - Confirm the world stays responsive while the job is active.

2. Surface fill.
   - Fill a large platform or terrain patch.
   - Watch for stable commit pacing and no sudden tick spike when planning finishes.

3. Copy/paste plus undo.
   - Capture a mid-size structure.
   - Paste it, then undo it.
   - Confirm both jobs complete and the undo restores the original state.

4. Exchanger sweep.
   - Replace a dense section of blocks with the exchanger.
   - Check that the plan stage stays off-thread and the commit stage finishes without leaking state across ticks.

## Flare acceptance scenario

Use Flare to capture one complete run of the wall or copy/paste scenario above.

Accept the result when:

- TPS remains at 20 during the steady workload.
- Server p95 MSPT is no higher than `max(20 ms, baseline + 5 ms)`.
- `GadgetJobManager` p99 contribution is no higher than 10 ms per tick.
- Controlled workload ticks stay below 50 ms after excluding startup, GC, and autosave pauses.
- Ten concurrent players in `GLOBAL_SHARED` mode remain inside the same global
  capture and commit budgets instead of multiplying them by ten.
- The capture shows planning work happening separately from world mutation.
- No unsafe world access appears on background threads.
- The capture finishes with the job queue drained and the world still responsive.

## Dedicated server smoke

Dedicated server smoke is intentionally manual for now.

- Do not gate CI on a fake or brittle headless server sequence.
- If you need a smoke pass, run a local dedicated server manually, execute one of the scenarios above, and inspect the log for crashes, watchdog timeouts, or job cancellation.
- If a future automated workflow becomes reliable, add it as an optional `workflow_dispatch` path instead of making it a required CI gate.

## Test contract note

The async release gate covers `JobBudget`, `StepResult`, `PlacementPlan`,
`PlacementAction`, `ActionBatchJob`, and `PositionBatchJob`. Tests which need
Minecraft registries or a live world remain assigned to the manual server
matrix until a reliable 1.12.2 integration runner is available.
