package com.direwolf20.buildinggadgets.common.items.gadgets;

import com.direwolf20.buildinggadgets.common.config.SyncedConfig;
import com.direwolf20.buildinggadgets.common.building.Context;
import com.direwolf20.buildinggadgets.common.entities.BlockBuildEntity;
import com.direwolf20.buildinggadgets.common.items.FakeBuilderWorld;
import com.direwolf20.buildinggadgets.common.items.ModItems;
import com.direwolf20.buildinggadgets.common.jobs.JobContext;
import com.direwolf20.buildinggadgets.common.jobs.GadgetJobManager;
import com.direwolf20.buildinggadgets.common.jobs.PlacementAction;
import com.direwolf20.buildinggadgets.common.jobs.PlacementCommitResult;
import com.direwolf20.buildinggadgets.common.jobs.PlacementCommitter;
import com.direwolf20.buildinggadgets.common.jobs.PlacementPlan;
import com.direwolf20.buildinggadgets.common.jobs.PositionBatchJob;
import com.direwolf20.buildinggadgets.common.tools.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.enchantment.EnchantmentHelper;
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
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.UUID;

import static com.direwolf20.buildinggadgets.common.tools.GadgetUtils.*;

public class GadgetExchanger extends GadgetGeneric {

    public GadgetExchanger() {
        super("exchangertool");
        setMaxDamage(SyncedConfig.durabilityExchanger);
    }

    @Override
    public int getMaxDamage(ItemStack stack) {
        return SyncedConfig.poweredByFE ? 0 : SyncedConfig.durabilityExchanger;
    }

    @Override
    public int getEnergyCost(ItemStack tool) {
        return SyncedConfig.energyCostExchanger;
    }

    @Override
    public int getDamageCost(ItemStack tool) {
        return SyncedConfig.damageCostExchanger;
    }

    @Override
    public int getItemEnchantability() {
        return 3;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        if (EnchantmentHelper.getEnchantments(book).containsKey(Enchantments.SILK_TOUCH)) {
            return true;
        }
        return super.isBookEnchantable(stack, book);
    }

    @Override
    public boolean canApplyAtEnchantingTable(ItemStack stack, net.minecraft.enchantment.Enchantment enchantment) {
        if (enchantment == Enchantments.SILK_TOUCH) {
            return true;
        }
        return super.canApplyAtEnchantingTable(stack, enchantment);
    }

    private static void setToolMode(ItemStack tool, ExchangingModes mode) {
        //Store the tool's mode in NBT as a string
        NBTTagCompound tagCompound = NBTTool.getOrNewTag(tool);
        tagCompound.setString("mode", mode.getRegistryName());
    }

