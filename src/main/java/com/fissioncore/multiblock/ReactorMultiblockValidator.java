package com.fissioncore.multiblock;

import com.fissioncore.block.GraphiteModeratorBlock;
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
import org.antarcticgardens.cna.content.nuclear.reactor.rod.ReactorRodBlock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates the rectangular reactor multiblock around a controller.
 *
 * <p>Rules (width X 3..5, depth Z 3..5, height Y 3..7, outer dimensions):
 * <ul>
 *   <li>12 frame edges + 8 corners: Reactor Casing only.</li>
 *   <li>Floor and roof (non-edge): Reactor Casing, Reactor Heat Port or Create: New Age Reactor Fuel Acceptor.</li>
 *   <li>Side walls (non-edge): Reactor Casing, Reactor Glass, Reactor Heat Port, Create: New Age Reactor Fuel Acceptor
 *       or the single Reactor Controller.</li>
 *   <li>Interior: Create: New Age Reactor Rods ({@code create_new_age:reactor_rod}), Graphite Moderator blocks or air;
 *       at least one Reactor Rod.</li>
 * </ul>
 * The scan starts at the cell directly behind the controller (opposite of its FACING) and walks along the three axes
 * until it hits hull blocks, which gives the bounding box. Then every block of the box is checked.
 */
public final class ReactorMultiblockValidator {
    public static final int MIN_SIZE = 3;
    public static final int MAX_WIDTH = 5;
    public static final int MAX_HEIGHT = 7;
    private static final String ERR = "fissioncore.multiblock.error.";

    private ReactorMultiblockValidator() {}

    public static final class ValidationResult {
        public final boolean valid;
        public final BlockPos min;
        public final BlockPos max;
        /** Create: New Age Reactor Rod positions inside the cavity. */
        public final List<BlockPos> fuelRods;
        public final List<BlockPos> heatPorts;
        /** Create: New Age Reactor Fuel Acceptors built into the hull. */
        public final List<BlockPos> fuelAcceptors;
        /** Heat multiplier per rod position. */
        public final Map<BlockPos, Double> rodFactorMap;
        public final List<BlockPos> moderators;
        /** Sum over all fuel rods of the number of horizontally adjacent graphite moderator blocks. */
        public final int moderatorLinks;
        /** Per-rod heat multipliers (1 + 0.10 per adjacent moderator), sorted best first. */
        public final List<Double> rodFactors;
        public final Set<BlockPos> fuelRodSet;
        public final Set<BlockPos> heatPortSet;
        private final String errorKey;
        private final Object[] errorArgs;

        private ValidationResult(boolean valid, BlockPos min, BlockPos max, List<BlockPos> fuelRods, List<BlockPos> heatPorts,
                                 List<BlockPos> fuelAcceptors, List<BlockPos> moderators, int moderatorLinks,
                                 Map<BlockPos, Double> rodFactorMap, String errorKey, Object[] errorArgs) {
            this.valid = valid;
            this.min = min;
            this.max = max;
            this.fuelRods = Collections.unmodifiableList(fuelRods);
            this.heatPorts = Collections.unmodifiableList(heatPorts);
            this.fuelAcceptors = Collections.unmodifiableList(fuelAcceptors);
            this.rodFactorMap = Collections.unmodifiableMap(rodFactorMap);
            this.moderators = Collections.unmodifiableList(moderators);
            this.moderatorLinks = moderatorLinks;
            List<Double> sorted = new ArrayList<>(rodFactorMap.values());
            sorted.sort(Collections.reverseOrder());
            this.rodFactors = Collections.unmodifiableList(sorted);
            this.fuelRodSet = new HashSet<>(fuelRods);
            this.heatPortSet = new HashSet<>(heatPorts);
            this.errorKey = errorKey;
            this.errorArgs = errorArgs;
        }

        static ValidationResult fail(String key, Object... args) {
            return new ValidationResult(false, null, null, List.of(), List.of(), List.of(), List.of(), 0, Map.of(), ERR + key, args);
        }

        public int width() { return min == null ? 0 : max.getX() - min.getX() + 1; }

        public int height() { return min == null ? 0 : max.getY() - min.getY() + 1; }

        public int depth() { return min == null ? 0 : max.getZ() - min.getZ() + 1; }

        /** Human-readable error (red) or a summary of the formed structure (green). */
        public Component message() {
            if (!valid) return Component.translatable(errorKey, errorArgs);
            return Component.translatable("fissioncore.multiblock.formed", width(), height(), depth(),
                    fuelRods.size(), moderators.size(), moderatorLinks, heatPorts.size(), fuelAcceptors.size());
        }

        public double factor(BlockPos rod) {
            return rodFactorMap.getOrDefault(rod, 1.0);
        }

        /** Sum of the best {@code count} rod multipliers. */
        public double moderatedRodSum(int count) {
            double sum = 0;
            for (int i = 0; i < Math.min(count, rodFactors.size()); i++) sum += rodFactors.get(i);
            return sum;
        }
    }

    public static boolean isHull(BlockState state) {
        Block b = state.getBlock();
        return b instanceof ReactorCasingBlock || b instanceof ReactorGlassBlock
                || b instanceof ReactorHeatPortBlock || b instanceof ReactorBlock;
    }

    private static Object[] xyz(BlockPos p) {
        return new Object[]{p.getX(), p.getY(), p.getZ()};
    }

    private static Object[] at(Component what, BlockPos p) {
        return new Object[]{p.getX(), p.getY(), p.getZ(), what};
    }

