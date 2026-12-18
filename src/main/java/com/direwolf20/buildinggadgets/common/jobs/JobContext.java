package com.direwolf20.buildinggadgets.common.jobs;

import com.direwolf20.buildinggadgets.common.tools.NBTTool;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumHand;
import net.minecraft.world.WorldServer;

import java.util.UUID;

public final class JobContext {
    static final String JOB_UUID_TAG = "BGJobUUID";

    private final EntityPlayerMP player;
    private final UUID jobId;
    private final WorldServer world;
    private final UUID playerId;
    private final UUID toolId;
    private final EnumHand hand;
    private final int slot;
    private final int dimension;
    private final Item item;
    private final ItemStack originalTool;
    private final long submitTick;

    private JobContext(EntityPlayerMP player, WorldServer world, UUID jobId, UUID playerId, UUID toolId, EnumHand hand, int slot, int dimension, Item item, ItemStack originalTool, long submitTick) {
        this.player = player;
        this.world = world;
        this.jobId = jobId;
        this.playerId = playerId;
        this.toolId = toolId;
        this.hand = hand;
        this.slot = slot;
        this.dimension = dimension;
        this.item = item;
        this.originalTool = originalTool;
        this.submitTick = submitTick;
    }

    public static JobContext capture(EntityPlayerMP player, ItemStack tool) {
        return capture(player, null, tool, 0L);
    }

    public static JobContext capture(EntityPlayerMP player, EnumHand requestedHand, ItemStack tool, long submitTick) {
        if (player == null || tool == null || tool.isEmpty() || !(player.world instanceof WorldServer))
            return null;

        WorldServer world = (WorldServer) player.world;
        UUID toolId = ensureJobUuid(tool);
        EnumHand hand = requestedHand == null ? resolveHand(player, tool, toolId) : requestedHand;
        if (hand == null)
            return null;
        ItemStack held = player.getHeldItem(hand);
        if (held.isEmpty() || held.getItem() != tool.getItem() || !toolId.equals(readJobUuid(held)))
            return null;

        int slot = hand == EnumHand.MAIN_HAND ? player.inventory.currentItem : 40;
        return new JobContext(player, world, UUID.randomUUID(), player.getUniqueID(), toolId, hand, slot, player.dimension, tool.getItem(), tool.copy(), submitTick);
    }

    public UUID getJobId() {
        return jobId;
    }

    public EntityPlayerMP getPlayer() {
        return player;
    }

    public WorldServer getWorld() {
        return world;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public UUID getToolId() {
        return toolId;
    }

    public EnumHand getHand() {
        return hand;
    }

    public int getSlot() {
        return slot;
    }

    public int getDimension() {
        return dimension;
    }

    public Item getItem() {
        return item;
    }

    public ItemStack getOriginalTool() {
        return originalTool.copy();
    }

    public long getSubmitTick() {
        return submitTick;
    }

    public boolean matchesCurrentTool() {
        return matchesCurrentTool(player);
    }

    public boolean matchesCurrentTool(EntityPlayerMP currentPlayer) {
        if (currentPlayer == null || currentPlayer.isDead || !(currentPlayer.world instanceof WorldServer))
            return false;
        if (currentPlayer.dimension != dimension)
            return false;

        ItemStack held = hand == EnumHand.OFF_HAND ? currentPlayer.getHeldItemOffhand() : currentPlayer.getHeldItemMainhand();
        if (held.isEmpty() || held.getItem() != item)
            return false;

        if (hand == EnumHand.MAIN_HAND && currentPlayer.inventory.currentItem != slot)
            return false;

        UUID currentToolId = readJobUuid(held);
        return toolId.equals(currentToolId);
    }

    public static UUID ensureJobUuid(ItemStack stack) {
        NBTTagCompound tag = NBTTool.getOrNewTag(stack);
        String raw = tag.getString(JOB_UUID_TAG);
        UUID uuid = parseUuid(raw);
        if (uuid == null) {
            uuid = UUID.randomUUID();
            tag.setString(JOB_UUID_TAG, uuid.toString());
        }
        return uuid;
    }

    public static UUID readJobUuid(ItemStack stack) {
        if (stack == null || stack.isEmpty())
            return null;
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey(JOB_UUID_TAG))
            return null;
        return parseUuid(tag.getString(JOB_UUID_TAG));
    }

    private static EnumHand resolveHand(EntityPlayerMP player, ItemStack tool, UUID toolId) {
        UUID mainHandId = readJobUuid(player.getHeldItemMainhand());
        if (toolId.equals(mainHandId))
            return EnumHand.MAIN_HAND;

        UUID offHandId = readJobUuid(player.getHeldItemOffhand());
        if (toolId.equals(offHandId))
            return EnumHand.OFF_HAND;

        if (player.getHeldItemMainhand() == tool)
            return EnumHand.MAIN_HAND;
        if (player.getHeldItemOffhand() == tool)
            return EnumHand.OFF_HAND;

        ItemStack mainHand = player.getHeldItemMainhand();
        if (!mainHand.isEmpty() && mainHand.getItem() == tool.getItem())
            return EnumHand.MAIN_HAND;

        ItemStack offHand = player.getHeldItemOffhand();
        if (!offHand.isEmpty() && offHand.getItem() == tool.getItem())
            return EnumHand.OFF_HAND;

        return null;
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.isEmpty())
            return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
