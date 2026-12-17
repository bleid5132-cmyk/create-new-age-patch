package com.fissioncore.multiblock;

import com.fissioncore.block.HeatPipeBlock;
import com.fissioncore.block.ReactorGlassBlock;
import com.fissioncore.block.SteamGeneratorBlock;
import com.fissioncore.block.SteamGeneratorCasingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Multiblock steam generator (two-loop PWR heat exchanger): 3 wide x 3 deep x H high, 3 <= H <= 12.
 * <ul>
 *   <li>Floor and roof (3x3): Steam Generator Casing.</li>
 *   <li>Walls (ring of 8 blocks on every inner level): Steam Generator Casing or Reactor Glass, plus exactly one
 *       Steam Generator (the controller) facing outward.</li>
 *   <li>Central column (1 x (H-2) x 1): air, water or heat pipes (heat exchanger tubes; pipes and water add efficiency).</li>
 * </ul>
 */
public final class SteamGeneratorMultiblock {
    private static final String ERR = "fissioncore.steam_generator.error.";

    private SteamGeneratorMultiblock() {}

    public static final class Result {
        public final boolean valid;
        public final BlockPos min, max;
        public final List<BlockPos> casings;
        public final int pipes, water;
        private final String errorKey;
        private final Object[] errorArgs;

        private Result(boolean valid, BlockPos min, BlockPos max, List<BlockPos> casings, int pipes, int water, String key, Object[] args) {
            this.valid = valid;
            this.min = min;
            this.max = max;
            this.casings = casings;
            this.pipes = pipes;
            this.water = water;
            this.errorKey = key;
            this.errorArgs = args;
        }

        static Result fail(String key, Object... args) {
            return new Result(false, null, null, List.of(), 0, 0, ERR + key, args);
        }

        public int height() {
            return min == null ? 0 : max.getY() - min.getY() + 1;
        }

        /** Tube levels (H - 2). */
        public int levels() {
            return Math.max(0, height() - 2);
        }

        public Component message() {
            if (!valid) return Component.translatable(errorKey, errorArgs);
            return Component.translatable("fissioncore.steam_generator.formed", height(), pipes, water);
        }
    }

    private static boolean isCap(BlockState s) {
        return s.getBlock() instanceof SteamGeneratorCasingBlock;
    }

    private static boolean isInterior(BlockState s) {
        return s.isAir() || s.getBlock() instanceof HeatPipeBlock || ReactorMultiblockValidator.isWater(s);
    }

    private static Object[] at(BlockPos p, Component found) {
        return new Object[]{p.getX(), p.getY(), p.getZ(), found};
    }

    public static Result validate(Level level, BlockPos controller, Direction facing) {
        int maxH = ReactorPhysics.SG_MAX_HEIGHT;
        BlockPos center = controller.relative(facing.getOpposite());
        if (!level.isLoaded(center)) return Result.fail("unloaded");
        BlockState cs = level.getBlockState(center);
        if (!isInterior(cs)) return Result.fail("interior", at(center, cs.getBlock().getName()));
        int up = 0;
        while (true) {
            BlockPos p = center.above(up + 1);
            if (!level.isLoaded(p) || level.isOutsideBuildHeight(p)) return Result.fail("no_roof", center.getX(), center.getY() + up + 1, center.getZ());
            BlockState s = level.getBlockState(p);
            if (isCap(s)) break;
            if (!isInterior(s)) return Result.fail("interior", at(p, s.getBlock().getName()));
            if (++up > maxH - 3) return Result.fail("size", maxH);
        }
        int down = 0;
        while (true) {
            BlockPos p = center.below(down + 1);
            if (!level.isLoaded(p) || level.isOutsideBuildHeight(p)) return Result.fail("no_floor", center.getX(), center.getY() - down - 1, center.getZ());
            BlockState s = level.getBlockState(p);
            if (isCap(s)) break;
            if (!isInterior(s)) return Result.fail("interior", at(p, s.getBlock().getName()));
            if (++down > maxH - 3) return Result.fail("size", maxH);
        }
        int minY = center.getY() - down - 1, maxY = center.getY() + up + 1;
        if (maxY - minY + 1 > maxH) return Result.fail("size", maxH);
        int cx = center.getX(), cz = center.getZ();
        List<BlockPos> casings = new ArrayList<>();
        int pipes = 0, water = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    m.set(cx + dx, y, cz + dz);
                    if (!level.isLoaded(m)) return Result.fail("unloaded");
                    BlockState s = level.getBlockState(m);
                    Block b = s.getBlock();
                    BlockPos p = m.immutable();
                    if (y == minY || y == maxY) {
                        if (b instanceof SteamGeneratorCasingBlock) casings.add(p);
                        else return Result.fail(y == minY ? "floor" : "roof", at(p, b.getName()));
                    } else if (dx == 0 && dz == 0) {
                        if (b instanceof HeatPipeBlock) pipes++;
                        else if (ReactorMultiblockValidator.isWater(s)) water++;
                    } else if (b instanceof SteamGeneratorBlock) {
                        if (!p.equals(controller)) return Result.fail("second_controller", p.getX(), p.getY(), p.getZ());
                    } else if (b instanceof SteamGeneratorCasingBlock) {
                        casings.add(p);
                    } else if (!(b instanceof ReactorGlassBlock)) {
                        return Result.fail("wall", at(p, b.getName()));
                    }
                }
            }
        }
        return new Result(true, new BlockPos(cx - 1, minY, cz - 1), new BlockPos(cx + 1, maxY, cz + 1), List.copyOf(casings),
                pipes, water, null, new Object[0]);
    }
}
