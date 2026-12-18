package com.direwolf20.buildinggadgets.common.jobs;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.WorldServer;

@FunctionalInterface
public interface PlacementCommitter {
    boolean commit(WorldServer world, EntityPlayerMP player, PlacementAction action);

    default PlacementCommitResult commitResult(WorldServer world, EntityPlayerMP player, PlacementAction action) {
        return commit(world, player, action) ? PlacementCommitResult.COMMITTED : PlacementCommitResult.SKIPPED_WORLD_CHANGED;
    }
}
