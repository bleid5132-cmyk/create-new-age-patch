package com.fissioncore.multiblock;

import com.fissioncore.block.ReactorBlock;
import com.fissioncore.block.ReactorCasingBlock;
import com.fissioncore.block.ReactorGlassBlock;
import com.fissioncore.block.ReactorHeatPortBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.antarcticgardens.cna.content.nuclear.reactor.fuelacceptor.ReactorFuelAcceptorBlock;
import com.fissioncore.block.FissionReactorRodBlock;
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Validates the Create: New Age style reactor: 4 wide x 4 deep x H high (3 <= H <= 64) around a 2 x 2 rod core.
 * <ul>
 *   <li>Floor (4x4): Reactor Casing or Reactor Heat Port.</li>
 *   <li>Walls (ring of 12 blocks on every inner level): Reactor Casing or Reactor Glass, plus exactly one Reactor
 *       Controller facing outward on one of the two middle blocks of a wall (both alignments are tested), and
 *       Reactor Heat Ports.</li>
 *   <li>Roof (4x4): Reactor Casing or Reactor Heat Port.</li>
 *   <li>Heat ports: at least 1 anywhere on the outer shell (floor, roof or any side wall).</li>
 *   <li>Fuel loader: at least 1 FissionCore Fuel Loader ({@code fissioncore:fuel_loader}) in the wall OPPOSITE the
 *       controller, at the controller's Y, on one of that wall's 2 middle blocks. A Create: New Age Reactor Fuel
 *       Acceptor is reported with its coordinates (replace it).</li>
 *   <li>Core (2 x (H-2) x 2): FissionCore reactor rods ({@code fissioncore:reactor_rod}, may be waterlogged), air,
 *       water or corium (tracked, never counted as a rod); at least 1 rod or corium block.</li>
 * </ul>
 */
public final class ReactorMultiblockValidator {
    /** Outer footprint 4 x 4 (2 x 2 rod columns inside). */
    public static final int WIDTH = 4;
    /** Rods per tier of the 2 x 2 core. */
    public static final int RODS_PER_TIER = 4;
    public static final int MIN_HEIGHT = 3;
    public static final int MAX_HEIGHT = 64;
    private static final String ERR = "fissioncore.multiblock.error.";

    private ReactorMultiblockValidator() {}

    public static final class ValidationResult {
        public final boolean valid;
        public final BlockPos min;
        public final BlockPos max;
        /** Create: New Age Reactor Rod positions in the central column (bottom to top). */
        public final List<BlockPos> fuelRods;
        public final List<BlockPos> heatPorts;
        /** FissionCore fuel loaders ({@code fissioncore:fuel_loader}) in the roof. */
        public final List<BlockPos> fuelAcceptors;
        public final Set<BlockPos> heatPortSet;
        /** Corium blocks (burnt rods) in the central column (bottom to top). */
        public final List<BlockPos> corium;
        private final String errorKey;
        private final Object[] errorArgs;

        private ValidationResult(boolean valid, BlockPos min, BlockPos max, List<BlockPos> fuelRods, List<BlockPos> heatPorts,
                                 List<BlockPos> fuelAcceptors, List<BlockPos> corium, String errorKey, Object[] errorArgs) {
            this.valid = valid;
            this.min = min;
            this.max = max;
            this.fuelRods = Collections.unmodifiableList(fuelRods);
            this.heatPorts = Collections.unmodifiableList(heatPorts);
            this.fuelAcceptors = Collections.unmodifiableList(fuelAcceptors);
            this.heatPortSet = new HashSet<>(heatPorts);
            this.corium = Collections.unmodifiableList(corium);
            this.errorKey = errorKey;
            this.errorArgs = errorArgs;
        }

        static ValidationResult fail(String key, Object... args) {
            return new ValidationResult(false, null, null, List.of(), List.of(), List.of(), List.of(), ERR + key, args);
        }

        public int height() {
            return min == null ? 0 : max.getY() - min.getY() + 1;
        }

        /** Human-readable error or a summary of the formed structure. */
        public Component message() {
            if (!valid) return Component.translatable(errorKey, errorArgs);
            return Component.translatable("fissioncore.multiblock.formed", height(), fuelRods.size(),
                    heatPorts.size(), fuelAcceptors.size());
        }
    }

