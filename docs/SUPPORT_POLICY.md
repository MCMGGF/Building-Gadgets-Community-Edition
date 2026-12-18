# Building Gadgets CE Support Policy

Building Gadgets Community Edition supports Minecraft 1.12.2 only.

## Phase 1: Forge-first

- Build and publish a Forge 1.12.2 jar.
- Keep the runtime free of Cleanroom/CRL-only dependencies.
- Prioritize server tick stability for large building, exchanging, copy/paste, destruction, and undo operations.

## Phase 2: Forge plus Cleanroom validation

- Add Cleanroom/CRL runtime validation once the Forge-first job pipeline is stable.
- Keep CRL-specific code behind a small compatibility layer.
- Avoid introducing CRL-only behavior into core gadget logic during this phase.

## Phase 3: CRL-only

- Move the release target to Cleanroom/CRL.
- Remove Forge-first compatibility constraints that no longer serve the supported runtime.
- Revisit the build toolchain and Java baseline after the CRL-only switch.

## Threading rule

Background threads may only process immutable or job-owned data such as positions, block-state snapshots, NBT payloads, material summaries, and ordering decisions. Direct `World`, `TileEntity`, Forge event, capability, inventory mutation, entity spawning, and block mutation work remains on the server thread.

## Performance validation

Follow [Performance and Acceptance](PERFORMANCE_AND_ACCEPTANCE.md) for the current profiling checklist, Flare acceptance scenario, and the dedicated-server smoke policy.
