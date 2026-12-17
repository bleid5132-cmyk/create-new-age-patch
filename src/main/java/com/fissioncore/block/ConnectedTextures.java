package com.fissioncore.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Connected textures (seamless merging) shared by reactor casing, controller, reinforced glass and water radiator.
 * Each block stores one boolean per side: true when the neighbour on that side belongs to the same connected family.
 * The multipart blockstates render a seamless base tile on every block and add the heavy frame strips / corner caps
 * of a face only on edges whose neighbour is NOT connected, so a wall of these blocks reads as one monolithic surface
 * with a frame only around its outer perimeter.
 */
public final class ConnectedTextures {
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final Map<Direction, BooleanProperty> PROPERTY = new EnumMap<>(Direction.class);

    static {
        PROPERTY.put(Direction.NORTH, NORTH);
        PROPERTY.put(Direction.SOUTH, SOUTH);
        PROPERTY.put(Direction.EAST, EAST);
        PROPERTY.put(Direction.WEST, WEST);
        PROPERTY.put(Direction.UP, UP);
        PROPERTY.put(Direction.DOWN, DOWN);
    }

    private ConnectedTextures() {}

    public static void addProperties(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN);
    }

    public static BlockState disconnected(BlockState state) {
        for (BooleanProperty p : PROPERTY.values()) state = state.setValue(p, false);
        return state;
    }

    /** Computes all 6 connections from the world (placement). */
    public static BlockState connectAll(BlockState state, BlockGetter level, BlockPos pos, Predicate<BlockState> connects) {
        for (Direction d : Direction.values()) {
            state = state.setValue(PROPERTY.get(d), connects.test(level.getBlockState(pos.relative(d))));
        }
        return state;
    }

    /** Updates one connection (updateShape). */
    public static BlockState update(BlockState state, Direction dir, BlockState neighbor, Predicate<BlockState> connects) {
        return state.setValue(PROPERTY.get(dir), connects.test(neighbor));
    }

    /** Casing and controller form one armored shell. */
    public static boolean isShell(BlockState s) {
        return s.getBlock() instanceof ReactorCasingBlock || s.getBlock() instanceof ReactorBlock
                || s.getBlock() instanceof ReactorGlassBlock; // the shell hands its frame over to the glass
    }
}