    private static boolean isCap(BlockState s) {
        Block b = s.getBlock();
        return b instanceof ReactorCasingBlock || b instanceof ReactorHeatPortBlock || b instanceof ReactorFuelAcceptorBlock
                || b instanceof com.fissioncore.block.ReactorFuelLoaderBlock
                || b instanceof ReactorGlassBlock || b instanceof ReactorBlock;
    }

    /** FissionCore corium, Create: New Age {@code create_new_age:corium} and {@code create_new_age:solid_corium}. */
    public static boolean isCorium(BlockState s) {
        Block b = s.getBlock();
        return b instanceof com.fissioncore.block.CoriumBlock
                || b instanceof org.antarcticgardens.cna.content.nuclear.CoriumBlock
                || b instanceof org.antarcticgardens.cna.content.nuclear.SolidCoriumBlock;
    }

    /** Water (source or flowing) may fill the gaps of the rod column: the rods are submerged in primary water. */
    public static boolean isWater(BlockState s) {
        return s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock
                && s.getFluidState().is(net.minecraft.tags.FluidTags.WATER);
    }

    private static Object[] at(BlockPos p, Component found) {
        return new Object[]{p.getX(), p.getY(), p.getZ(), found};
    }

    public static ValidationResult validate(Level level, BlockPos controller, Direction facing) {
        // 4 wide wall: the controller sits on one of the 2 middle blocks, so the 2x2 core is either to its
        // right or to its left (seen from outside). Try both and keep the valid one, else the deeper failure.
        ValidationResult best = null;
        int bestProgress = -1;
        for (int shift = 0; shift >= -1; shift--) {
            int[] progress = new int[1];
            ValidationResult r = validateShift(level, controller, facing, shift, progress);
            if (r.valid) return r;
            if (progress[0] > bestProgress) {
                best = r;
                bestProgress = progress[0];
            }
        }
        return best;
    }

