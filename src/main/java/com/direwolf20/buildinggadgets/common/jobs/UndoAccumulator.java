package com.direwolf20.buildinggadgets.common.jobs;

import com.direwolf20.buildinggadgets.common.tools.BlockPosState;
import com.google.common.collect.ImmutableList;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

public final class UndoAccumulator {
    private final List<BlockPos> positions = new ArrayList<>();
    private final List<BlockPosState> states = new ArrayList<>();

    public void add(BlockPos pos) {
        positions.add(new BlockPos(pos));
    }

    public void add(BlockPosState state) {
        states.add(state);
    }

    public ImmutableList<BlockPos> getPositions() {
        return ImmutableList.copyOf(positions);
    }

    public ImmutableList<BlockPosState> getStates() {
        return ImmutableList.copyOf(states);
    }

    public boolean isEmpty() {
        return positions.isEmpty() && states.isEmpty();
    }
}