    public static ExchangingModes getToolMode(ItemStack tool) {
        NBTTagCompound tagCompound = NBTTool.getOrNewTag(tool);
        return ExchangingModes.byName(tagCompound.getString("mode"));
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> list, ITooltipFlag b) {
        super.addInformation(stack, world, list, b);
        list.add(TextFormatting.DARK_GREEN + I18n.format("tooltip.gadget.block") + ": " + getToolBlock(stack).getBlock().getLocalizedName());
        ExchangingModes mode = getToolMode(stack);
        list.add(TextFormatting.AQUA + I18n.format("tooltip.gadget.mode") + ": " + (mode == ExchangingModes.Surface && getConnectedArea(stack) ? I18n.format("tooltip.gadget.connected") + " " : "") + mode);
        list.add(TextFormatting.LIGHT_PURPLE + I18n.format("tooltip.gadget.range") + ": " + getToolRange(stack));
        list.add(TextFormatting.GOLD + I18n.format("tooltip.gadget.fuzzy") + ": " + getFuzzy(stack));
        addInformationRayTraceFluid(list, stack);
        addEnergyInformation(list, stack);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack itemstack = player.getHeldItem(hand);
        player.setActiveHand(hand);
        if (!world.isRemote) {
            if (player.isSneaking()) {
                selectBlock(itemstack, player);
            } else {
                exchange(player, itemstack, hand);
            }
        } else if (!player.isSneaking()) {
            ToolRenders.updateInventoryCache();
        }
        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, itemstack);
    }

    public void setMode(ItemStack heldItem, int modeInt) {
        //Called when we specify a mode with the radial menu
        ExchangingModes mode = ExchangingModes.values()[modeInt];
        setToolMode(heldItem, mode);
    }

    public void rangeChange(EntityPlayer player, ItemStack heldItem) {
        int range = getToolRange(heldItem);
        int changeAmount = (getToolMode(heldItem) == ExchangingModes.Grid || (range % 2 == 0)) ? 1 : 2;
        if (player.isSneaking()) {
            range = (range <= 1) ? SyncedConfig.maxRange : range - changeAmount;
        } else {
            range = (range >= SyncedConfig.maxRange) ? 1 : range + changeAmount;
        }
        setToolRange(heldItem, range);
        player.sendStatusMessage(new TextComponentString(TextFormatting.DARK_AQUA + new TextComponentTranslation("message.gadget.toolrange").getUnformattedComponentText() + ": " + range), true);
    }

    private boolean exchange(EntityPlayer player, ItemStack stack, EnumHand hand) {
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

        final ItemStack heldItem = player.getHeldItem(hand);
        if (heldItem.isEmpty() || !(heldItem.getItem() instanceof GadgetExchanger))
            return false;

        final IBlockState blockState = getToolBlock(heldItem);
        if (blockState == Blocks.AIR.getDefaultState())
            return false;

        final UUID toolIdentity = JobContext.ensureJobUuid(heldItem);
        final FakeBuilderWorld fakeWorld = new FakeBuilderWorld();
        PositionBatchJob job = new PositionBatchJob(
                coords,
                captureFilter,
                pos -> new PlacementAction(PlacementAction.Type.EXCHANGE, pos),
                new PlacementCommitter() {
                    @Override
                    public boolean commit(WorldServer jobWorld, EntityPlayerMP jobPlayer, PlacementAction action) {
                        return commitResult(jobWorld, jobPlayer, action).didApply();
                    }

                    @Override
                    public PlacementCommitResult commitResult(WorldServer jobWorld, EntityPlayerMP jobPlayer, PlacementAction action) {
                        BlockPos coordinate = action.getPos();
                        if (!jobWorld.isBlockLoaded(coordinate))
                            return PlacementCommitResult.SKIPPED_CHUNK_UNLOADED;

                        ItemStack tool = jobPlayer.getHeldItem(hand);
                        if (tool.isEmpty() || tool.getItem() != GadgetExchanger.this
                                || !toolIdentity.equals(JobContext.readJobUuid(tool))) {
                            return PlacementCommitResult.FAILED;
                        }

                        IBlockState state = blockState;
                        if (fakeWorld.getWorldType() != WorldType.DEBUG_ALL_BLOCK_STATES) {
                            try {
                                state = blockState.getActualState(fakeWorld, coordinate);
                            } catch (Exception ignored) {
                            }
                        }
                        return exchangeBlock(jobWorld, jobPlayer, coordinate, state, hand, tool);
                    }
                },
                () -> {
                    fakeWorld.reset();
                    GadgetUtils.clearCachedRemoteInventory();
                },
                () -> {
                    fakeWorld.reset();
                    GadgetUtils.clearCachedRemoteInventory();
                },
                null) {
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
                fakeWorld.setWorldAndState(world, blockState, coordinates);
            }
        };

        return GadgetJobManager.submit((EntityPlayerMP) player, hand, heldItem, job).isAccepted();
    }

    private PlacementCommitResult exchangeBlock(World world, EntityPlayer player, BlockPos pos, IBlockState setBlock,
                                                EnumHand hand, ItemStack tool) {
        // This is unlikely but good to be sure
        if( world.isOutsideBuildHeight(pos) )
            return PlacementCommitResult.SKIPPED_WORLD_CHANGED;

        IBlockState currentBlock = world.getBlockState(pos);
        ItemStack itemStack;
        boolean useConstructionPaste = false;
        //ItemStack itemStack = setBlock.getBlock().getPickBlock(setBlock, null, world, pos, player);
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
        if (InventoryManipulation.countItem(itemStack, player, world) < neededItems) {
            ItemStack constructionPaste = new ItemStack(ModItems.constructionPaste);
            if (InventoryManipulation.countPaste(player) < neededItems) {
                return PlacementCommitResult.SKIPPED_NO_MATERIAL;
            }
            itemStack = constructionPaste.copy();
            useConstructionPaste = true;
        }

        if (!player.isAllowEdit()) {
            return PlacementCommitResult.SKIPPED_WORLD_CHANGED;
        }
        if (!world.isBlockModifiable(player, pos)) {
            return PlacementCommitResult.SKIPPED_WORLD_CHANGED;
        }

        if (!GadgetGeneric.EmitEvent.breakBlock(world, pos, currentBlock, player)) {
            return PlacementCommitResult.SKIPPED_WORLD_CHANGED;
        }

        if (!this.canUse(tool, player))
            return PlacementCommitResult.FAILED;

        if (!GadgetExchanger.canPlaceBlockAt(world, pos, setBlock, currentBlock))
            return PlacementCommitResult.SKIPPED_WORLD_CHANGED;

        BlockSnapshot blockSnapshot = BlockSnapshot.getBlockSnapshot(world, pos);
        if (!GadgetGeneric.EmitEvent.placeBlock(player, blockSnapshot, player.getHorizontalFacing(), hand)) {
            return PlacementCommitResult.SKIPPED_WORLD_CHANGED;
        }

        boolean useItemSuccess;
        if (useConstructionPaste)
            useItemSuccess = InventoryManipulation.usePaste(player, 1);
        else
            useItemSuccess = InventoryManipulation.useItem(itemStack, player, neededItems, world);

        if (useItemSuccess) {
            // Only do something if the use actually happened... How was this logic overlooked? #432
            this.applyDamage(tool, player);

            if( !player.capabilities.isCreativeMode )
                currentBlock.getBlock().harvestBlock(world, player, pos, currentBlock, world.getTileEntity(pos), tool);

            world.spawnEntity(new BlockBuildEntity(world, pos, player, setBlock, 3, getToolActualBlock(tool), useConstructionPaste));
            return PlacementCommitResult.COMMITTED;
        }

        return PlacementCommitResult.FAILED;
    }

    /**
     * This may seem a bit strange at a glance. Basically when checking if a block can be placed
     * the game checks it against the current block. As the exchanger will not remove that
     * block we need to do it a slightly different way. The way we resolve this issue
     * is by removing the original block and setting it to air. We then do the
     * check and replace the block regardless.
     *
     * @param setBlock      the block we need to test against
     * @param originalBlock the block we need to put back on failure
     */
    private static boolean canPlaceBlockAt(World world, BlockPos pos, IBlockState setBlock, IBlockState originalBlock) {
        world.setBlockState(pos, Blocks.AIR.getDefaultState());
        boolean canPlace = setBlock.getBlock().canPlaceBlockAt(world, pos);
        world.setBlockState(pos, originalBlock);

        return canPlace;
    }

    public static ItemStack getGadget(EntityPlayer player) {
        ItemStack stack = GadgetGeneric.getGadget(player);
        if (!(stack.getItem() instanceof GadgetExchanger))
            return ItemStack.EMPTY;

        return stack;
    }

    @Override
    public int getMaxItemUseDuration(ItemStack stack) {
        return 20;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean hasEffect(ItemStack stack) {
        return false;
    }

}
