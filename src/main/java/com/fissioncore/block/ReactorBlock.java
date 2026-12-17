package com.fissioncore.block;

import com.fissioncore.blockentity.ReactorBlockEntity;
import com.fissioncore.registry.ModBlockEntities;
import com.fissioncore.item.ControlRodItem;
import com.simibubi.create.content.equipment.wrench.WrenchItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Reactor Controller of the 3x3xH reactor: one block in a side wall, control console facing OUTWARD (the central
 * column is scanned behind it). Connected textures with the casing on every side, console always on its FACING side.
 * <ul>
 *   <li>Right-click (empty hand, sneaking or not, or any item): opens the controller GUI (fuel slot, gauges,
 *       START/STOP, SCRAM, auto-SCRAM, control rods).</li>
 *   <li>Create Wrench (not sneaking): toggle auto-SCRAM; sneak + wrench dismantles.</li>
 *   <li>Control Rod item: insert +10 % / sneak: withdraw -10 %. Redstone 0-15 = minimum insertion.</li>
 * </ul>
 */
public class ReactorBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public ReactorBlock(Properties properties) {
        super(properties);
        registerDefaultState(ConnectedTextures.disconnected(stateDefinition.any())
                .setValue(FACING, Direction.NORTH).setValue(ACTIVE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
        ConnectedTextures.addProperties(builder);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState state = defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
        return ConnectedTextures.connectAll(state, ctx.getLevel(), ctx.getClickedPos(), ConnectedTextures::isShell);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        return ConnectedTextures.update(state, direction, neighborState, ConnectedTextures::isShell);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.WATER_BUCKET)) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReactorBlockEntity reactor) pourCoolant(reactor, stack, player, hand);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.getItem() instanceof WrenchItem && !player.isShiftKeyDown()) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReactorBlockEntity reactor) reactor.toggleAutoScram(player);
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        // The control rod item keeps its own quick +-10 % action; anything else (or an empty hand) opens the GUI.
        if (stack.getItem() instanceof ControlRodItem) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof ReactorBlockEntity reactor) {
            openGui(sp, reactor);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Water bucket into the primary coolant tank (+1000 mB, empty bucket back in survival). */
    public static void pourCoolant(ReactorBlockEntity reactor, ItemStack stack, Player player, InteractionHand hand) {
        if (com.fissioncore.multiblock.ReactorPhysics.COOLANT_CAPACITY - reactor.getCoolantMb() < 1000) { // a bucket is all or nothing
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("fissioncore.message.coolant_full",
                    reactor.getCoolantMb()).withStyle(net.minecraft.ChatFormatting.GOLD), true);
            return;
        }
        reactor.fillCoolant(1000);
        if (!player.getAbilities().instabuild) player.setItemInHand(hand, new ItemStack(net.minecraft.world.item.Items.BUCKET));
        reactor.getLevel().playSound(null, reactor.getBlockPos(), net.minecraft.sounds.SoundEvents.BUCKET_EMPTY,
                net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("fissioncore.message.coolant_added",
                reactor.getCoolantMb(), com.fissioncore.multiblock.ReactorPhysics.COOLANT_CAPACITY)
                .withStyle(net.minecraft.ChatFormatting.AQUA), true);
    }

    /** Opens the controller GUI; an invalid structure is also explained in chat with coordinates. */
    public static void openGui(ServerPlayer player, ReactorBlockEntity reactor) {
        var result = reactor.revalidate();
        if (result != null && !result.valid) reactor.reportTo(player);
        BlockPos pos = reactor.getBlockPos();
        player.openMenu(reactor, buf -> buf.writeBlockPos(pos));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ReactorBlockEntity reactor ? reactor.getComparatorLevel() : 0;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ReactorBlockEntity reactor) {
            reactor.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(ACTIVE) && random.nextInt(4) == 0) {
            Direction f = state.getValue(FACING);
            double x = pos.getX() + 0.5 + f.getStepX() * 0.55 + (random.nextDouble() - 0.5) * 0.4;
            double y = pos.getY() + 0.5 + random.nextDouble() * 0.4;
            double z = pos.getZ() + 0.5 + f.getStepZ() * 0.55 + (random.nextDouble() - 0.5) * 0.4;
            level.addParticle(ParticleTypes.GLOW, x, y, z, 0, 0.01, 0);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ReactorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ModBlockEntities.REACTOR.get()) return null;
        return (l, p, s, be) -> ((ReactorBlockEntity) be).serverTick();
    }
}
