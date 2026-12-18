package com.direwolf20.buildinggadgets.common.items.gadgets;

import com.direwolf20.buildinggadgets.client.events.EventTooltip;
import com.direwolf20.buildinggadgets.client.gui.GuiProxy;
import com.direwolf20.buildinggadgets.common.BuildingGadgets;
import com.direwolf20.buildinggadgets.common.blocks.ConstructionBlock;
import com.direwolf20.buildinggadgets.common.blocks.ConstructionBlockTileEntity;
import com.direwolf20.buildinggadgets.common.blocks.EffectBlock;
import com.direwolf20.buildinggadgets.common.config.SyncedConfig;
import com.direwolf20.buildinggadgets.common.entities.BlockBuildEntity;
import com.direwolf20.buildinggadgets.common.items.ITemplate;
import com.direwolf20.buildinggadgets.common.items.ModItems;
import com.direwolf20.buildinggadgets.common.jobs.CancelReason;
import com.direwolf20.buildinggadgets.common.jobs.GadgetJob;
import com.direwolf20.buildinggadgets.common.jobs.GadgetJobManager;
import com.direwolf20.buildinggadgets.common.jobs.JobBudget;
import com.direwolf20.buildinggadgets.common.jobs.JobContext;
import com.direwolf20.buildinggadgets.common.jobs.PlacementAction;
import com.direwolf20.buildinggadgets.common.jobs.PlacementPlan;
import com.direwolf20.buildinggadgets.common.jobs.StepResult;
import com.direwolf20.buildinggadgets.common.network.PacketBlockMap;
import com.direwolf20.buildinggadgets.common.network.PacketHandler;
import com.direwolf20.buildinggadgets.common.network.PacketRotateMirror;
import com.direwolf20.buildinggadgets.common.tools.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.EnumFacing.Axis;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.BlockSnapshot;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class GadgetCopyPaste extends GadgetGeneric implements ITemplate {

    public enum ToolMode {
        Copy, Paste;
        private static ToolMode[] vals = values();

        public ToolMode next() {
            return vals[(this.ordinal() + 1) % vals.length];
        }
    }

    public GadgetCopyPaste() {
        super("copypastetool");
        setMaxDamage(SyncedConfig.durabilityCopyPaste);
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return SyncedConfig.poweredByFE ? 0 : SyncedConfig.durabilityCopyPaste;
    }

    @Override
    public int getEnergyCost(ItemStack tool) {
        return SyncedConfig.energyCostCopyPaste;
    }

    @Override
    public int getDamageCost(ItemStack tool) {
        return SyncedConfig.damageCostCopyPaste;
    }

    private static void setAnchor(ItemStack stack, BlockPos anchorPos) {
        GadgetUtils.writePOSToNBT(stack, anchorPos, "anchor");
    }

    public static void setX(ItemStack stack, int horz) {
        GadgetUtils.writeIntToNBT(stack, horz, "X");
    }

    public static void setY(ItemStack stack, int vert) {
        GadgetUtils.writeIntToNBT(stack, vert, "Y");
    }

    public static void setZ(ItemStack stack, int depth) {
        GadgetUtils.writeIntToNBT(stack, depth, "Z");
    }

    public static int getX(ItemStack stack) {
        return GadgetUtils.getIntFromNBT(stack, "X");
    }

    public static int getY(ItemStack stack) {
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) return 1;
        if (!tagCompound.hasKey("Y")) return 1;
        Integer tagInt = tagCompound.getInteger("Y");
        return tagInt;
    }

    public static int getZ(ItemStack stack) {
        return GadgetUtils.getIntFromNBT(stack, "Z");
    }

    public static BlockPos getAnchor(ItemStack stack) {
        return GadgetUtils.getPOSFromNBT(stack, "anchor");
    }

    @Override
    public WorldSave getWorldSave(World world) {
        return WorldSave.getWorldSave(world);
    }

    @Override
    @Nullable
    public String getUUID(ItemStack stack) {
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) {
            return null;
        }
        String uuid = tagCompound.getString("UUID");
        if (uuid.isEmpty()) {
            if (getStartPos(stack) == null && getEndPos(stack) == null) {
                return null;
            }
            UUID uid = UUID.randomUUID();
            tagCompound.setString("UUID", uid.toString());
            stack.setTagCompound(tagCompound);
            uuid = uid.toString();
        }
        return uuid;
    }

    public static String getOwner(ItemStack stack) {//TODO unused
        return GadgetUtils.getStackTag(stack).getString("owner");
    }

    public static void setOwner(ItemStack stack, String owner) {//TODO unused
        NBTTagCompound tagCompound = GadgetUtils.getStackTag(stack);
        tagCompound.setString("owner", owner);
        stack.setTagCompound(tagCompound);
    }

    private static void setLastBuild(ItemStack stack, BlockPos anchorPos, Integer dim) {
        GadgetUtils.writePOSToNBT(stack, anchorPos, "lastBuild", dim);
    }

    private static BlockPos getLastBuild(ItemStack stack) {
        return GadgetUtils.getPOSFromNBT(stack, "lastBuild");
    }

    private static Integer getLastBuildDim(ItemStack stack) {
        return GadgetUtils.getDIMFromNBT(stack, "lastBuild");
    }

    public static List<BlockMap> getBlockMapList(@Nullable NBTTagCompound tagCompound) {
        return getBlockMapList(tagCompound, GadgetUtils.getPOSFromNBT(tagCompound, "startPos"));
    }

    private static List<BlockMap> getBlockMapList(@Nullable NBTTagCompound tagCompound, BlockPos startBlock) {
        List<BlockMap> blockMap = new ArrayList<BlockMap>();
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
        }
        NBTTagList MapIntStateTag = (NBTTagList) tagCompound.getTag("mapIntState");
        if (MapIntStateTag == null) {
            MapIntStateTag = new NBTTagList();
        }
        BlockMapIntState MapIntState = new BlockMapIntState();
        MapIntState.getIntStateMapFromNBT(MapIntStateTag);
        int[] posIntArray = tagCompound.getIntArray("posIntArray");
        int[] stateIntArray = tagCompound.getIntArray("stateIntArray");
        for (int i = 0; i < posIntArray.length; i++) {
            int p = posIntArray[i];
            BlockPos pos = GadgetUtils.relIntToPos(startBlock, p);
            short IntState = (short) stateIntArray[i];
            blockMap.add(new BlockMap(pos, MapIntState.getStateFromSlot(IntState), (byte) ((p & 0xff0000) >> 16), (byte) ((p & 0x00ff00) >> 8), (byte) (p & 0x0000ff)));
        }
        return blockMap;
    }

    public static BlockMapIntState getBlockMapIntState(@Nullable NBTTagCompound tagCompound) {
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
        }
        NBTTagList MapIntStateTag = (NBTTagList) tagCompound.getTag("mapIntState");
        if (MapIntStateTag == null) {
            MapIntStateTag = new NBTTagList();
        }
        NBTTagList MapIntStackTag = (NBTTagList) tagCompound.getTag("mapIntStack");
        if (MapIntStackTag == null) {
            MapIntStackTag = new NBTTagList();
        }
        BlockMapIntState MapIntState = new BlockMapIntState();
        MapIntState.getIntStateMapFromNBT(MapIntStateTag);
        MapIntState.getIntStackMapFromNBT(MapIntStackTag);
        return MapIntState;
    }

    private static void setToolMode(ItemStack stack, ToolMode mode) {
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
        }
        tagCompound.setString("mode", mode.name());
        stack.setTagCompound(tagCompound);
    }

    public static ToolMode getToolMode(ItemStack stack) {
        NBTTagCompound tagCompound = stack.getTagCompound();
        ToolMode mode = ToolMode.Copy;
        if (tagCompound == null) {
            setToolMode(stack, mode);
            return mode;
        }
        try {
            mode = ToolMode.valueOf(tagCompound.getString("mode"));
        } catch (Exception e) {
            setToolMode(stack, mode);
        }
        return mode;
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> list, ITooltipFlag b) {
        super.addInformation(stack, world, list, b);
        list.add(TextFormatting.AQUA + I18n.format("tooltip.gadget.mode") + ": " + getToolMode(stack));
        addInformationRayTraceFluid(list, stack);
        addEnergyInformation(list, stack);
        EventTooltip.addTemplatePadding(stack, list);
    }

    public void setMode(ItemStack heldItem, int modeInt) {
        //Called when we specify a mode with the radial menu
        ToolMode mode = ToolMode.values()[modeInt];
        setToolMode(heldItem, mode);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        player.setActiveHand(hand);
        BlockPos pos = VectorTools.getPosLookingAt(player, stack);
        if (!world.isRemote) {
            if (pos != null && player.isSneaking() && GadgetUtils.setRemoteInventory(stack, player, world, pos, false) == EnumActionResult.SUCCESS)
                return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);

            if (getToolMode(stack) == ToolMode.Copy) {
                if (pos == null) {
                    //setStartPos(stack, null);
                    //setEndPos(stack, null);
                    //player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + new TextComponentTranslation("message.gadget.areareset").getUnformattedComponentText()), true);
                    return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
                }
                if (player.isSneaking()) {
                    if (getStartPos(stack) != null)
                        copyBlocks(stack, player, world, getStartPos(stack), pos);
                    else
                        setEndPos(stack, pos);
                } else {
                    if (getEndPos(stack) != null)
                        copyBlocks(stack, player, world, pos, getEndPos(stack));
                    else
                        setStartPos(stack, pos);
                }
            } else if (getToolMode(stack) == ToolMode.Paste) {
                if (!player.isSneaking()) {
                    if (getAnchor(stack) == null) {
                        if (pos == null) return new ActionResult<ItemStack>(EnumActionResult.FAIL, stack);
                        buildBlockMap(world, pos, stack, player);
                    } else {
                        BlockPos startPos = getAnchor(stack);
                        buildBlockMap(world, startPos, stack, player);
                    }
                }
            }
        } else {
            if (pos != null && player.isSneaking()) {
                if (GadgetUtils.getRemoteInventory(pos, world, player, NetworkIO.Operation.EXTRACT) != null)
                    return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
            }
            if (getToolMode(stack) == ToolMode.Copy) {
                if (pos == null && player.isSneaking())
                    player.openGui(BuildingGadgets.instance, GuiProxy.CopyPasteID, world, hand.ordinal(), 0, 0);
            } else if (player.isSneaking()) {
                player.openGui(BuildingGadgets.instance, GuiProxy.PasteID, world, hand.ordinal(), 0, 0);
            } else {
                ToolRenders.updateInventoryCache();
            }
        }
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
    }

    public static void rotateOrMirrorBlocks(ItemStack stack, EntityPlayer player, PacketRotateMirror.Operation operation) {
        if (!(getToolMode(stack) == ToolMode.Paste)) return;
        if (player.world.isRemote || !(player instanceof EntityPlayerMP) || operation == null) {
            return;
        }
        String uuid = getStoredUUID(stack);
        if (uuid == null) return;

        WorldSave worldSave = WorldSave.getWorldSave(player.world);
        NBTTagCompound sourceTag = worldSave.getCompoundFromUUID(uuid);
        BlockPos startPos = ModItems.gadgetCopyPaste.getStartPos(stack);
        if (sourceTag == null || startPos == null) return;

        GadgetJobManager.submit((EntityPlayerMP) player, stack,
                new PasteJob(stack, sourceTag, startPos, operation, player.getHorizontalFacing(), true));
    }

    public static void copyBlocks(ItemStack stack, EntityPlayer player, World world, BlockPos startPos, BlockPos endPos) {
        if (startPos != null && endPos != null) {
            GadgetCopyPaste tool = ModItems.gadgetCopyPaste;
            if (Math.abs(startPos.getX() - endPos.getX()) >= 125 || Math.abs(startPos.getY() - endPos.getY()) >= 125 || Math.abs(startPos.getZ() - endPos.getZ()) >= 125) {
                player.sendStatusMessage(new TextComponentString(TextFormatting.RED + new TextComponentTranslation("message.gadget.toobigarea").getUnformattedComponentText()), true);
                return;
            }
            if (player instanceof EntityPlayerMP)
                GadgetJobManager.submit((EntityPlayerMP) player, stack, new CopyAreaJob(stack, (EntityPlayerMP) player, world, startPos, endPos, tool));
        }
    }

    private void buildBlockMap(World world, BlockPos startPos, ItemStack stack, EntityPlayer player) {
        if (!(player instanceof EntityPlayerMP))
            return;

        BlockPos anchorPos = getAnchor(stack);
        BlockPos pasteStart = anchorPos == null ? startPos : anchorPos;
        String uuid = getStoredUUID(stack);
        if (uuid == null)
            return;

        NBTTagCompound sourceTag = WorldSave.getWorldSave(world).getCompoundFromUUID(uuid);
        if (sourceTag == null)
            return;

        pasteStart = pasteStart.up(getY(stack)).east(getX(stack)).south(getZ(stack));
        GadgetJobManager.submit((EntityPlayerMP) player, stack,
                new PasteJob(stack, sourceTag, pasteStart, null, player.getHorizontalFacing(), false));
    }

    public static void anchorBlocks(EntityPlayer player, ItemStack stack) {
        BlockPos currentAnchor = getAnchor(stack);
        if (currentAnchor == null) {
            RayTraceResult lookingAt = VectorTools.getLookingAt(player, stack);
            if (lookingAt == null) {
                return;
            }
            currentAnchor = lookingAt.getBlockPos();
            setAnchor(stack, currentAnchor);
            player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + new TextComponentTranslation("message.gadget.anchorrender").getUnformattedComponentText()), true);
        } else {
            setAnchor(stack, null);
            player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + new TextComponentTranslation("message.gadget.anchorremove").getUnformattedComponentText()), true);
        }
    }

    public void undoBuild(EntityPlayer player, ItemStack heldItem) {
        if (!(player instanceof EntityPlayerMP) || player.world.isRemote)
            return;

        BlockPos lastBuild = getLastBuild(heldItem);
        Integer dimension = getLastBuildDim(heldItem);
        String uuid = getStoredUUID(heldItem);
        if (lastBuild == null || dimension == null || uuid == null)
            return;

        NBTTagCompound sourceTag = WorldSave.getWorldSave(player.world).getCompoundFromUUID(uuid);
        if (sourceTag == null)
            return;

        GadgetJobManager.submit((EntityPlayerMP) player, heldItem,
                new UndoJob(heldItem, sourceTag, lastBuild, dimension));
    }

    private static String getStoredUUID(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null)
            return null;
        String uuid = tag.getString("UUID");
        return uuid.isEmpty() ? null : uuid;
    }

    private static NBTTagCompound copyStackTag(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? new NBTTagCompound() : tag.copy();
    }

    private static void setPositionTag(NBTTagCompound tag, String name, @Nullable BlockPos pos, @Nullable Integer dimension) {
        if (pos == null) {
            tag.removeTag(name);
            return;
        }
        NBTTagCompound posTag = NBTUtil.createPosTag(pos);
        if (dimension != null)
            posTag.setInteger("dim", dimension);
        tag.setTag(name, posTag);
    }

    private static NBTTagList itemCountsToNBT(Map<MaterialKey, Integer> counts) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<MaterialKey, Integer> entry : counts.entrySet()) {
            NBTTagCompound item = new NBTTagCompound();
            item.setInteger("item", entry.getKey().itemId);
            item.setInteger("meta", entry.getKey().meta);
            item.setInteger("count", entry.getValue());
            list.appendTag(item);
        }
        return list;
    }

    private static IBlockState transformState(IBlockState state, PacketRotateMirror.Operation operation, EnumFacing facing) {
        if (operation == PacketRotateMirror.Operation.MIRROR) {
            return state.withMirror(facing.getAxis() == Axis.X ? Mirror.LEFT_RIGHT : Mirror.FRONT_BACK);
        }
        return state.withRotation(Rotation.CLOCKWISE_90);
    }

    private static BlockPos transformPosition(BlockPos sourceStart, BlockPos targetStart, int packedPosition,
                                               PacketRotateMirror.Operation operation, EnumFacing facing) {
        BlockPos original = GadgetUtils.relIntToPos(sourceStart, packedPosition);
        int px = original.getX() - sourceStart.getX();
        int py = original.getY() - sourceStart.getY();
        int pz = original.getZ() - sourceStart.getZ();
        if (operation == null)
            return targetStart.add(px, py, pz);

        int nx;
        int nz;
        if (operation == PacketRotateMirror.Operation.MIRROR) {
            if (facing.getAxis() == Axis.X) {
                nx = px;
                nz = -pz;
            } else {
                nx = -px;
                nz = pz;
            }
        } else {
            nx = -pz;
            nz = px;
        }
        return targetStart.add(nx, py, nz);
    }

    private static PlanData decodePastePlan(NBTTagCompound sourceTag, BlockPos targetStart,
                                             PacketRotateMirror.Operation operation, EnumFacing facing) {
        BlockPos sourceStart = GadgetUtils.getPOSFromNBT(sourceTag, "startPos");
        if (sourceStart == null)
            throw new IllegalStateException("Copy/paste template has no start position");

        BlockMapIntState stateData = getBlockMapIntState(sourceTag);
        int[] packedPositions = sourceTag.getIntArray("posIntArray");
        int[] stateSlots = sourceTag.getIntArray("stateIntArray");
        if (packedPositions.length != stateSlots.length)
            throw new IllegalStateException("Copy/paste template position/state arrays differ in length");

        BlockMapIntState transformedData = operation == null ? null : new BlockMapIntState();
        List<PlacementAction> actions = new ArrayList<PlacementAction>(packedPositions.length);
        int[] transformedPositions = new int[packedPositions.length];
        int[] transformedSlots = new int[stateSlots.length];

        for (int i = 0; i < packedPositions.length; i++) {
            if (Thread.currentThread().isInterrupted())
                throw new CancellationException();

            IBlockState sourceState = stateData.getStateFromSlot((short) stateSlots[i]);
            UniqueItem uniqueItem = stateData.getIntStackMap().get(sourceState);
            if (sourceState == null || uniqueItem == null)
                throw new IllegalStateException("Copy/paste template contains an invalid state slot");

            IBlockState state = operation == null ? sourceState : transformState(sourceState, operation, facing);
            BlockPos position = transformPosition(sourceStart, targetStart, packedPositions[i], operation, facing);
            actions.add(new PlacementAction(PlacementAction.Type.PASTE, position, state, state,
                    new ItemStack(uniqueItem.item, 1, uniqueItem.meta), false));

            if (operation != null) {
                transformedData.addToMap(state);
                transformedSlots[i] = transformedData.findSlot(state);
                transformedData.addToStackMap(uniqueItem, state);
                transformedPositions[i] = GadgetUtils.relPosToInt(sourceStart, position);
            }
        }

        NBTTagCompound transformedTag = null;
        if (operation != null) {
            transformedTag = sourceTag.copy();
            transformedTag.setTag("mapIntState", transformedData.putIntStateMapIntoNBT());
            transformedTag.setTag("mapIntStack", transformedData.putIntStackMapIntoNBT());
            transformedTag.setIntArray("posIntArray", transformedPositions);
            transformedTag.setIntArray("stateIntArray", transformedSlots);
        }
        return new PlanData(PlacementPlan.copyOf(actions), transformedTag);
    }

    private static final class PlanData {
        private final PlacementPlan plan;
        private final NBTTagCompound transformedTag;

        private PlanData(PlacementPlan plan, NBTTagCompound transformedTag) {
            this.plan = plan;
            this.transformedTag = transformedTag;
        }
    }

    private static final class MaterialKey {
        private final int itemId;
        private final int meta;

        private MaterialKey(int itemId, int meta) {
            this.itemId = itemId;
            this.meta = meta;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other)
                return true;
            if (!(other instanceof MaterialKey))
                return false;
            MaterialKey key = (MaterialKey) other;
            return itemId == key.itemId && meta == key.meta;
        }

        @Override
        public int hashCode() {
            return 31 * itemId + meta;
        }
    }

    private static final class CapturedBlock {
        private final int packedPosition;
        private final short stateSlot;
        private final MaterialKey material;
        private final int neededItems;

        private CapturedBlock(int packedPosition, short stateSlot, MaterialKey material, int neededItems) {
            this.packedPosition = packedPosition;
            this.stateSlot = stateSlot;
            this.material = material;
            this.neededItems = neededItems;
        }
    }

    private static final class CopyAreaJob implements GadgetJob {
        private final ItemStack stack;
        private final BlockPos start;
        private final BlockPos end;
        private final int minX;
        private final int minY;
        private final int minZ;
        private final int maxX;
        private final int maxY;
        private final int maxZ;
        private final IdentityHashMap<IBlockState, Short> stateSlots = new IdentityHashMap<IBlockState, Short>();
        private final List<NBTTagCompound> stateTags = new ArrayList<NBTTagCompound>();
        private final List<MaterialKey> stateMaterials = new ArrayList<MaterialKey>();
        private final List<CapturedBlock> capturedBlocks = new ArrayList<CapturedBlock>();
        private final Map<MaterialKey, Integer> itemCounts = new LinkedHashMap<MaterialKey, Integer>();

        private int x;
        private int y;
        private int z;
        private int foundTE;
        private int blockCount;
        private boolean finished;
        private boolean invalid;
        private boolean committed;
        private volatile NBTTagCompound plannedTag;

        private CopyAreaJob(ItemStack stack, EntityPlayerMP player, World world, BlockPos start, BlockPos end, GadgetCopyPaste tool) {
            this.stack = stack;
            this.start = start;
            this.end = end;
            minX = Math.min(start.getX(), end.getX());
            minY = Math.min(start.getY(), end.getY());
            minZ = Math.min(start.getZ(), end.getZ());
            maxX = Math.max(start.getX(), end.getX());
            maxY = Math.max(start.getY(), end.getY());
            maxZ = Math.max(start.getZ(), end.getZ());
            x = minX;
            y = minY;
            z = minZ;
            stateTags.add(null);
            stateMaterials.add(null);
        }

        @Override
        public boolean captureStep(net.minecraft.world.WorldServer world, EntityPlayerMP player, int budget) {
            return false;
        }

        @Override
        public boolean commitStep(net.minecraft.world.WorldServer world, EntityPlayerMP player, int budget) {
            return false;
        }

        @Override
        public StepResult capture(JobContext context, JobBudget budget) {
            if (invalid)
                return StepResult.failed("Copy area exceeds 32768 blocks");
            if (finished)
                return StepResult.done(0, blockCount, 0);
            if (budget == null || !budget.hasSnapshotBudget())
                return StepResult.blocked();

            EntityPlayerMP player = context.getPlayer();
            int processed = 0;
            while (budget.canProcessSnapshot(processed) && !finished && !invalid) {
                capturePosition(context.getWorld(), player, new BlockPos(x, y, z));
                processed++;
                advance();
            }

            if (invalid)
                return StepResult.failed("Copy area exceeds 32768 blocks");
            return finished
                    ? StepResult.done(processed, blockCount, 0)
                    : StepResult.more(processed, blockCount, 0);
        }

        private void capturePosition(World world, EntityPlayerMP player, BlockPos tempPos) {
            IBlockState tempState = world.getBlockState(tempPos);
            TileEntity tileEntity = world.getTileEntity(tempPos);
            if (!(tempState.getBlock() instanceof EffectBlock)
                    && tempState != Blocks.AIR.getDefaultState()
                    && (tileEntity == null || tileEntity instanceof ConstructionBlockTileEntity)
                    && !tempState.getMaterial().isLiquid()
                    && !SyncedConfig.blockBlacklist.contains(tempState.getBlock())) {
                IBlockState assignState = InventoryManipulation.getSpecificStates(tempState, world, player, tempPos, stack);
                IBlockState actualState = assignState == null ? null : assignState.getActualState(world, tempPos);
                if (tileEntity instanceof ConstructionBlockTileEntity)
                    actualState = ((ConstructionBlockTileEntity) tileEntity).getActualBlockState();

                if (actualState != null) {
                    UniqueItem uniqueItem = BlockMapIntState.blockStateToUniqueItem(actualState, player, tempPos);
                    if (uniqueItem.item != Items.AIR) {
                        if (blockCount >= 32768) {
                            player.sendStatusMessage(new TextComponentString(TextFormatting.RED
                                    + new TextComponentTranslation("message.gadget.toomanyblocks").getUnformattedComponentText()), true);
                            invalid = true;
                            return;
                        }

                        MaterialKey material = new MaterialKey(Item.getIdFromItem(uniqueItem.item), uniqueItem.meta);
                        Short slot = stateSlots.get(actualState);
                        if (slot == null) {
                            slot = (short) stateTags.size();
                            stateSlots.put(actualState, slot);
                            stateTags.add(GadgetUtils.stateToCompound(actualState));
                            stateMaterials.add(material);
                        } else {
                            stateMaterials.set(slot, material);
                        }

                        NonNullList<ItemStack> drops = NonNullList.create();
                        actualState.getBlock().getDrops(drops, world, BlockPos.ORIGIN, actualState, 0);
                        int neededItems = 0;
                        for (ItemStack drop : drops) {
                            if (drop.getItem() == uniqueItem.item)
                                neededItems += drop.getCount();
                        }
                        if (neededItems == 0)
                            neededItems = 1;

                        capturedBlocks.add(new CapturedBlock(GadgetUtils.relPosToInt(start, tempPos), slot, material, neededItems));
                        itemCounts.put(material, itemCounts.containsKey(material)
                                ? itemCounts.get(material) + neededItems : neededItems);
                        blockCount++;
                    }
                }
            } else if (tileEntity != null && !(tileEntity instanceof ConstructionBlockTileEntity)) {
                foundTE++;
            }
        }

        private void advance() {
            if (z < maxZ) {
                z++;
                return;
            }
            z = minZ;
            if (y < maxY) {
                y++;
                return;
            }
            y = minY;
            if (x < maxX) {
                x++;
                return;
            }
            finished = true;
        }

        @Override
        public CompletableFuture<PlacementPlan> planAsync(Executor executor) {
            return CompletableFuture.supplyAsync(() -> {
                if (invalid)
                    throw new IllegalStateException("Copy area exceeds 32768 blocks");

                NBTTagCompound tag = new NBTTagCompound();
                NBTTagList stateMap = new NBTTagList();
                NBTTagList stackMap = new NBTTagList();
                for (int i = 1; i < stateTags.size(); i++) {
                    if (Thread.currentThread().isInterrupted())
                        throw new CancellationException();
                    NBTTagCompound stateEntry = new NBTTagCompound();
                    stateEntry.setShort("mapSlot", (short) i);
                    stateEntry.setTag("mapState", stateTags.get(i).copy());
                    stateMap.appendTag(stateEntry);

                    NBTTagCompound stackEntry = new NBTTagCompound();
                    stackEntry.setInteger("item", stateMaterials.get(i).itemId);
                    stackEntry.setInteger("meta", stateMaterials.get(i).meta);
                    stackEntry.setTag("state", stateTags.get(i).copy());
                    stackMap.appendTag(stackEntry);
                }

                int[] positions = new int[capturedBlocks.size()];
                int[] slots = new int[capturedBlocks.size()];
                for (int i = 0; i < capturedBlocks.size(); i++) {
                    if (Thread.currentThread().isInterrupted())
                        throw new CancellationException();
                    CapturedBlock block = capturedBlocks.get(i);
                    positions[i] = block.packedPosition;
                    slots[i] = block.stateSlot;
                }
                tag.setTag("mapIntState", stateMap);
                tag.setTag("mapIntStack", stackMap);
                tag.setIntArray("posIntArray", positions);
                tag.setIntArray("stateIntArray", slots);
                plannedTag = tag;
                return PlacementPlan.empty();
            }, executor);
        }

        @Override
        public StepResult commit(JobContext context, JobBudget budget) {
            if (committed)
                return StepResult.done(0, 0, 0);
            if (plannedTag == null || budget == null || !budget.hasCommitBudget() || !budget.canProcessCommit(0))
                return StepResult.blocked();

            EntityPlayerMP player = context.getPlayer();
            String uuid = getStoredUUID(stack);
            if (uuid == null)
                uuid = UUID.randomUUID().toString();

            NBTTagCompound finalTag = plannedTag.copy();
            NBTTagCompound finalToolTag = copyStackTag(stack);
            int copyCounter = finalToolTag.getInteger("copycounter") + 1;
            finalTag.setTag("startPos", NBTUtil.createPosTag(start));
            finalTag.setTag("endPos", NBTUtil.createPosTag(end));
            finalTag.setInteger("dim", player.dimension);
            finalTag.setString("UUID", uuid);
            finalTag.setString("owner", player.getName());
            finalTag.setInteger("copycounter", copyCounter);
            finalToolTag.setString("UUID", uuid);
            finalToolTag.setTag("itemcountmap", itemCountsToNBT(itemCounts));
            finalToolTag.setInteger("copycounter", copyCounter);
            finalToolTag.setTag("startPos", NBTUtil.createPosTag(start));
            finalToolTag.setTag("endPos", NBTUtil.createPosTag(end));
            finalToolTag.removeTag("lastBuild");

            WorldSave worldSave = WorldSave.getWorldSave(context.getWorld());
            worldSave.addToMap(uuid, finalTag.copy());
            worldSave.markForSaving();
            stack.setTagCompound(finalToolTag);
            PacketHandler.INSTANCE.sendTo(new PacketBlockMap(finalTag.copy()), player);
            committed = true;

            if (foundTE > 0) {
                player.sendStatusMessage(new TextComponentString(TextFormatting.YELLOW
                        + new TextComponentTranslation("message.gadget.TEinCopy").getUnformattedComponentText()
                        + ": " + foundTE), true);
            } else {
                player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA
                        + new TextComponentTranslation("message.gadget.copied").getUnformattedComponentText()), true);
            }
            return StepResult.done(1, 1, 0);
        }

        @Override
        public void cancel(CancelReason reason) {
        }
    }

    private static final class PasteJob implements GadgetJob {
        private final ItemStack stack;
        private final NBTTagCompound sourceTag;
        private final BlockPos targetStart;
        private final PacketRotateMirror.Operation operation;
        private final EnumFacing facing;
        private final boolean transformOnly;
        private final GadgetCopyPaste tool;

        private volatile PlacementPlan plan;
        private volatile NBTTagCompound transformedTag;
        private Iterator<PlacementAction> commitIterator;
        private boolean commitStarted;
        private boolean finished;
        private boolean transformedCommitted;
        private boolean lastBuildEstablished;
        private int skipped;

        private PasteJob(ItemStack stack, NBTTagCompound sourceTag, BlockPos targetStart,
                         PacketRotateMirror.Operation operation, EnumFacing facing, boolean transformOnly) {
            this.stack = stack;
            this.sourceTag = sourceTag.copy();
            this.targetStart = new BlockPos(targetStart);
            this.operation = operation;
            this.facing = facing;
            this.transformOnly = transformOnly;
            this.tool = ModItems.gadgetCopyPaste;
        }

        @Override
        public boolean captureStep(net.minecraft.world.WorldServer world, EntityPlayerMP player, int budget) {
            return false;
        }

        @Override
        public boolean commitStep(net.minecraft.world.WorldServer world, EntityPlayerMP player, int budget) {
            return false;
        }

        @Override
        public CompletableFuture<PlacementPlan> planAsync(Executor executor) {
            return CompletableFuture.supplyAsync(() -> {
                if (Thread.currentThread().isInterrupted())
                    throw new CancellationException();
                PlanData data = decodePastePlan(sourceTag, targetStart, operation, facing);
                if (Thread.currentThread().isInterrupted())
                    throw new CancellationException();
                plan = data.plan;
                transformedTag = data.transformedTag;
                return data.plan;
            }, executor);
        }

        @Override
        public StepResult commit(JobContext context, JobBudget budget) {
            if (budget == null || !budget.hasCommitBudget() || !budget.canProcessCommit(0))
                return StepResult.blocked();
            if (transformOnly)
                return commitTransformedTemplate(context);
            if (plan == null)
                return StepResult.blocked();

            if (!commitStarted) {
                commitIterator = plan.iterator();
                commitStarted = true;
            }

            int processed = 0;
            int succeeded = 0;
            while (budget.canProcessCommit(processed) && commitIterator.hasNext()) {
                PlacementAction action = commitIterator.next();
                processed++;
                if (!context.getWorld().isBlockLoaded(action.getPos())) {
                    skipped++;
                    continue;
                }
                if (commitPasteAction(context, action))
                    succeeded++;
                else
                    skipped++;
            }

            if (!commitIterator.hasNext()) {
                finish(context.getPlayer());
                return StepResult.done(processed, succeeded, skipped);
            }
            return StepResult.more(processed, succeeded, skipped);
        }

        private StepResult commitTransformedTemplate(JobContext context) {
            if (transformedCommitted)
                return StepResult.done(0, 0, 0);
            if (transformedTag == null)
                return StepResult.blocked();

            EntityPlayerMP player = context.getPlayer();
            String uuid = getStoredUUID(stack);
            if (uuid == null)
                return StepResult.failed("Copy/paste template has no UUID");

            NBTTagCompound finalTag = transformedTag.copy();
            NBTTagCompound finalToolTag = copyStackTag(stack);
            int copyCounter = finalToolTag.getInteger("copycounter") + 1;
            finalTag.setString("UUID", uuid);
            finalTag.setInteger("copycounter", copyCounter);
            finalToolTag.setInteger("copycounter", copyCounter);

            WorldSave worldSave = WorldSave.getWorldSave(context.getWorld());
            worldSave.addToMap(uuid, finalTag.copy());
            worldSave.markForSaving();
            stack.setTagCompound(finalToolTag);
            PacketHandler.INSTANCE.sendTo(new PacketBlockMap(finalTag.copy()), player);
            transformedCommitted = true;

            String message = operation == PacketRotateMirror.Operation.MIRROR ? "mirrored" : "rotated";
            player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA
                    + new TextComponentTranslation("message.gadget." + message).getUnformattedComponentText()), true);
            return StepResult.done(1, 1, 0);
        }

        private boolean commitPasteAction(JobContext context, PlacementAction action) {
            World world = context.getWorld();
            EntityPlayerMP player = context.getPlayer();
            BlockPos pos = action.getPos();
            IBlockState state = action.getState();
            if (state == null || state == Blocks.AIR.getDefaultState() || pos.getY() < 0
                    || world.isOutsideBuildHeight(pos) || !player.isAllowEdit())
                return false;

            IBlockState current = world.getBlockState(pos);
            boolean replaceable = current.getBlock().isReplaceable(world, pos);
            if (SyncedConfig.canOverwriteBlocks ? !replaceable : !current.getBlock().isAir(current, world, pos))
                return false;
            if (!world.isBlockModifiable(player, pos))
                return false;

            ItemStack material = action.getMaterialStack();
            NonNullList<ItemStack> drops = NonNullList.create();
            state.getBlock().getDrops(drops, world, pos, state, 0);
            int neededItems = 0;
            for (ItemStack drop : drops) {
                if (drop.getItem() == material.getItem() && drop.getMetadata() == material.getMetadata())
                    neededItems += drop.getCount();
            }
            if (neededItems == 0)
                neededItems = 1;

            boolean useConstructionPaste = false;
            if (InventoryManipulation.countItem(material, player, world) < neededItems) {
                if (InventoryManipulation.countPaste(player) < neededItems)
                    return false;
                material = new ItemStack(ModItems.constructionPaste);
                useConstructionPaste = true;
            }

            BlockSnapshot blockSnapshot = BlockSnapshot.getBlockSnapshot(world, pos);
            if (!GadgetGeneric.EmitEvent.placeBlock(player, blockSnapshot, EnumFacing.UP, EnumHand.MAIN_HAND))
                return false;
            if (!tool.canUse(stack, player))
                return false;

            boolean used = useConstructionPaste
                    ? InventoryManipulation.usePaste(player, 1)
                    : InventoryManipulation.useItem(material, player, neededItems, world);
            if (!used)
                return false;

            tool.applyDamage(stack, player);
            IBlockState actualState = action.getActualState() == null ? state : action.getActualState();
            world.spawnEntity(new BlockBuildEntity(world, pos, player, state, 1, actualState, useConstructionPaste));
            if (!lastBuildEstablished) {
                NBTTagCompound tag = copyStackTag(stack);
                setPositionTag(tag, "lastBuild", targetStart, player.dimension);
                stack.setTagCompound(tag);
                lastBuildEstablished = true;
            }
            return true;
        }

        private void finish(EntityPlayerMP player) {
            if (finished)
                return;
            finished = true;
            GadgetUtils.clearCachedRemoteInventory();
            setAnchor(stack, null);
        }

        @Override
        public void cancel(CancelReason reason) {
            GadgetUtils.clearCachedRemoteInventory();
        }
    }

    private static final class UndoJob implements GadgetJob {
        private final ItemStack stack;
        private final NBTTagCompound sourceTag;
        private final BlockPos targetStart;
        private final int dimension;
        private final ItemStack silkTool;

        private volatile PlacementPlan plan;
        private Iterator<PlacementAction> commitIterator;
        private boolean commitStarted;
        private boolean finished;
        private int failedItems;

        private UndoJob(ItemStack stack, NBTTagCompound sourceTag, BlockPos targetStart, int dimension) {
            this.stack = stack;
            this.sourceTag = sourceTag.copy();
            this.targetStart = new BlockPos(targetStart);
            this.dimension = dimension;
            this.silkTool = stack.copy();
            this.silkTool.addEnchantment(Enchantments.SILK_TOUCH, 1);
        }

        @Override
        public boolean captureStep(net.minecraft.world.WorldServer world, EntityPlayerMP player, int budget) {
            return false;
        }

        @Override
        public boolean commitStep(net.minecraft.world.WorldServer world, EntityPlayerMP player, int budget) {
            return false;
        }

        @Override
        public CompletableFuture<PlacementPlan> planAsync(Executor executor) {
            return CompletableFuture.supplyAsync(() -> {
                if (Thread.currentThread().isInterrupted())
                    throw new CancellationException();
                BlockPos sourceStart = GadgetUtils.getPOSFromNBT(sourceTag, "startPos");
                if (sourceStart == null)
                    throw new IllegalStateException("Copy/paste template has no start position");

                BlockMapIntState stateData = getBlockMapIntState(sourceTag);
                int[] packedPositions = sourceTag.getIntArray("posIntArray");
                int[] stateSlots = sourceTag.getIntArray("stateIntArray");
                if (packedPositions.length != stateSlots.length)
                    throw new IllegalStateException("Copy/paste template position/state arrays differ in length");

                List<PlacementAction> actions = new ArrayList<PlacementAction>(packedPositions.length);
                for (int i = 0; i < packedPositions.length; i++) {
                    if (Thread.currentThread().isInterrupted())
                        throw new CancellationException();
                    IBlockState state = stateData.getStateFromSlot((short) stateSlots[i]);
                    if (state == null)
                        throw new IllegalStateException("Copy/paste template contains an invalid state slot");
                    actions.add(new PlacementAction(PlacementAction.Type.UNDO,
                            GadgetUtils.relIntToPos(targetStart, packedPositions[i]), state, state,
                            ItemStack.EMPTY, false));
                }
                plan = PlacementPlan.copyOf(actions);
                return plan;
            }, executor);
        }

        @Override
        public StepResult commit(JobContext context, JobBudget budget) {
            if (budget == null || !budget.hasCommitBudget() || !budget.canProcessCommit(0))
                return StepResult.blocked();
            if (plan == null)
                return StepResult.blocked();

            if (!commitStarted) {
                commitIterator = plan.iterator();
                commitStarted = true;
            }

            int processed = 0;
            int succeeded = 0;
            while (budget.canProcessCommit(processed) && commitIterator.hasNext()) {
                PlacementAction action = commitIterator.next();
                processed++;
                if (!context.getWorld().isBlockLoaded(action.getPos())) {
                    failedItems++;
                    continue;
                }
                if (undoAction(context, action))
                    succeeded++;
                else
                    failedItems++;
            }

            if (!commitIterator.hasNext()) {
                finish(context.getPlayer());
                return StepResult.done(processed, succeeded, failedItems);
            }
            return StepResult.more(processed, succeeded, failedItems);
        }

        private boolean undoAction(JobContext context, PlacementAction action) {
            World world = context.getWorld();
            EntityPlayerMP player = context.getPlayer();
            BlockPos pos = action.getPos();
            if (player.dimension != dimension
                    || pos.getDistance(player.getPosition().getX(), player.getPosition().getY(), player.getPosition().getZ()) >= 256)
                return false;

            IBlockState current = world.getBlockState(pos);
            if (current.getBlock().isAir(current, world, pos))
                return true;
            if (current.getBlock() != action.getState().getBlock()
                    && !(current.getBlock() instanceof ConstructionBlock))
                return false;
            if (current.getBlockHardness(world, pos) < 0)
                return false;
            if (!GadgetGeneric.EmitEvent.breakBlock(world, pos, current, player))
                return false;

            if (!player.capabilities.isCreativeMode)
                current.getBlock().harvestBlock(world, player, pos, current, world.getTileEntity(pos), silkTool);
            world.spawnEntity(new BlockBuildEntity(world, pos, player, current, 2, current, false));
            return true;
        }

        private void finish(EntityPlayerMP player) {
            if (finished)
                return;
            finished = true;
            if (failedItems == 0) {
                NBTTagCompound tag = copyStackTag(stack);
                setPositionTag(tag, "lastBuild", null, null);
                stack.setTagCompound(tag);
            } else {
                player.sendStatusMessage(new TextComponentString(TextFormatting.RED
                        + new TextComponentTranslation("message.gadget.undofailed").getUnformattedComponentText()), true);
            }
        }

        @Override
        public void cancel(CancelReason reason) {
        }
    }

    public static ItemStack getGadget(EntityPlayer player) {
        ItemStack stack = GadgetGeneric.getGadget(player);
        if (!(stack.getItem() instanceof GadgetCopyPaste))
            return ItemStack.EMPTY;

        return stack;
    }

}
