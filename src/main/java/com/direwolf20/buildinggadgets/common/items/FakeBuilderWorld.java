package com.direwolf20.buildinggadgets.common.items;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Biomes;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class FakeBuilderWorld implements IBlockAccess {
    private static final IBlockState AIR = Blocks.AIR.getDefaultState();
    private static final Snapshot EMPTY = new Snapshot(null, AIR, Collections.<BlockPos>emptySet());

    private volatile Snapshot snapshot = EMPTY;

    public void setWorldAndState(World rWorld, IBlockState setBlock, Set<BlockPos> coordinates) {
        snapshot = new Snapshot(rWorld, setBlock == null ? AIR : setBlock, coordinates);
    }

    public void reset() {
        snapshot = EMPTY;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getCombinedLight(BlockPos pos, int lightValue) {
        Snapshot local = snapshot;
        return local.realWorld == null ? lightValue : local.realWorld.getCombinedLight(pos, lightValue);
    }

    @Nullable
    @Override
    public TileEntity getTileEntity(BlockPos pos) {
        return null;
    }


    @Override
    public IBlockState getBlockState(BlockPos pos) {
        if (pos == null)
            return AIR;
        Snapshot local = snapshot;
        return local.positions.contains(pos) ? local.state : AIR;
    }

    @Override
    public boolean isAirBlock(BlockPos pos) {
        if (pos == null)
            return true;
        return !snapshot.positions.contains(pos);
    }

    @Override
    public Biome getBiome(BlockPos pos) {
        Snapshot local = snapshot;
        return local.realWorld == null ? Biomes.PLAINS : local.realWorld.getBiome(pos);
    }

    @Override
    public int getStrongPower(BlockPos pos, EnumFacing direction) {
        return 0;
    }

    @Override
    public WorldType getWorldType() {
        Snapshot local = snapshot;
        return local.realWorld == null ? WorldType.DEFAULT : local.realWorld.getWorldType();
    }

    @Override
    public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean _default) {
        return getBlockState(pos).isSideSolid(this, pos, side);
    }

    private static final class Snapshot {
        private final World realWorld;
        private final IBlockState state;
        private final Set<BlockPos> positions;

        private Snapshot(World realWorld, IBlockState state, Set<BlockPos> coordinates) {
            this.realWorld = realWorld;
            this.state = state == null ? AIR : state;
            if (coordinates == null || coordinates.isEmpty()) {
                this.positions = Collections.emptySet();
            } else {
                this.positions = Collections.unmodifiableSet(new HashSet<BlockPos>(coordinates));
            }
        }
    }
}
