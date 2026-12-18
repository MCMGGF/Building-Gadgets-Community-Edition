package com.direwolf20.buildinggadgets.common.items.gadgets;

import com.direwolf20.buildinggadgets.common.blocks.ModBlocks;
import com.direwolf20.buildinggadgets.common.building.Context;
import com.direwolf20.buildinggadgets.common.config.SyncedConfig;
import com.direwolf20.buildinggadgets.common.entities.BlockBuildEntity;
import com.direwolf20.buildinggadgets.common.items.FakeBuilderWorld;
import com.direwolf20.buildinggadgets.common.items.ModItems;
import com.direwolf20.buildinggadgets.common.jobs.CancelReason;
import com.direwolf20.buildinggadgets.common.jobs.GadgetJob;
import com.direwolf20.buildinggadgets.common.jobs.GadgetJobManager;
import com.direwolf20.buildinggadgets.common.jobs.JobBudget;
import com.direwolf20.buildinggadgets.common.jobs.JobContext;
import com.direwolf20.buildinggadgets.common.jobs.PlacementAction;
import com.direwolf20.buildinggadgets.common.jobs.PlacementPlan;
import com.direwolf20.buildinggadgets.common.jobs.PositionBatchJob;
import com.direwolf20.buildinggadgets.common.jobs.StepResult;
import com.direwolf20.buildinggadgets.common.tools.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import static com.direwolf20.buildinggadgets.common.tools.GadgetUtils.*;

public class GadgetBuilding extends GadgetGeneric {

    public GadgetBuilding() {
        super("buildingtool");
        setMaxDamage(SyncedConfig.durabilityBuilder);
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return SyncedConfig.poweredByFE ? 0 : SyncedConfig.durabilityBuilder;
    }

    @Override
    public int getEnergyCost(ItemStack tool) {
        return SyncedConfig.energyCostBuilder;
    }

    @Override
    public int getDamageCost(ItemStack tool) {
        return SyncedConfig.damageCostBuilder;
    }

    private static void setToolMode(ItemStack tool, BuildingModes mode) {
        //Store the tool's mode in NBT as a string
        NBTTagCompound tagCompound = NBTTool.getOrNewTag(tool);
        tagCompound.setString("mode", mode.getRegistryName());
    }

    public static BuildingModes getToolMode(ItemStack tool) {
        NBTTagCompound tagCompound = NBTTool.getOrNewTag(tool);
        return BuildingModes.byName(tagCompound.getString("mode"));
    }

    public static boolean shouldPlaceAtop(ItemStack stack) {
        return !NBTTool.getOrNewTag(stack).getBoolean("start_inside");
    }