    private static ValidationResult validateShift(Level level, BlockPos controller, Direction facing, int shift, int[] progress) {
        Direction in = facing.getOpposite();
        Direction lat = facing.getClockWise();
        BlockPos c0 = controller.relative(in).relative(lat, shift);           // first interior column next to the wall
        BlockPos c1 = c0.relative(lat);
        BlockPos c2 = c0.relative(in);
        BlockPos c3 = c1.relative(in);
        int minX = Math.min(Math.min(c0.getX(), c1.getX()), Math.min(c2.getX(), c3.getX())) - 1;
        int minZ = Math.min(Math.min(c0.getZ(), c1.getZ()), Math.min(c2.getZ(), c3.getZ())) - 1;
        int maxX = minX + WIDTH - 1, maxZ = minZ + WIDTH - 1;
        // fuel loader: opposite wall, same Y as the controller, one of its 2 middle blocks
        BlockPos loaderA = c2.relative(in), loaderB = c3.relative(in);
        BlockPos center = controller.relative(in);
        if (!level.isLoaded(center)) return ValidationResult.fail("unloaded", center.getX(), center.getY(), center.getZ());
        BlockState cs = level.getBlockState(center);
        if (isCap(cs)) return ValidationResult.fail("no_cavity", at(center, cs.getBlock().getName()));

        int up = 0;
        while (true) {
            BlockPos p = center.above(up + 1);
            if (!level.isLoaded(p) || level.isOutsideBuildHeight(p)) return ValidationResult.fail("open", Component.translatable("fissioncore.direction.up"), MAX_HEIGHT);
            if (isCap(level.getBlockState(p))) break;
            if (++up > MAX_HEIGHT - 3) return ValidationResult.fail("open", Component.translatable("fissioncore.direction.up"), MAX_HEIGHT);
        }
        int down = 0;
        while (true) {
            BlockPos p = center.below(down + 1);
            if (!level.isLoaded(p) || level.isOutsideBuildHeight(p)) return ValidationResult.fail("open", Component.translatable("fissioncore.direction.down"), MAX_HEIGHT);
            if (isCap(level.getBlockState(p))) break;
            if (++down > MAX_HEIGHT - 3) return ValidationResult.fail("open", Component.translatable("fissioncore.direction.down"), MAX_HEIGHT);
        }
        int minY = center.getY() - down - 1, maxY = center.getY() + up + 1;
        int height = maxY - minY + 1;
        if (height > MAX_HEIGHT) return ValidationResult.fail("size", height, MAX_HEIGHT);

        List<BlockPos> rods = new ArrayList<>(), ports = new ArrayList<>(), acceptors = new ArrayList<>(), corium = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    m.set(x, y, z);
                    if (!level.isLoaded(m)) return ValidationResult.fail("unloaded", x, y, z);
                    BlockState s = level.getBlockState(m);
                    Block b = s.getBlock();
                    BlockPos p = m.immutable();
                    boolean interior = x > minX && x < maxX && z > minZ && z < maxZ;
                    if (y == minY) {
                        if (b instanceof ReactorHeatPortBlock) ports.add(p);
                        else if (!(b instanceof ReactorCasingBlock)) return ValidationResult.fail("floor", at(p, b.getName()));
                    } else if (y == maxY) {
                        if (b instanceof ReactorHeatPortBlock) ports.add(p);
                        else if (b instanceof com.fissioncore.block.ReactorFuelLoaderBlock) return ValidationResult.fail("loader_roof",
                                p.getX(), p.getY(), p.getZ(), loaderA.getX(), loaderA.getY(), loaderA.getZ(), loaderB.getX(), loaderB.getY(), loaderB.getZ());
                        else if (b instanceof ReactorFuelAcceptorBlock) return ValidationResult.fail("cna_acceptor", at(p, b.getName()));
                        else if (!(b instanceof ReactorCasingBlock)) return ValidationResult.fail("roof", at(p, b.getName()));
                    } else if (interior) {
                        if (b instanceof FissionReactorRodBlock) rods.add(p);
                        else if (b instanceof ReactorRodBlock) return ValidationResult.fail("cna_rod", at(p, b.getName()));
                        else if (isCorium(s)) corium.add(p);
                        else if (!s.isAir() && !isWater(s)) return ValidationResult.fail("interior", at(p, b.getName()));
                    } else if (b instanceof ReactorHeatPortBlock) {
                        ports.add(p); // side wall port: heat / steam leave sideways
                    } else if (b instanceof ReactorBlock) {
                        if (!p.equals(controller)) return ValidationResult.fail("second_controller", p.getX(), p.getY(), p.getZ());
                    } else if (b instanceof com.fissioncore.block.ReactorFuelLoaderBlock) {
                        if (!p.equals(loaderA) && !p.equals(loaderB)) return ValidationResult.fail("loader_position",
                                p.getX(), p.getY(), p.getZ(), loaderA.getX(), loaderA.getY(), loaderA.getZ(), loaderB.getX(), loaderB.getY(), loaderB.getZ());
                        acceptors.add(p);
                    } else if (b instanceof ReactorFuelAcceptorBlock) {
                        return ValidationResult.fail("cna_acceptor", at(p, b.getName()));
                    } else if (!(b instanceof ReactorCasingBlock) && !(b instanceof ReactorGlassBlock)) {
                        return ValidationResult.fail("wall", at(p, b.getName()));
                    }
                    progress[0]++;
                }
            }
        }
        int cx = minX + 1, cz = minZ + 1;
        if (ports.isEmpty()) return ValidationResult.fail("no_port");
        if (acceptors.isEmpty()) return ValidationResult.fail("no_acceptor", loaderA.getX(), loaderA.getY(), loaderA.getZ(),
                loaderB.getX(), loaderB.getY(), loaderB.getZ());
        if (rods.isEmpty() && corium.isEmpty()) return ValidationResult.fail("no_fuel");
        java.util.Comparator<BlockPos> order = java.util.Comparator.<BlockPos>comparingInt(p -> p.getY()).thenComparingInt(p -> p.getZ()).thenComparingInt(p -> p.getX());
        rods.sort(order);
        corium.sort(order);
        return new ValidationResult(true, new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ),
                rods, ports, acceptors, corium, null, new Object[0]);
    }
}