    /** Distance from {@code start} to the first hull block along {@code dir}; -1 = none within limit, -2 = unloaded. */
    private static int findHull(Level level, BlockPos start, Direction dir, int limit) {
        for (int i = 1; i <= limit; i++) {
            BlockPos p = start.relative(dir, i);
            if (!level.isLoaded(p)) return -2;
            if (isHull(level.getBlockState(p))) return i;
        }
        return -1;
    }

    public static ValidationResult validate(Level level, BlockPos controller, Direction facing) {
        Direction in = facing.getOpposite();
        BlockPos start = controller.relative(in);
        if (!level.isLoaded(start)) return ValidationResult.fail("unloaded", xyz(start));
        if (isHull(level.getBlockState(start))) return ValidationResult.fail("no_cavity", xyz(start));

        Direction side = in.getClockWise();
        int[] dist = new int[5];
        Direction[] dirs = {in, side, side.getOpposite(), Direction.UP, Direction.DOWN};
        int[] limits = {MAX_WIDTH, MAX_WIDTH, MAX_WIDTH, MAX_HEIGHT, MAX_HEIGHT};
        for (int i = 0; i < 5; i++) {
            dist[i] = findHull(level, start, dirs[i], limits[i]);
            if (dist[i] == -2) return ValidationResult.fail("unloaded", xyz(start.relative(dirs[i], limits[i])));
            if (dist[i] < 0) {
                return ValidationResult.fail("open", Component.translatable("fissioncore.direction." + dirs[i].getName()),
                        start.getX(), start.getY(), start.getZ(), limits[i]);
            }
        }
        BlockPos c1 = controller.relative(side, dist[1]).above(dist[3]);
        BlockPos c2 = start.relative(in, dist[0]).relative(side.getOpposite(), dist[2]).below(dist[4]);
        BlockPos min = new BlockPos(Math.min(c1.getX(), c2.getX()), Math.min(c1.getY(), c2.getY()), Math.min(c1.getZ(), c2.getZ()));
        BlockPos max = new BlockPos(Math.max(c1.getX(), c2.getX()), Math.max(c1.getY(), c2.getY()), Math.max(c1.getZ(), c2.getZ()));
        int w = max.getX() - min.getX() + 1, h = max.getY() - min.getY() + 1, d = max.getZ() - min.getZ() + 1;
        if (w < MIN_SIZE || w > MAX_WIDTH || d < MIN_SIZE || d > MAX_WIDTH || h < MIN_SIZE || h > MAX_HEIGHT) {
            return ValidationResult.fail("size", w, h, d);
        }

        List<BlockPos> rods = new ArrayList<>();
        List<BlockPos> ports = new ArrayList<>();
        List<BlockPos> acceptors = new ArrayList<>();
        List<BlockPos> mods = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int y = min.getY(); y <= max.getY(); y++) {
            for (int x = min.getX(); x <= max.getX(); x++) {
                for (int z = min.getZ(); z <= max.getZ(); z++) {
                    m.set(x, y, z);
                    if (!level.isLoaded(m)) return ValidationResult.fail("unloaded", xyz(m));
                    BlockState s = level.getBlockState(m);
                    Block b = s.getBlock();
                    boolean bx = x == min.getX() || x == max.getX();
                    boolean by = y == min.getY() || y == max.getY();
                    boolean bz = z == min.getZ() || z == max.getZ();
                    int boundary = (bx ? 1 : 0) + (by ? 1 : 0) + (bz ? 1 : 0);
                    BlockPos p = m.immutable();
                    if (boundary == 0) {
                        if (b instanceof ReactorRodBlock) rods.add(p);
                        else if (b instanceof GraphiteModeratorBlock) mods.add(p);
                        else if (!s.isAir()) return ValidationResult.fail("interior", at(b.getName(), p));
                    } else if (boundary >= 2) {
                        if (!(b instanceof ReactorCasingBlock)) return ValidationResult.fail("edge", at(b.getName(), p));
                    } else if (by) {
                        if (b instanceof ReactorHeatPortBlock) ports.add(p);
                        else if (b instanceof ReactorFuelAcceptorBlock) acceptors.add(p);
                        else if (!(b instanceof ReactorCasingBlock)) {
                            return ValidationResult.fail(y == min.getY() ? "floor" : "roof", at(b.getName(), p));
                        }
                    } else {
                        if (b instanceof ReactorHeatPortBlock) ports.add(p);
                        else if (b instanceof ReactorFuelAcceptorBlock) acceptors.add(p);
                        else if (b instanceof ReactorBlock) {
                            if (!p.equals(controller)) return ValidationResult.fail("second_controller", xyz(p));
                        } else if (!(b instanceof ReactorCasingBlock) && !(b instanceof ReactorGlassBlock)) {
                            return ValidationResult.fail("wall", at(b.getName(), p));
                        }
                    }
                }
            }
        }
        if (rods.isEmpty()) return ValidationResult.fail("no_fuel");

        Set<BlockPos> modSet = new HashSet<>(mods);
        int links = 0;
        Map<BlockPos, Double> factors = new HashMap<>();
        for (BlockPos rod : rods) {
            int n = 0;
            for (Direction dir : Direction.Plane.HORIZONTAL) if (modSet.contains(rod.relative(dir))) n++;
            links += n;
            factors.put(rod, ReactorPhysics.rodFactor(n));
        }
        return new ValidationResult(true, min, max, rods, ports, acceptors, mods, links, factors, null, new Object[0]);
    }
}
