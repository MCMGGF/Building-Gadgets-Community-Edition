package com.direwolf20.buildinggadgets.common.items.gadgets;

import com.direwolf20.buildinggadgets.client.gui.GuiProxy;
import com.direwolf20.buildinggadgets.common.BuildingGadgets;
import com.direwolf20.buildinggadgets.common.blocks.ConstructionBlockTileEntity;
import com.direwolf20.buildinggadgets.common.blocks.ModBlocks;
import com.direwolf20.buildinggadgets.common.building.Region;
import com.direwolf20.buildinggadgets.common.config.SyncedConfig;
import com.direwolf20.buildinggadgets.common.entities.BlockBuildEntity;
import com.direwolf20.buildinggadgets.common.jobs.ActionBatchJob;
import com.direwolf20.buildinggadgets.common.jobs.GadgetJob;
import com.direwolf20.buildinggadgets.common.jobs.GadgetJobManager;
import com.direwolf20.buildinggadgets.common.jobs.JobBudget;
import com.direwolf20.buildinggadgets.common.jobs.JobContext;
import com.direwolf20.buildinggadgets.common.jobs.PlacementAction;
import com.direwolf20.buildinggadgets.common.jobs.PlacementPlan;
import com.direwolf20.buildinggadgets.common.jobs.StepResult;
import com.direwolf20.buildinggadgets.common.tools.BlockPosState;
import com.direwolf20.buildinggadgets.common.tools.GadgetUtils;
import com.direwolf20.buildinggadgets.common.tools.VectorTools;
import com.direwolf20.buildinggadgets.common.tools.WorldSave;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumFacing.Axis;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class GadgetDestruction extends GadgetGeneric {
    private static final int[][] CONNECTED_OFFSETS = createConnectedOffsets();

    public GadgetDestruction() {
        super("destructiontool");
        setMaxDamage(SyncedConfig.durabilityDestruction);
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return SyncedConfig.poweredByFE ? 0 : SyncedConfig.durabilityDestruction;
    }

    @Override
    public int getEnergyMax() {
        return SyncedConfig.energyMaxDestruction;
    }

    @Override
    public int getEnergyCost(ItemStack tool) {
        return SyncedConfig.energyCostDestruction * getCostMultiplier(tool);
    }

    @Override
    public int getDamageCost(ItemStack tool) {
        return SyncedConfig.damageCostDestruction * getCostMultiplier(tool);
    }

    private int getCostMultiplier(ItemStack tool) {
        return (int) (SyncedConfig.nonFuzzyEnabledDestruction && !getFuzzy(tool) ? SyncedConfig.nonFuzzyMultiplierDestruction : 1);
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> list, ITooltipFlag b) {
        super.addInformation(stack, world, list, b);
        list.add(TextFormatting.RED + I18n.format("tooltip.gadget.destroywarning"));
        list.add(TextFormatting.AQUA + I18n.format("tooltip.gadget.destroyshowoverlay") + ": " + getOverlay(stack));
        list.add(TextFormatting.YELLOW + I18n.format("tooltip.gadget.connected_area") + ": " + getConnectedArea(stack));
        if (SyncedConfig.nonFuzzyEnabledDestruction)
            list.add(TextFormatting.GOLD + I18n.format("tooltip.gadget.fuzzy") + ": " + getFuzzy(stack));

        addInformationRayTraceFluid(list, stack);
        addEnergyInformation(list,stack);
    }

    @Nullable
    public static String getUUID(ItemStack stack) {
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
        }
        String uuid = tagCompound.getString("UUID");
        if (uuid.isEmpty()) {
            UUID uid = UUID.randomUUID();
            tagCompound.setString("UUID", uid.toString());
            stack.setTagCompound(tagCompound);
            uuid = uid.toString();
        }
        return uuid;
    }

    public static void setAnchor(ItemStack stack, BlockPos pos) {
        GadgetUtils.writePOSToNBT(stack, pos, "anchor");
    }

    public static BlockPos getAnchor(ItemStack stack) {
        return GadgetUtils.getPOSFromNBT(stack, "anchor");
    }

    public static void setAnchorSide(ItemStack stack, EnumFacing side) {
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
        }
        if (side == null) {
            if (tagCompound.getTag("anchorSide") != null) {
                tagCompound.removeTag("anchorSide");
                stack.setTagCompound(tagCompound);
            }
            return;
        }
        tagCompound.setString("anchorSide", side.getName());
        stack.setTagCompound(tagCompound);
    }

    public static EnumFacing getAnchorSide(ItemStack stack) {
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) {
            return null;
        }
        String facing = tagCompound.getString("anchorSide");
        if (facing.isEmpty()) return null;
        return EnumFacing.byName(facing);
    }

    public static void setToolValue(ItemStack stack, int value, String valueName) {
        //Store the tool's range in NBT as an Integer
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
        }
        tagCompound.setInteger(valueName, value);
        stack.setTagCompound(tagCompound);
    }

    public static int getToolValue(ItemStack stack, String valueName) {
        //Store the tool's range in NBT as an Integer
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
        }
        return tagCompound.getInteger(valueName);
    }

    public static boolean getOverlay(ItemStack stack) {
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
            tagCompound.setBoolean("overlay", true);
            tagCompound.setBoolean("fuzzy", true);
            stack.setTagCompound(tagCompound);
            return true;
        }
        if (tagCompound.hasKey("overlay")) {
            return tagCompound.getBoolean("overlay");
        }
        tagCompound.setBoolean("overlay", true);
        stack.setTagCompound(tagCompound);
        return true;
    }

    private static void setOverlay(ItemStack stack, boolean showOverlay) {
        NBTTagCompound tagCompound = stack.getTagCompound();
        if (tagCompound == null) {
            tagCompound = new NBTTagCompound();
        }
        tagCompound.setBoolean("overlay", showOverlay);
        stack.setTagCompound(tagCompound);
    }

    public void switchOverlay(EntityPlayer player, ItemStack stack) {
        boolean overlay = !getOverlay(stack);
        setOverlay(stack, overlay);
        player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + new TextComponentTranslation("tooltip.gadget.destroyshowoverlay").getUnformattedComponentText() + ": " + overlay), true);
    }

    private static List<EnumFacing> assignDirections(EnumFacing side, EntityPlayer player) {
        List<EnumFacing> dirs = new ArrayList<>();
        EnumFacing depth = side.getOpposite();
        boolean vertical = side.getAxis() == Axis.Y;
        EnumFacing up = vertical ? player.getHorizontalFacing() : EnumFacing.UP;
        EnumFacing left = vertical ? up.rotateY() : side.rotateYCCW();
        EnumFacing right = left.getOpposite();
        if (side == EnumFacing.DOWN)
            up = up.getOpposite();

        EnumFacing down = up.getOpposite();
        dirs.add(left);
        dirs.add(right);
        dirs.add(up);
        dirs.add(down);
        dirs.add(depth);
        return dirs;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        player.setActiveHand(hand);
        if (!world.isRemote) {
            if (!player.isSneaking()) {
                RayTraceResult lookingAt = VectorTools.getLookingAt(player, stack);
                if (lookingAt == null && getAnchor(stack) == null) { //If we aren't looking at anything, exit
                    return new ActionResult<>(EnumActionResult.FAIL, stack);
                }
                BlockPos startBlock = (getAnchor(stack) == null) ? lookingAt.getBlockPos() : getAnchor(stack);
                EnumFacing sideHit = (getAnchorSide(stack) == null) ? lookingAt.sideHit : getAnchorSide(stack);
                clearArea(world, startBlock, sideHit, player, stack);
                if (getAnchor(stack) != null) {
                    setAnchor(stack, null);
                    setAnchorSide(stack, null);
                    player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + new TextComponentTranslation("message.gadget.anchorremove").getUnformattedComponentText()), true);
                }
            }
        } else {
            if (player.isSneaking()) {
                player.openGui(BuildingGadgets.instance, GuiProxy.DestructionID, world, hand.ordinal(), 0, 0);
                return new ActionResult<>(EnumActionResult.SUCCESS, stack);
            }
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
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
            setAnchorSide(stack, lookingAt.sideHit);
            player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + new TextComponentTranslation("message.gadget.anchorrender").getUnformattedComponentText()), true);
        } else {
            setAnchor(stack, null);
            setAnchorSide(stack, null);
            player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + new TextComponentTranslation("message.gadget.anchorremove").getUnformattedComponentText()), true);
        }
    }

    public static Set<BlockPos> getArea(World world, BlockPos pos, EnumFacing incomingSide, EntityPlayer player, ItemStack stack) {
        int depth = getToolValue(stack, "depth");
        if (depth == 0)
            return Collections.emptySet();

        BlockPos startPos = (getAnchor(stack) == null) ? pos : getAnchor(stack);
        EnumFacing side = (getAnchorSide(stack) == null) ? incomingSide : getAnchorSide(stack);
        Region selectionRegion = createSelectionRegion(startPos, side, player, stack);
        boolean fuzzy = !SyncedConfig.nonFuzzyEnabledDestruction || GadgetGeneric.getFuzzy(stack);
        IBlockState stateTarget = fuzzy ? null : world.isBlockLoaded(pos) ? world.getBlockState(pos) : null;
        IBlockState connectedStateTarget = world.isBlockLoaded(startPos) ? world.getBlockState(startPos) : null;
        Set<BlockPos> result = new LinkedHashSet<>();

        if (GadgetGeneric.getConnectedArea(stack)) {
            collectConnectedArea(world, selectionRegion, startPos, player, connectedStateTarget, fuzzy, result);
        } else {
            RegionCursor cursor = new RegionCursor(selectionRegion);
            while (cursor.hasNext()) {
                BlockPos next = cursor.next();
                if (validBlock(world, next, player, stateTarget, fuzzy))
                    result.add(next);
            }
        }
        return result;
    }

    private static Region createSelectionRegion(BlockPos startPos, EnumFacing side, EntityPlayer player, ItemStack stack) {
        List<EnumFacing> directions = assignDirections(side, player);
        String[] directionNames = new String[] {"right", "left", "up", "down", "depth"};
        Region selectionRegion = new Region(startPos);
        for (int i = 0; i < directionNames.length; i++) {
            selectionRegion = selectionRegion.union(new Region(
                    startPos.offset(directions.get(i), getToolValue(stack, directionNames[i]) - (i == 4 ? 1 : 0))
            ));
        }
        return selectionRegion;
    }

    private static void collectConnectedArea(
            World world,
            Region selectionRegion,
            BlockPos startPos,
            EntityPlayer player,
            @Nullable IBlockState stateTarget,
            boolean fuzzy,
            Set<BlockPos> result) {
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> searched = new HashSet<>();
        searched.add(startPos);
        if (selectionRegion.contains(startPos) && validBlock(world, startPos, player, stateTarget, fuzzy))
            queue.add(startPos);

        while (!queue.isEmpty()) {
            BlockPos current = queue.remove();
            result.add(current);
            for (int[] offset : CONNECTED_OFFSETS) {
                BlockPos neighbor = current.add(offset[0], offset[1], offset[2]);
                if (!searched.add(neighbor) || !selectionRegion.contains(neighbor))
                    continue;
                if (validBlock(world, neighbor, player, stateTarget, fuzzy))
                    queue.add(neighbor);
            }
        }
    }

    private static int[][] createConnectedOffsets() {
        List<int[]> offsets = new ArrayList<>(26);
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (x != 0 || y != 0 || z != 0)
                        offsets.add(new int[] {x, y, z});
                }
            }
        }
        return offsets.toArray(new int[offsets.size()][]);
    }

    private static final class RegionCursor implements Iterator<BlockPos> {
        private final Region region;
        private int x;
        private int y;
        private int z;
        private boolean hasNext = true;

        private RegionCursor(Region region) {
            this.region = region;
            this.x = region.getMinX();
            this.y = region.getMinY();
            this.z = region.getMinZ();
        }

        @Override
        public boolean hasNext() {
            return hasNext;
        }

        @Override
        public BlockPos next() {
            if (!hasNext)
                throw new NoSuchElementException();

            BlockPos result = new BlockPos(x, y, z);
            if (++z > region.getMaxZ()) {
                z = region.getMinZ();
                if (++y > region.getMaxY()) {
                    y = region.getMinY();
                    if (++x > region.getMaxX())
                        hasNext = false;
                }
            }
            return result;
        }
    }

    private static boolean validBlock(World world, BlockPos voidPos, EntityPlayer player, @Nullable IBlockState stateTarget, boolean fuzzy) {
        if (!world.isBlockLoaded(voidPos))
            return false;

        IBlockState currentBlock = world.getBlockState(voidPos);
        if (! fuzzy && currentBlock != stateTarget) return false;
        TileEntity te = world.getTileEntity(voidPos);
        if (currentBlock.getBlock().isAir(currentBlock, world, voidPos)) return false;
        //if (currentBlock.getBlock().getMaterial(currentBlock).isLiquid()) return false;
        if (currentBlock.equals(ModBlocks.effectBlock.getDefaultState())) return false;
        if ((te != null) && !(te instanceof ConstructionBlockTileEntity)) return false;
        if (currentBlock.getBlockHardness(world, voidPos) < 0) return false;

        ItemStack tool = getGadget(player);
        if (tool.isEmpty()) return false;

        if (!player.isAllowEdit()) {
            return false;
        }

        return world.isBlockModifiable(player, voidPos);
    }

    private void clearArea(World world, BlockPos pos, EnumFacing side, EntityPlayer player, ItemStack stack) {
        if (!(player instanceof EntityPlayerMP))
            return;

        if (getToolValue(stack, "depth") == 0 || !world.isBlockLoaded(pos))
            return;

        BlockPos startPos = (getAnchor(stack) == null) ? pos : getAnchor(stack);
        EnumFacing selectedSide = (getAnchorSide(stack) == null) ? side : getAnchorSide(stack);
        Region selectionRegion = createSelectionRegion(startPos, selectedSide, player, stack);
        boolean fuzzy = !SyncedConfig.nonFuzzyEnabledDestruction || GadgetGeneric.getFuzzy(stack);
        IBlockState stateTarget = fuzzy ? null : world.getBlockState(pos);
        IBlockState connectedStateTarget = world.isBlockLoaded(startPos) ? world.getBlockState(startPos) : null;
        DestructionJob job = new DestructionJob(
                selectionRegion,
                startPos,
                stateTarget,
                connectedStateTarget,
                fuzzy,
                GadgetGeneric.getConnectedArea(stack),
                getUUID(stack)
        );
        GadgetJobManager.submit((EntityPlayerMP) player, stack, job);
    }

    public void undo(EntityPlayer player, ItemStack stack) {
        if (!(player instanceof EntityPlayerMP))
            return;

        World world = player.world;
        WorldSave worldSave = WorldSave.getWorldSaveDestruction(world);

        NBTTagCompound saveCompound = worldSave.getCompoundFromUUID(getUUID(stack));
        if (saveCompound == null)
            return;

        int dimension = saveCompound.getInteger("dimension");
        if( dimension != player.dimension )
            return;

        NBTTagList list = saveCompound.getTagList("mapping", Constants.NBT.TAG_COMPOUND);
        if( list.tagCount() == 0 )
            return;

        List<PlacementAction> actions = new ArrayList<>();
        for( int i = 0; i < list.tagCount(); i ++ ) {
            NBTTagCompound compound = list.getCompoundTagAt( i );
            BlockPosState posState = BlockPosState.fromCompound(compound);

            if (posState == null)
                continue;

            actions.add(new PlacementAction(PlacementAction.Type.UNDO, posState.getPos(), posState.getState(), posState.getState(), ItemStack.EMPTY, posState.isPaste()));
        }
        if (actions.isEmpty())
            return;

        final String undoId = getUUID(stack);
        ActionBatchJob job = new ActionBatchJob(
                actions,
                (jobWorld, jobPlayer, action) -> {
                    if (!jobWorld.isBlockLoaded(action.getPos()))
                        return false;

                    IBlockState state = jobWorld.getBlockState(action.getPos());
                    if (!state.getBlock().isAir(state, jobWorld, action.getPos()) && !state.getMaterial().isLiquid())
                        return false;

                    BlockSnapshot blockSnapshot = BlockSnapshot.getBlockSnapshot(jobWorld, action.getPos());
                    if (!GadgetGeneric.EmitEvent.placeBlock(jobPlayer, blockSnapshot, EnumFacing.UP, EnumHand.MAIN_HAND))
                        return false;

                    jobWorld.spawnEntity(new BlockBuildEntity(jobWorld, action.getPos(), jobPlayer, action.getState(), 1, action.getActualState(), action.isUseConstructionPaste()));
                    removeUndoRecord(jobWorld, undoId, action.getPos());
                    return true;
                },
                () -> {
                    worldSave.markForSaving();
                },
                worldSave::markForSaving,
                null);
        GadgetJobManager.submit((EntityPlayerMP) player, stack, job);
    }

    private static void removeUndoRecord(World world, String undoId, BlockPos pos) {
        WorldSave worldSave = WorldSave.getWorldSaveDestruction(world);
        NBTTagCompound saveCompound = worldSave.getCompoundFromUUID(undoId);
        if (saveCompound == null)
            return;

        NBTTagList mapping = saveCompound.getTagList("mapping", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < mapping.tagCount(); i++) {
            NBTTagCompound record = mapping.getCompoundTagAt(i);
            if (!record.hasKey("block_pos", Constants.NBT.TAG_COMPOUND))
                continue;
            BlockPos recordedPos = NBTUtil.getPosFromTag(record.getCompoundTag("block_pos"));
            if (!pos.equals(recordedPos))
                continue;

            mapping.removeTag(i);
            saveCompound.setTag("mapping", mapping);
            worldSave.addToMap(undoId, saveCompound);
            worldSave.markForSaving();
            return;
        }
    }

    private boolean destroyBlock(World world, BlockPos voidPos, EntityPlayer player) {
        ItemStack tool = getGadget(player);
        if (tool.isEmpty())
            return false;

        if( !this.canUse(tool, player) )
            return false;

        if( !GadgetGeneric.EmitEvent.breakBlock(world, voidPos, world.getBlockState(voidPos), player) )
            return false;

        this.applyDamage(tool, player);

        world.spawnEntity(new BlockBuildEntity(world, voidPos, player, world.getBlockState(voidPos), 2, Blocks.AIR.getDefaultState(), false));
        return true;
    }

    public static ItemStack getGadget(EntityPlayer player) {
        ItemStack stack = GadgetGeneric.getGadget(player);
        if (!(stack.getItem() instanceof GadgetDestruction))
            return ItemStack.EMPTY;

        return stack;
    }

    private final class DestructionJob implements GadgetJob {
        private final Region selectionRegion;
        private final BlockPos startPos;
        @Nullable
        private final IBlockState stateTarget;
        @Nullable
        private final IBlockState connectedStateTarget;
        private final boolean fuzzy;
        private final boolean connected;
        private final String undoId;
        private final List<BlockPos> captured = new ArrayList<>();
        private final Set<BlockPos> searched = new HashSet<>();
        private final Queue<BlockPos> queue = new ArrayDeque<>();

        private int nextX;
        private int nextY;
        private int nextZ;
        private BlockPos current;
        private int neighborIndex;
        private boolean emitCurrent;
        private boolean captureInitialized;
        private boolean captureFinished;
        private boolean commitStarted;
        private boolean finished;
        private boolean cancelled;
        private boolean undoStarted;
        private NBTTagCompound undoCompound;
        private PlacementPlan plan;
        private Iterator<PlacementAction> commitIterator;

        private DestructionJob(
                Region selectionRegion,
                BlockPos startPos,
                @Nullable IBlockState stateTarget,
                @Nullable IBlockState connectedStateTarget,
                boolean fuzzy,
                boolean connected,
                String undoId) {
            this.selectionRegion = selectionRegion;
            this.startPos = new BlockPos(startPos);
            this.stateTarget = stateTarget;
            this.connectedStateTarget = connectedStateTarget;
            this.fuzzy = fuzzy;
            this.connected = connected;
            this.undoId = undoId;
            this.nextX = selectionRegion.getMinX();
            this.nextY = selectionRegion.getMinY();
            this.nextZ = selectionRegion.getMinZ();
        }

        @Override
        public boolean captureStep(net.minecraft.world.WorldServer world, EntityPlayerMP player, int budget) {
            if (captureFinished)
                return false;

            int remaining = Math.max(1, budget);
            int processed = 0;
            while (processed < remaining) {
                if (!captureNext(world, player))
                    break;
                processed++;
            }
            return !captureFinished;
        }

        @Override
        public StepResult capture(JobContext context, JobBudget budget) {
            if (captureFinished)
                return StepResult.done(0, 0, 0);
            if (budget == null || !budget.hasSnapshotBudget())
                return StepResult.blocked();

            int processed = 0;
            int capturedBefore = captured.size();
            while (budget.canProcessSnapshot(processed)) {
                if (!captureNext(context.getWorld(), context.getPlayer()))
                    break;
                processed++;
            }

            int accepted = captured.size() - capturedBefore;
            return captureFinished
                    ? StepResult.done(processed, accepted, processed - accepted)
                    : StepResult.more(processed, accepted, processed - accepted);
        }

        private boolean captureNext(net.minecraft.world.WorldServer world, EntityPlayerMP player) {
            if (!connected) {
                if (nextX > selectionRegion.getMaxX())
                    return finishCapture();

                BlockPos candidate = new BlockPos(nextX, nextY, nextZ);
                advanceRegionCursor();
                if (validBlock(world, candidate, player, stateTarget, fuzzy))
                    captured.add(candidate);
                return true;
            }

            if (!captureInitialized) {
                captureInitialized = true;
                searched.add(startPos);
                if (selectionRegion.contains(startPos)
                        && validBlock(world, startPos, player, connectedStateTarget, fuzzy)) {
                    queue.add(startPos);
                }
                return true;
            }

            if (current == null) {
                if (queue.isEmpty())
                    return finishCapture();
                current = queue.remove();
                neighborIndex = 0;
                emitCurrent = true;
            }

            if (emitCurrent) {
                captured.add(current);
                emitCurrent = false;
                return true;
            }

            if (neighborIndex < CONNECTED_OFFSETS.length) {
                int[] offset = CONNECTED_OFFSETS[neighborIndex++];
                BlockPos neighbor = current.add(offset[0], offset[1], offset[2]);
                if (searched.add(neighbor)
                        && selectionRegion.contains(neighbor)
                        && validBlock(world, neighbor, player, connectedStateTarget, fuzzy)) {
                    queue.add(neighbor);
                }
                if (neighborIndex == CONNECTED_OFFSETS.length)
                    current = null;
                return true;
            }

            current = null;
            return true;
        }

        private boolean finishCapture() {
            captureFinished = true;
            return false;
        }

        private void advanceRegionCursor() {
            if (++nextZ <= selectionRegion.getMaxZ())
                return;
            nextZ = selectionRegion.getMinZ();
            if (++nextY <= selectionRegion.getMaxY())
                return;
            nextY = selectionRegion.getMinY();
            nextX++;
        }

        @Override
        public CompletableFuture<PlacementPlan> planAsync(Executor executor) {
            return CompletableFuture.supplyAsync(() -> {
                List<PlacementAction> actions = new ArrayList<>(captured.size());
                for (BlockPos pos : captured)
                    actions.add(new PlacementAction(PlacementAction.Type.DESTROY, pos));
                return PlacementPlan.copyOf(actions);
            }, executor).thenApply(placementPlan -> {
                plan = placementPlan;
                return placementPlan;
            });
        }

        @Override
        public boolean commitStep(net.minecraft.world.WorldServer world, EntityPlayerMP player, int budget) {
            if (plan == null)
                return true;
            if (!commitStarted) {
                commitIterator = plan.iterator();
                commitStarted = true;
            }

            int remaining = Math.max(1, budget);
            while (remaining-- > 0 && commitIterator.hasNext())
                commitOne(world, player, commitIterator.next());

            if (!commitIterator.hasNext())
                finishOnce(world);
            return commitIterator.hasNext();
        }

        @Override
        public StepResult commit(JobContext context, JobBudget budget) {
            if (plan == null || budget == null || !budget.hasCommitBudget())
                return StepResult.blocked();
            if (!commitStarted) {
                commitIterator = plan.iterator();
                commitStarted = true;
            }

            int processed = 0;
            int succeeded = 0;
            int skipped = 0;
            while (budget.canProcessCommit(processed) && commitIterator.hasNext()) {
                PlacementAction action = commitIterator.next();
                processed++;
                if (!context.getWorld().isBlockLoaded(action.getPos())) {
                    skipped++;
                    continue;
                }
                if (commitOne(context.getWorld(), context.getPlayer(), action))
                    succeeded++;
                else
                    skipped++;
            }

            if (!commitIterator.hasNext()) {
                finishOnce(context.getWorld());
                return StepResult.done(processed, succeeded, skipped);
            }
            return StepResult.more(processed, succeeded, skipped);
        }

        private boolean commitOne(net.minecraft.world.WorldServer world, EntityPlayerMP player, PlacementAction action) {
            BlockPos voidPos = action.getPos();
            if (!world.isBlockLoaded(voidPos))
                return false;
            if (!validBlock(world, voidPos, player, connected ? connectedStateTarget : stateTarget, fuzzy))
                return false;

            IBlockState blockState = world.getBlockState(voidPos);
            if (blockState.getBlock().isAir(blockState, world, voidPos))
                return false;

            IBlockState pasteState = Blocks.AIR.getDefaultState();
            if (blockState.getBlock() == ModBlocks.constructionBlock) {
                TileEntity te = world.getTileEntity(voidPos);
                if (te instanceof ConstructionBlockTileEntity)
                    pasteState = ((ConstructionBlockTileEntity) te).getActualBlockState();
            }

            boolean isPaste = pasteState != null && pasteState != Blocks.AIR.getDefaultState();
            if (!destroyBlock(world, voidPos, player))
                return false;

            appendUndo(world, player, new BlockPosState(voidPos, isPaste ? pasteState : blockState, isPaste));
            return true;
        }

        private void appendUndo(net.minecraft.world.WorldServer world, EntityPlayer player, BlockPosState state) {
            if (!undoStarted) {
                undoStarted = true;
                undoCompound = new NBTTagCompound();
                undoCompound.setTag("mapping", new NBTTagList());
                undoCompound.setInteger("dimension", player.dimension);
            }

            NBTTagList mapping = undoCompound.getTagList("mapping", Constants.NBT.TAG_COMPOUND);
            mapping.appendTag(state.toCompound());
            undoCompound.setTag("mapping", mapping);

            WorldSave worldSave = WorldSave.getWorldSaveDestruction(world);
            worldSave.addToMap(undoId, undoCompound);
            worldSave.markForSaving();
        }

        private void finishOnce(net.minecraft.world.WorldServer world) {
            if (finished)
                return;
            finished = true;
            persistUndo(world);
        }

        private void persistUndo(net.minecraft.world.WorldServer world) {
            if (!undoStarted)
                return;
            WorldSave worldSave = WorldSave.getWorldSaveDestruction(world);
            worldSave.addToMap(undoId, undoCompound);
            worldSave.markForSaving();
        }

        @Override
        public void cancel(com.direwolf20.buildinggadgets.common.jobs.CancelReason reason) {
            if (cancelled)
                return;
            cancelled = true;
        }

        @Override
        public void cancel(JobContext context, com.direwolf20.buildinggadgets.common.jobs.CancelReason reason) {
            if (cancelled)
                return;
            cancelled = true;
            if (context != null)
                persistUndo(context.getWorld());
        }
    }
}
