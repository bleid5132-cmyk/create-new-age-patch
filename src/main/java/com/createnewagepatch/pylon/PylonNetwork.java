package com.createnewagepatch.pylon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Tower / HV-network topology helpers shared by the pylon blocks. */
public final class PylonNetwork {
    private PylonNetwork() {}

    public static final double MAX_WIRE_LENGTH = 35.0;
    public static final int MAX_TOWER_HEIGHT = 256;
    public static final int MAX_HOPS = 64;
    public static final int MAX_TOWERS = 1024;
    public static final int MAX_LINES_PER_TOP = 8;

    private static long topologyVersion;
    /** Re-entrancy guard: while a pylon network is pushing energy out, no pylon accepts energy (prevents ping-pong loops). */
    static boolean distributing;

    public static void bump() {
        topologyVersion++;
    }

    public static long version() {
        return topologyVersion;
    }

    public static boolean isPylon(BlockState state) {
        Block b = state.getBlock();
        return b instanceof PylonBaseBlock || b instanceof PylonSectionBlock || b instanceof PylonTopBlock;
    }

    /** Walks up through a continuous stack of sections and returns the top, or null. */
    @Nullable
    public static BlockPos findTopAbove(Level level, BlockPos base) {
        BlockPos.MutableBlockPos p = base.mutable();
        for (int i = 0; i < MAX_TOWER_HEIGHT; i++) {
            p.move(0, 1, 0);
            if (!level.isLoaded(p)) return null;
            Block b = level.getBlockState(p).getBlock();
            if (b instanceof PylonTopBlock) return p.immutable();
            if (!(b instanceof PylonSectionBlock)) return null;
        }
        return null;
    }

    /** Walks down through a continuous stack of sections and returns the base, or null. */
    @Nullable
    public static BlockPos findBaseBelow(Level level, BlockPos top) {
        BlockPos.MutableBlockPos p = top.mutable();
        for (int i = 0; i < MAX_TOWER_HEIGHT; i++) {
            p.move(0, -1, 0);
            if (!level.isLoaded(p)) return null;
            Block b = level.getBlockState(p).getBlock();
            if (b instanceof PylonBaseBlock) return p.immutable();
            if (!(b instanceof PylonSectionBlock)) return null;
        }
        return null;
    }

    public static int countSectionsAbove(Level level, BlockPos base) {
        int n = 0;
        BlockPos.MutableBlockPos p = base.mutable();
        for (int i = 0; i < MAX_TOWER_HEIGHT; i++) {
            p.move(0, 1, 0);
            if (!level.isLoaded(p) || !(level.getBlockState(p).getBlock() instanceof PylonSectionBlock)) break;
            n++;
        }
        return n;
    }

    public static int countSectionsBelow(Level level, BlockPos top) {
        int n = 0;
        BlockPos.MutableBlockPos p = top.mutable();
        for (int i = 0; i < MAX_TOWER_HEIGHT; i++) {
            p.move(0, -1, 0);
            if (!level.isLoaded(p) || !(level.getBlockState(p).getBlock() instanceof PylonSectionBlock)) break;
            n++;
        }
        return n;
    }

    @Nullable
    public static PylonBaseBlockEntity baseOf(Level level, BlockPos top) {
        BlockPos b = findBaseBelow(level, top);
        return b != null && level.getBlockEntity(b) instanceof PylonBaseBlockEntity base ? base : null;
    }

    /**
     * Base that a pylon block belongs to: the base itself, the base below a top, or the base below a section.
     * Returns null if the tower is broken (gap) or has no base.
     */
    @Nullable
    public static PylonBaseBlockEntity resolveBase(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        Block b = level.getBlockState(pos).getBlock();
        if (b instanceof PylonBaseBlock) {
            return level.getBlockEntity(pos) instanceof PylonBaseBlockEntity base ? base : null;
        }
        if (b instanceof PylonTopBlock) return baseOf(level, pos);
        if (b instanceof PylonSectionBlock) {
            BlockPos.MutableBlockPos p = pos.mutable();
            for (int i = 0; i < MAX_TOWER_HEIGHT; i++) {
                p.move(0, -1, 0);
                if (!level.isLoaded(p)) return null;
                Block bb = level.getBlockState(p).getBlock();
                if (bb instanceof PylonBaseBlock) {
                    return level.getBlockEntity(p) instanceof PylonBaseBlockEntity base ? base : null;
                }
                if (!(bb instanceof PylonSectionBlock)) return null;
            }
        }
        return null;
    }

    /** Breadth-first walk over the HV lines (loaded towers only, up to MAX_HOPS hops away). */
    public static List<PylonTopBlockEntity> collectTops(Level level, PylonTopBlockEntity start) {
        List<PylonTopBlockEntity> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<PylonTopBlockEntity> queue = new ArrayDeque<>();
        ArrayDeque<Integer> depth = new ArrayDeque<>();
        seen.add(start.getBlockPos());
        queue.add(start);
        depth.add(0);
        while (!queue.isEmpty() && out.size() < MAX_TOWERS) {
            PylonTopBlockEntity t = queue.poll();
            int d = depth.poll();
            out.add(t);
            if (d >= MAX_HOPS) continue;
            for (BlockPos remote : t.getConnections()) {
                if (!seen.add(remote) || !level.isLoaded(remote)) continue;
                if (level.getBlockEntity(remote) instanceof PylonTopBlockEntity rt && rt.isConnectedTo(t.getBlockPos())) {
                    queue.add(rt);
                    depth.add(d + 1);
                }
            }
        }
        return out;
    }
}
