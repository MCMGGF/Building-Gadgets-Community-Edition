package com.direwolf20.buildinggadgets.common.jobs;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;

import javax.annotation.Nullable;

public final class PlacementAction {
    public enum Type {
        BUILD,
        EXCHANGE,
        PASTE,
        DESTROY,
        UNDO,
        COPY
    }

    private final Type type;
    private final BlockPos pos;
    private final IBlockState state;
    private final IBlockState actualState;
    private final ItemStack materialStack;
    private final boolean useConstructionPaste;

    public PlacementAction(Type type, BlockPos pos) {
        this(type, pos, null, null, ItemStack.EMPTY, false);
    }

    public PlacementAction(Type type, BlockPos pos, @Nullable IBlockState state) {
        this(type, pos, state, null, ItemStack.EMPTY, false);
    }

    public PlacementAction(Type type, BlockPos pos, @Nullable IBlockState state, @Nullable IBlockState actualState, ItemStack materialStack, boolean useConstructionPaste) {
        this.type = type;
        this.pos = new BlockPos(pos);
        this.state = state;
        this.actualState = actualState;
        this.materialStack = materialStack == null ? ItemStack.EMPTY : materialStack.copy();
        this.useConstructionPaste = useConstructionPaste;
    }

    public Type getType() {
        return type;
    }

    public BlockPos getPos() {
        return pos;
    }

    @Nullable
    public IBlockState getState() {
        return state;
    }

    @Nullable
    public IBlockState getActualState() {
        return actualState;
    }

    public ItemStack getMaterialStack() {
        return materialStack.copy();
    }

    public boolean isUseConstructionPaste() {
        return useConstructionPaste;
    }
}
