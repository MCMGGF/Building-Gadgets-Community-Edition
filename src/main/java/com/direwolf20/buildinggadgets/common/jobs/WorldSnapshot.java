package com.direwolf20.buildinggadgets.common.jobs;

import com.google.common.collect.ImmutableMap;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;

import java.util.Map;

public final class WorldSnapshot {
    private final ImmutableMap<BlockPos, IBlockState> states;

    private WorldSnapshot(Map<BlockPos, IBlockState> states) {
        this.states = ImmutableMap.copyOf(states);
    }

    public static WorldSnapshot copyOf(Map<BlockPos, IBlockState> states) {
        return new WorldSnapshot(states);
    }

    public IBlockState getState(BlockPos pos) {
        return states.get(pos);
    }

    public ImmutableMap<BlockPos, IBlockState> getStates() {
        return states;
    }
}
