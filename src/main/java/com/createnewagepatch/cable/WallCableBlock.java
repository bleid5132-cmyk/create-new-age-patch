package com.createnewagepatch.cable;

import com.createnewagepatch.pylon.PylonBaseBlock;
import com.createnewagepatch.pylon.PylonRegistry;
import com.createnewagepatch.pylon.PylonTransformerBlock;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.antarcticgardens.cna.content.electricity.connector.AbstractElectricalConnector;
import org.antarcticgardens.cna.content.electricity.connector.ElectricalConnectorBlock;

/**
 * Wall-routable Create: New Age cable block (Copper / Iron / Gold / Diamond tiers).
 * Occupies a full cell inside walls, connects directly to adjacent wall cables, Create: New Age
 * electrical connectors, Pylon Base, and Pylon Transformer.
 * Supports universal decorative block camouflage ("encased" true/false) with an invariant full-block hitbox.
 */
public class WallCableBlock extends Block implements EntityBlock, IWrenchable {
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty ENCASED = BooleanProperty.create("encased");

    private final WallCableTier tier;

    public WallCableBlock(WallCableTier tier, Properties properties) {
        super(properties);
        this.tier = tier;
        registerDefaultState(stateDefinition.any()
                .setValue(NORTH, false)
                .setValue(SOUTH, false)
                .setValue(EAST, false)
                .setValue(WEST, false)
                .setValue(UP, false)
                .setValue(DOWN, false)
                .setValue(ENCASED, false));
    }

    public WallCableTier getTier() {
        return tier;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN, ENCASED);
    }

    /** Full-block hitbox that never changes when encased toggles. */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    /** Full-block collision shape that never changes when encased toggles. */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    protected VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.block();
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return state.getValue(ENCASED);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return state.getValue(ENCASED) ? 0.2F : 1.0F;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.getValue(ENCASED);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return withConnections(defaultBlockState(), ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return state.setValue(propertyFor(dir), canConnectTo(level, neighborPos, neighborState));
    }

    public BlockState withConnections(BlockState base, BlockGetter level, BlockPos pos) {
        return base
                .setValue(NORTH, canConnectTo(level, pos.north(), level.getBlockState(pos.north())))
                .setValue(SOUTH, canConnectTo(level, pos.south(), level.getBlockState(pos.south())))
                .setValue(EAST, canConnectTo(level, pos.east(), level.getBlockState(pos.east())))
                .setValue(WEST, canConnectTo(level, pos.west(), level.getBlockState(pos.west())))
                .setValue(UP, canConnectTo(level, pos.above(), level.getBlockState(pos.above())))
                .setValue(DOWN, canConnectTo(level, pos.below(), level.getBlockState(pos.below())));
    }

    public static BooleanProperty propertyFor(Direction dir) {
        return switch (dir) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
    }

    /**
     * Connects directly on all 6 sides to:
     * - adjacent WallCableBlock
     * - Create: New Age ElectricalConnectorBlock / AbstractElectricalConnector
     * - PylonBaseBlock
     * - PylonTransformerBlock
     */
    public static boolean canConnectTo(BlockGetter level, BlockPos neighborPos, BlockState neighborState) {
        Block b = neighborState.getBlock();
        if (b instanceof WallCableBlock
                || b instanceof ElectricalConnectorBlock
                || b instanceof PylonBaseBlock
                || b instanceof PylonTransformerBlock) {
            return true;
        }
        return level.getBlockEntity(neighborPos) instanceof AbstractElectricalConnector;
    }

    public static boolean isValidFacade(Block block, Level level, BlockPos pos) {
        if (block instanceof WallCableBlock || block instanceof EntityBlock) {
            return false;
        }
        BlockState def = block.defaultBlockState();
        if (def.isAir()) return false;
        return Block.isShapeFullBlock(def.getCollisionShape(level, pos));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(ENCASED)) {
            if (GogglesItem.isWearingGoggles(player)) {
                highlightIfClient(level, pos, player);
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (stack.getItem() instanceof BlockItem blockItem) {
            Block facadeBlock = blockItem.getBlock();
            if (isValidFacade(facadeBlock, level, pos)) {
                BlockPlaceContext placeCtx = new BlockPlaceContext(level, player, hand, stack, hit);
                BlockState facadeState = facadeBlock.getStateForPlacement(placeCtx);
                if (facadeState == null) {
                    facadeState = facadeBlock.defaultBlockState();
                }
                if (!level.isClientSide && level.getBlockEntity(pos) instanceof WallCableBlockEntity be) {
                    be.setFacadeState(facadeState);
                    level.setBlock(pos, state.setValue(ENCASED, true), Block.UPDATE_ALL);
                    if (!player.isCreative()) {
                        stack.shrink(1);
                    }
                    SoundType sound = facadeState.getSoundType(level, pos, player);
                    level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS,
                            (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Backup client trigger for the 4 s goggles highlight (the RightClickBlock listener also triggers it; re-triggering only refreshes the timer). */
    private static void highlightIfClient(Level level, BlockPos pos, Player player) {
        if (level.isClientSide) {
            CableClientHooks.hiddenCableHighlight.highlight(level, pos, player);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(ENCASED) && GogglesItem.isWearingGoggles(player)) {
            highlightIfClient(level, pos, player);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    /**
     * Breaking an encased cable removes only the decorative mask, drops the mask block,
     * and reveals the cable underneath. Breaking an uncased cable removes and drops the cable itself.
     */
    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean willHarvest, FluidState fluid) {
        if (state.getValue(ENCASED)) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof WallCableBlockEntity be) {
                BlockState facade = be.getFacadeState();
                be.setFacadeState(null);
                level.setBlock(pos, state.setValue(ENCASED, false), Block.UPDATE_ALL);
                if (facade != null) {
                    level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(facade));
                    if (!player.isCreative()) {
                        Block.popResource(level, pos, new ItemStack(facade.getBlock()));
                    }
                }
            }
            return false;
        }
        return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (!state.getValue(ENCASED)) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WallCableBlockEntity be) {
            BlockState facade = be.getFacadeState();
            be.setFacadeState(null);
            level.setBlock(pos, state.setValue(ENCASED, false), Block.UPDATE_ALL);
            Player player = context.getPlayer();
            if (facade != null && (player == null || !player.isCreative())) {
                ItemStack drop = new ItemStack(facade.getBlock());
                if (player == null || !player.getInventory().add(drop)) {
                    Block.popResource(level, pos, drop);
                }
            }
            IWrenchable.playRemoveSound(level, pos);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (!level.isClientSide && state.getValue(ENCASED) && level.getBlockEntity(pos) instanceof WallCableBlockEntity be) {
                BlockState facade = be.getFacadeState();
                if (facade != null) {
                    Block.popResource(level, pos, new ItemStack(facade.getBlock()));
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.createnewagepatch.wall_cable.rate", tier.getBaseConductivity())
                .withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.createnewagepatch.wall_cable.desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.createnewagepatch.wall_cable.goggles")
                .withStyle(ChatFormatting.DARK_AQUA));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WallCableBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != PylonRegistry.WALL_CABLE_BE.get()) return null;
        return (lvl, pos, st, be) -> ((WallCableBlockEntity) be).serverTick();
    }
}