    public static void togglePlaceAtop(EntityPlayer player, ItemStack stack) {
        NBTTool.getOrNewTag(stack).setBoolean("start_inside", shouldPlaceAtop(stack));
        String prefix = "message.gadget.building.placement";
        player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + new TextComponentTranslation(prefix, new TextComponentTranslation(prefix + (shouldPlaceAtop(stack) ? ".atop" : ".inside"))).getUnformattedComponentText()), true);
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> list, ITooltipFlag b) {
        //Add tool information to the tooltip
        super.addInformation(stack, world, list, b);
        list.add(TextFormatting.DARK_GREEN + I18n.format("tooltip.gadget.block") + ": " + getToolBlock(stack).getBlock().getLocalizedName());
        BuildingModes mode = getToolMode(stack);
        list.add(TextFormatting.AQUA + I18n.format("tooltip.gadget.mode") + ": " + (mode == BuildingModes.Surface && getConnectedArea(stack) ? I18n.format("tooltip.gadget.connected") + " " : "") + mode);
        if (getToolMode(stack) != BuildingModes.BuildToMe)
            list.add(TextFormatting.LIGHT_PURPLE + I18n.format("tooltip.gadget.range") + ": " + getToolRange(stack));

        if (getToolMode(stack) == BuildingModes.Surface)
            list.add(TextFormatting.GOLD + I18n.format("tooltip.gadget.fuzzy") + ": " + getFuzzy(stack));

        addInformationRayTraceFluid(list, stack);
        list.add(TextFormatting.YELLOW + I18n.format("tooltip.gadget.building.place_atop") + ": " + shouldPlaceAtop(stack));
        addEnergyInformation(list, stack);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        //On item use, if sneaking, select the block clicked on, else build -- This is called when you right click a tool NOT on a block.
        ItemStack itemstack = player.getHeldItem(hand);
        /*NBTTagCompound tagCompound = itemstack.getTagCompound();
        ByteBuf buf = Unpooled.buffer(16);
        ByteBufUtils.writeTag(buf,tagCompound);
        System.out.println(buf.readableBytes());*/
        player.setActiveHand(hand);
        if (!world.isRemote) {
            if (player.isSneaking()) {
                selectBlock(itemstack, player);
            } else {
                build(player, itemstack, hand);
            }
        } else if (!player.isSneaking()) {
            ToolRenders.updateInventoryCache();
        }
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, itemstack);
    }

    public void setMode(ItemStack heldItem, int modeInt) {
        // Called when we specify a mode with the radial menu
        BuildingModes mode = BuildingModes.values()[modeInt];
        setToolMode(heldItem, mode);
    }

    public void rangeChange(EntityPlayer player, ItemStack heldItem) {
        //Called when the range change hotkey is pressed
        int range = getToolRange(heldItem);
        int changeAmount = (getToolMode(heldItem) != BuildingModes.Surface || (range % 2 == 0)) ? 1 : 2;
        if (player.isSneaking())
            range = (range == 1) ? SyncedConfig.maxRange : range - changeAmount;
        else
            range = (range >= SyncedConfig.maxRange) ? 1 : range + changeAmount;

        setToolRange(heldItem, range);
        player.sendStatusMessage(new TextComponentString(TextFormatting.DARK_AQUA + new TextComponentTranslation("message.gadget.toolrange").getUnformattedComponentText() + ": " + range), true);
    }

    private boolean build(EntityPlayer player, ItemStack stack, EnumHand hand) {
        if (!(player instanceof EntityPlayerMP))
            return false;

        World world = player.world;
        Iterator<BlockPos> coords;
        Predicate<BlockPos> captureFilter = pos -> true;
        List<BlockPos> anchor = getAnchor(stack);

        if (anchor.size() == 0) {
            RayTraceResult lookingAt = VectorTools.getLookingAt(player, stack);
            if (lookingAt == null) {
                return false;
            }
            BlockPos startBlock = lookingAt.getBlockPos();
            EnumFacing sideHit = lookingAt.sideHit;
            Context context = getToolMode(stack).getModeImplementation().createExecutionContext(player, startBlock, sideHit, stack);
            coords = context.getPositionSequence().iterator();
            BiPredicate<BlockPos, IBlockState> validator = context.getValidatorFactory().createValidatorFor(world, stack, player, startBlock);
            captureFilter = pos -> validator.test(pos, context.getBlockProvider().at(pos));
        } else {
            coords = anchor.iterator();
            setAnchor(stack, new ArrayList<BlockPos>());
        }

        final ItemStack heldItem = getGadget(player);
        if (heldItem.isEmpty())
            return false;

        final IBlockState blockState = getToolBlock(heldItem);
        if (blockState == Blocks.AIR.getDefaultState())
            return false;

        final List<BlockPos> undoCoords = new ArrayList<BlockPos>();
        final FakeBuilderWorld jobFakeWorld = new FakeBuilderWorld();
        final boolean[] undoWritten = new boolean[] {false};
        final double playerX = player.posX;
        final double playerY = player.posY + player.getEyeHeight();
        final double playerZ = player.posZ;
        Comparator<PlacementAction> byDistance = Comparator.comparingDouble(action -> action.getPos().distanceSqToCenter(playerX, playerY, playerZ));

        PositionBatchJob job = new PositionBatchJob(
                coords,
                captureFilter,
                pos -> new PlacementAction(PlacementAction.Type.BUILD, pos),
                (jobWorld, jobPlayer, action) -> {
                    IBlockState state = blockState;
                    BlockPos coordinate = action.getPos();
                    if (jobFakeWorld.getWorldType() != WorldType.DEBUG_ALL_BLOCK_STATES) {
                        try {
                            state = blockState.getActualState(jobFakeWorld, coordinate);
                        } catch (Exception ignored) {
                        }
                    }
                    if (placeBlock(jobWorld, jobPlayer, coordinate, state)) {
                        undoCoords.add(coordinate);
                        return true;
                    }
                    return false;
                },
                () -> {
                    if (undoWritten[0])
                        return;
                    undoWritten[0] = true;
                    GadgetUtils.clearCachedRemoteInventory();
                    if (undoCoords.size() > 0) {
                        UndoState undoState = new UndoState(player.dimension, new ArrayList<BlockPos>(undoCoords));
                        pushUndoList(heldItem, undoState);
                    }
                },
                () -> {
                    GadgetUtils.clearCachedRemoteInventory();
                    if (!undoWritten[0]) {
                        undoWritten[0] = true;
                        if (!undoCoords.isEmpty())
                            pushUndoList(heldItem, new UndoState(player.dimension, new ArrayList<BlockPos>(undoCoords)));
                    }
                },
                byDistance) {
            private Set<BlockPos> coordinates = new HashSet<BlockPos>();

            @Override
            protected void beforeCommit(WorldServer world, EntityPlayerMP player, PlacementPlan plan) {
                coordinates = new HashSet<BlockPos>();
                for (PlacementAction action : plan) {
                    coordinates.add(action.getPos());
                }
            }

            @Override
            protected void beforeCommitStep(WorldServer world, EntityPlayerMP player, PlacementPlan plan) {
                jobFakeWorld.setWorldAndState(world, blockState, coordinates);
            }
        };

        return GadgetJobManager.submit((EntityPlayerMP) player, hand, heldItem, job).isAccepted();
    }

    private boolean buildSync(EntityPlayer player, ItemStack stack) {
        World world = player.world;
        List<BlockPos> coords = getAnchor(stack);

        if (coords.size() == 0) {
            RayTraceResult lookingAt = VectorTools.getLookingAt(player, stack);
            if (lookingAt == null) {
                return false;
            }
            BlockPos startBlock = lookingAt.getBlockPos();
            EnumFacing sideHit = lookingAt.sideHit;
            coords = BuildingModes.collectPlacementPos(world, player, startBlock, sideHit, stack, startBlock);
        } else {
            setAnchor(stack, new ArrayList<BlockPos>());
        }
        List<BlockPos> undoCoords = new ArrayList<BlockPos>();
        Set<BlockPos> coordinates = new HashSet<BlockPos>(coords);
        FakeBuilderWorld fakeWorld = new FakeBuilderWorld();

        ItemStack heldItem = getGadget(player);
        if (heldItem.isEmpty())
            return false;

        IBlockState blockState = getToolBlock(heldItem);

        if (blockState != Blocks.AIR.getDefaultState()) {
            IBlockState state = Blocks.AIR.getDefaultState();
            fakeWorld.setWorldAndState(player.world, blockState, coordinates);
            for (BlockPos coordinate : coords) {
                if (fakeWorld.getWorldType() != WorldType.DEBUG_ALL_BLOCK_STATES) {
                    try {
                        state = blockState.getActualState(fakeWorld, coordinate);
                    } catch (Exception ignored) {
                    }
                }
                if (placeBlock(world, player, coordinate, state)) {
                    undoCoords.add(coordinate);
                }
            }
            GadgetUtils.clearCachedRemoteInventory();
            if (undoCoords.size() > 0) {
                UndoState undoState = new UndoState(player.dimension, undoCoords);
                pushUndoList(heldItem, undoState);
            }
        }

        Sorter.Blocks.byDistance(coords, player);
        return true;
    }

    public boolean undoBuild(EntityPlayer player) {
        ItemStack heldItem = getGadget(player);
        if (heldItem.isEmpty())
            return false;

        UndoState undoState = popUndoList(heldItem); //Get the undo list off the tool, exit if empty
        if (undoState == null) {
            player.sendStatusMessage(new TextComponentString(TextFormatting.AQUA + new TextComponentTranslation("message.gadget.nothingtoundo").getUnformattedComponentText()), true);
            return false;
        }
        if (!(player instanceof EntityPlayerMP) || player.world.isRemote) {
            pushUndoList(heldItem, undoState);
            return false;
        }

        UndoBuildJob job = new UndoBuildJob(heldItem, undoState);
        EnumHand hand = heldItem == player.getHeldItemOffhand() ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
        if (GadgetJobManager.submit((EntityPlayerMP) player, hand, heldItem, job).isAccepted())
            return true;

        // The popped state is still owned by the caller when submission fails.
        pushUndoList(heldItem, undoState);
        return false;
    }

    private final class UndoBuildJob implements GadgetJob {
        private final ItemStack tool;
        private final List<PlacementAction> actions = new ArrayList<PlacementAction>();
        private final List<BlockPos> failed = new ArrayList<BlockPos>();
        private final ItemStack silkTool;
        private final int dimension;
        private PlacementPlan plan;
        private int next;
        private boolean planned;
        private boolean written;

        private UndoBuildJob(ItemStack tool, UndoState undoState) {
            this.tool = tool;
            this.dimension = undoState.dimension;
            this.silkTool = tool.copy();
            this.silkTool.addEnchantment(Enchantments.SILK_TOUCH, 1);
            for (BlockPos pos : undoState.coordinates)
                actions.add(new PlacementAction(PlacementAction.Type.UNDO, pos));
        }

        @Override
        public boolean captureStep(WorldServer world, EntityPlayerMP player, int budget) {
            return false;
        }

        @Override
        public StepResult capture(JobContext context, JobBudget budget) {
            return StepResult.done(0, 0, 0);
        }

        @Override
        public CompletableFuture<PlacementPlan> planAsync(Executor executor) {
            return CompletableFuture.supplyAsync(() -> PlacementPlan.copyOf(actions), executor)
                    .thenApply(value -> {
                        plan = value;
                        planned = true;
                        return value;
                    });
        }

        @Override
        public boolean commitStep(WorldServer world, EntityPlayerMP player, int budget) {
            return next < actions.size();
        }

        @Override
        public StepResult commit(JobContext context, JobBudget budget) {
            if (!planned || budget == null || !budget.hasCommitBudget())
                return StepResult.blocked();

            WorldServer world = context.getWorld();
            EntityPlayerMP player = context.getPlayer();
            int processed = 0;
            int succeeded = 0;
            int skipped = 0;
            while (budget.canProcessCommit(processed) && next < actions.size()) {
                BlockPos coord = actions.get(next++).getPos();
                processed++;
                if (!world.isBlockLoaded(coord)) {
                    fail(player, coord);
                    skipped++;
                    continue;
                }

                IBlockState currentBlock = world.getBlockState(coord);
                double distance = coord.getDistance(player.getPosition().getX(), player.getPosition().getY(), player.getPosition().getZ());
                boolean sameDim = player.dimension == dimension;
                boolean cancelled = !GadgetGeneric.EmitEvent.breakBlock(world, coord, currentBlock, player);

                if (distance < 64 && sameDim && currentBlock != ModBlocks.effectBlock.getDefaultState() && !cancelled) {
                    if (currentBlock != Blocks.AIR.getDefaultState()) {
                        if (!player.capabilities.isCreativeMode)
                            currentBlock.getBlock().harvestBlock(world, player, coord, currentBlock, world.getTileEntity(coord), silkTool);
                        world.spawnEntity(new BlockBuildEntity(world, coord, player, currentBlock, 2, getToolActualBlock(tool), false));
                    }
                    succeeded++;
                } else {
                    fail(player, coord);
                    skipped++;
                }
            }

            if (next < actions.size())
                return StepResult.more(processed, succeeded, skipped);
            writeFailedOnce(player);
            return StepResult.done(processed, succeeded, skipped);
        }

        private void fail(EntityPlayerMP player, BlockPos coord) {
            player.sendStatusMessage(new TextComponentString(TextFormatting.RED + new TextComponentTranslation("message.gadget.undofailed").getUnformattedComponentText()), true);
            failed.add(coord);
        }

        @Override
        public void cancel(CancelReason reason) {
            while (next < actions.size())
                failed.add(actions.get(next++).getPos());
            writeFailedOnce(null);
        }

        private void writeFailedOnce(@Nullable EntityPlayerMP player) {
            if (written)
                return;
            written = true;
            GadgetUtils.clearCachedRemoteInventory();
            if (!failed.isEmpty())
                pushUndoList(tool, new UndoState(player == null ? dimension : player.dimension, new ArrayList<BlockPos>(failed)));
        }
    }

    private boolean placeBlock(World world, EntityPlayer player, BlockPos pos, IBlockState setBlock) {
        if (!player.isAllowEdit())
            return false;

        if( world.isOutsideBuildHeight(pos) )
            return false;

        ItemStack heldItem = getGadget(player);
        if (heldItem.isEmpty())
            return false;

        boolean useConstructionPaste = false;

        ItemStack itemStack;
        if (setBlock.getBlock().canSilkHarvest(world, pos, setBlock, player)) {
            itemStack = InventoryManipulation.getSilkTouchDrop(setBlock);
        } else {
            itemStack = setBlock.getBlock().getPickBlock(setBlock, null, world, pos, player);
        }
        if (itemStack.getItem().equals(Items.AIR)) {
            itemStack = setBlock.getBlock().getPickBlock(setBlock, null, world, pos, player);
        }

        NonNullList<ItemStack> drops = NonNullList.create();
        setBlock.getBlock().getDrops(drops, world, pos, setBlock, 0);
        int neededItems = 0;
        for (ItemStack drop : drops) {
            if (drop.getItem().equals(itemStack.getItem())) {
                neededItems++;
            }
        }
        if (neededItems == 0) {
            neededItems = 1;
        }
        if (!world.isBlockModifiable(player, pos)) {
            return false;
        }
        BlockSnapshot blockSnapshot = BlockSnapshot.getBlockSnapshot(world, pos);
        if (ForgeEventFactory.onPlayerBlockPlace(player, blockSnapshot, EnumFacing.UP, EnumHand.MAIN_HAND).isCanceled()) {
            return false;
        }
        ItemStack constructionPaste = new ItemStack(ModItems.constructionPaste);
        if (InventoryManipulation.countItem(itemStack, player, world) < neededItems) {
            //if (InventoryManipulation.countItem(constructionStack, player) == 0) {
            if (InventoryManipulation.countPaste(player) < neededItems) {
                return false;
            }
            itemStack = constructionPaste.copy();
            useConstructionPaste = true;
        }

        if (!this.canUse(heldItem, player))
            return false;

        //ItemStack constructionStack = InventoryManipulation.getSilkTouchDrop(ModBlocks.constructionBlock.getDefaultState());
        boolean useItemSuccess;
        if (useConstructionPaste) {
            useItemSuccess = InventoryManipulation.usePaste(player, 1);
        } else {
            useItemSuccess = InventoryManipulation.useItem(itemStack, player, neededItems, world);
        }
        if (useItemSuccess) {
            this.applyDamage(heldItem, player);
            world.spawnEntity(new BlockBuildEntity(world, pos, player, setBlock, 1, getToolActualBlock(heldItem), useConstructionPaste));
            return true;
        }
        return false;
    }

    public static ItemStack getGadget(EntityPlayer player) {
        ItemStack stack = GadgetGeneric.getGadget(player);
        if (!(stack.getItem() instanceof GadgetBuilding))
            return ItemStack.EMPTY;

        return stack;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 20;
    }

}
