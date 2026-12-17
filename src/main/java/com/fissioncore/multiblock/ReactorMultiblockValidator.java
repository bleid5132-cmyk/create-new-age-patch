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
 * Validates the simple Create: New Age style reactor: 3 wide x 3 deep x H high (3 <= H <= 64).
 * <ul>
 *   <li>Floor (3x3): Reactor Casing or Reactor Heat Port, at least 1 Heat Port.</li>
 *   <li>Walls (ring of 8 blocks on every inner level): Reactor Casing or Reactor Glass, plus exactly one Reactor
 *       Controller facing outward.</li>
 *   <li>Roof (3x3): Reactor Casing or Create: New Age Reactor Fuel Acceptor, at least 1 Fuel Acceptor.</li>
 *   <li>Central column (1 x (H-2) x 1): FissionCore reactor rods ({@code fissioncore:reactor_rod}), air or corium (a burnt rod: FissionCore or
 *       Create: New Age corium / solid corium — tracked, never counted as a rod), at least 1 rod or corium tier.</li>
 * </ul>
 * The central column starts directly behind the controller; the scan walks up and down it to find roof and floor.
 */
public final class ReactorMultiblockValidator {
    public static final int WIDTH = 3;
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
                || b instanceof ReactorGlassBlock || b instanceof ReactorBlock;
    }

    /** FissionCore corium, Create: New Age {@code create_new_age:corium} and {@code create_new_age:solid_corium}. */
    public static boolean isCorium(BlockState s) {
        Block b = s.getBlock();
        return b instanceof com.fissioncore.block.CoriumBlock
                || b instanceof org.antarcticgardens.cna.content.nuclear.CoriumBlock
                || b instanceof org.antarcticgardens.cna.content.nuclear.SolidCoriumBlock;
    }

    private static Object[] at(BlockPos p, Component found) {
        return new Object[]{p.getX(), p.getY(), p.getZ(), found};
    }

    public static ValidationResult validate(Level level, BlockPos controller, Direction facing) {
        BlockPos center = controller.relative(facing.getOpposite());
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
        int cx = center.getX(), cz = center.getZ();

        List<BlockPos> rods = new ArrayList<>(), ports = new ArrayList<>(), acceptors = new ArrayList<>(), corium = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    m.set(cx + dx, y, cz + dz);
                    if (!level.isLoaded(m)) return ValidationResult.fail("unloaded", m.getX(), m.getY(), m.getZ());
                    BlockState s = level.getBlockState(m);
                    Block b = s.getBlock();
                    BlockPos p = m.immutable();
                    if (y == minY) {
                        if (b instanceof ReactorHeatPortBlock) ports.add(p);
                        else if (!(b instanceof ReactorCasingBlock)) return ValidationResult.fail("floor", at(p, b.getName()));
                    } else if (y == maxY) {
                        if (b instanceof ReactorFuelAcceptorBlock) acceptors.add(p);
                        else if (!(b instanceof ReactorCasingBlock)) return ValidationResult.fail("roof", at(p, b.getName()));
                    } else if (dx == 0 && dz == 0) {
                        if (b instanceof FissionReactorRodBlock) rods.add(p);
                        else if (b instanceof ReactorRodBlock) return ValidationResult.fail("cna_rod", at(p, b.getName()));
                        else if (isCorium(s)) corium.add(p);
                        else if (!s.isAir()) return ValidationResult.fail("interior", at(p, b.getName()));
                    } else if (b instanceof ReactorBlock) {
                        if (!p.equals(controller)) return ValidationResult.fail("second_controller", p.getX(), p.getY(), p.getZ());
                    } else if (!(b instanceof ReactorCasingBlock) && !(b instanceof ReactorGlassBlock)) {
                        return ValidationResult.fail("wall", at(p, b.getName()));
                    }
                }
            }
        }
        if (ports.isEmpty()) return ValidationResult.fail("no_port", cx, minY, cz);
        if (acceptors.isEmpty()) return ValidationResult.fail("no_acceptor", cx, maxY, cz);
        if (rods.isEmpty() && corium.isEmpty()) return ValidationResult.fail("no_fuel");
        return new ValidationResult(true, new BlockPos(cx - 1, minY, cz - 1), new BlockPos(cx + 1, maxY, cz + 1),
                rods, ports, acceptors, corium, null, new Object[0]);
    }
}
