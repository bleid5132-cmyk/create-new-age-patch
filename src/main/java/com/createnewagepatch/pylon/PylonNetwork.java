package com.createnewagepatch.pylon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Tower / power-line network topology helpers shared by pylon bases, sections, forks, tops, and connectors. */
public final class PylonNetwork {
    private PylonNetwork() {}

    public static final double MAX_WIRE_LENGTH = 35.0;
    public static final int MAX_TOWER_HEIGHT = 256;
    public static final int MAX_TOWER_BLOCKS = 512;
    public static final int MAX_HOPS = 64;
    public static final int MAX_TOWERS = 1024;
    public static final int MAX_LINES_PER_TOP = 8;
    public static final int MAX_CABLE_BLOCKS = 2048;

    private static long topologyVersion;
    /** Re-entrancy guard: while a pylon network is pushing energy out, no node accepts energy (prevents ping-pong loops). */
    static boolean distributing;

    public static void bump() {
        topologyVersion++;
    }

    public static long version() {
        return topologyVersion;
    }

    /** Any structural block of a pylon tower (base, section, fork, top). */
    public static boolean isPylon(BlockState state) {
        Block b = state.getBlock();
        return b instanceof PylonBaseBlock
                || b instanceof PylonSectionBlock
                || b instanceof PylonForkBlock
                || b instanceof PylonTopBlock;
    }

    /** True for any block that participates in power-line network balancing directly (towers + connectors). */
    public static boolean isHvBlock(BlockState state) {
        return isPylon(state)
                || state.getBlock() instanceof HvConnectorBlock
                || state.getBlock() instanceof PylonTransformerBlock
                || state.getBlock() instanceof UndergroundCableBlock;
    }

    /** Connected structural summary of a single pylon tower (supports forked multi-top towers and fork wire endpoints). */
    public record TowerInfo(
            List<BlockPos> bases,
            List<BlockPos> tops,
            List<BlockPos> forks,
            int minY,
            int maxY,
            int blockCount
    ) {
        public int height() {
            return blockCount == 0 ? 0 : (maxY - minY + 1);
        }
    }

    /** Returns true if a fork at {@code forkPos} (with state {@code forkState}) has a wing reaching {@code target}. */
    private static boolean forkWingReaches(BlockPos forkPos, BlockState forkState, BlockPos target) {
        if (!(forkState.getBlock() instanceof PylonForkBlock)) return false;
        Direction facing = forkState.getValue(PylonForkBlock.FACING);
        Direction left = facing.getCounterClockWise();
        Direction right = facing.getClockWise();
        return target.equals(forkPos.relative(left))
                || target.equals(forkPos.relative(right))
                || target.equals(forkPos.above().relative(left))
                || target.equals(forkPos.above().relative(right));
    }

    private static boolean canAttachToForkWing(BlockState state) {
        Block b = state.getBlock();
        return b instanceof PylonSectionBlock || b instanceof PylonForkBlock || b instanceof PylonTopBlock;
    }

    /**
     * Flood-fills a single pylon tower's structural blocks (base, sections, forks, tops) symmetrically.
     * Supports straight stacks as well as forked towers branching into 2, 3, or more tops.
     */
    public static TowerInfo inspectTower(Level level, BlockPos start) {
        List<BlockPos> bases = new ArrayList<>();
        List<BlockPos> tops = new ArrayList<>();
        List<BlockPos> forks = new ArrayList<>();
        if (!level.isLoaded(start)) return new TowerInfo(bases, tops, forks, start.getY(), start.getY(), 0);
        BlockState startState = level.getBlockState(start);
        if (!isPylon(startState)) return new TowerInfo(bases, tops, forks, start.getY(), start.getY(), 0);

        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start.immutable());
        queue.add(start.immutable());

        int minY = start.getY();
        int maxY = start.getY();
        int count = 0;

        while (!queue.isEmpty() && count < MAX_TOWER_BLOCKS) {
            BlockPos cur = queue.poll();
            if (!level.isLoaded(cur)) continue;
            BlockState state = level.getBlockState(cur);
            if (!isPylon(state)) continue;
            count++;
            if (cur.getY() < minY) minY = cur.getY();
            if (cur.getY() > maxY) maxY = cur.getY();
            Block b = state.getBlock();
            if (b instanceof PylonBaseBlock) bases.add(cur);
            else if (b instanceof PylonTopBlock) tops.add(cur);
            else if (b instanceof PylonForkBlock) forks.add(cur);

            // Vertical connections: up (unless top) and down (unless base)
            if (!(b instanceof PylonTopBlock)) {
                BlockPos up = cur.above();
                if (seen.add(up) && level.isLoaded(up)) {
                    BlockState us = level.getBlockState(up);
                    if (isPylon(us) && !(us.getBlock() instanceof PylonBaseBlock)) queue.add(up);
                }
            }
            if (!(b instanceof PylonBaseBlock)) {
                BlockPos down = cur.below();
                if (seen.add(down) && level.isLoaded(down)) {
                    BlockState ds = level.getBlockState(down);
                    if (isPylon(ds) && !(ds.getBlock() instanceof PylonTopBlock)) queue.add(down);
                }
            }

            // Outward from a fork's two lateral wings (left/right and up+left/up+right)
            if (b instanceof PylonForkBlock) {
                Direction facing = state.getValue(PylonForkBlock.FACING);
                Direction left = facing.getCounterClockWise();
                Direction right = facing.getClockWise();
                BlockPos[] wings = {
                        cur.relative(left),
                        cur.relative(right),
                        cur.above().relative(left),
                        cur.above().relative(right)
                };
                for (BlockPos w : wings) {
                    if (seen.add(w) && level.isLoaded(w) && canAttachToForkWing(level.getBlockState(w))) {
                        queue.add(w);
                    }
                }
            }

            // Symmetric inward check: if cur is a section/fork/top resting on a fork's wing
            if (canAttachToForkWing(state)) {
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos side = cur.relative(d);
                    if (!seen.contains(side) && level.isLoaded(side) && forkWingReaches(side, level.getBlockState(side), cur)) {
                        seen.add(side);
                        queue.add(side);
                    }
                    BlockPos downSide = cur.below().relative(d);
                    if (!seen.contains(downSide) && level.isLoaded(downSide) && forkWingReaches(downSide, level.getBlockState(downSide), cur)) {
                        seen.add(downSide);
                        queue.add(downSide);
                    }
                }
            }
        }
        return new TowerInfo(bases, tops, forks, minY, maxY, count);
    }

    /** Returns any top connected to the tower containing {@code pos}, or null. */
    @Nullable
    public static BlockPos findTopAbove(Level level, BlockPos base) {
        TowerInfo info = inspectTower(level, base);
        return info.tops().isEmpty() ? null : info.tops().get(0);
    }

    /** Returns the primary base connected to the tower containing {@code pos}, or null. */
    @Nullable
    public static BlockPos findBaseBelow(Level level, BlockPos top) {
        TowerInfo info = inspectTower(level, top);
        return info.bases().isEmpty() ? null : info.bases().get(0);
    }

    @Nullable
    public static PylonBaseBlockEntity baseOf(Level level, BlockPos top) {
        BlockPos b = findBaseBelow(level, top);
        return b != null && level.getBlockEntity(b) instanceof PylonBaseBlockEntity base ? base : null;
    }

    /** Base that any pylon structural block belongs to, or null if disconnected. */
    @Nullable
    public static PylonBaseBlockEntity resolveBase(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        Block b = level.getBlockState(pos).getBlock();
        if (b instanceof PylonBaseBlock) {
            return level.getBlockEntity(pos) instanceof PylonBaseBlockEntity base ? base : null;
        }
        if (isPylon(level.getBlockState(pos))) {
            return baseOf(level, pos);
        }
        return null;
    }

    /** Summary of all reachable energy nodes and endpoints in a connected power-line network. */
    public record NetworkSnapshot(
            List<BlockPos> nodePositions,
            int endpointCount
    ) {}

    /**
     * Unified BFS over the power-line network starting from one or more seed endpoints (pylon tops, forks, and/or
     * connectors) and optional seed tower bases. Traverses:
     * - Wires between any {@link IHvEndpoint}s (pylon_top, pylon_fork, hv_connector in any combination)
     * - Forked/multi-top towers (all tops, forks, and bases sharing a tower structure)
     * - Connectors mounted directly on a pylon base (or any pylon block of a tower)
     */
    /** Unified BFS seeded directly from an {@link UndergroundCableBlock} position. */
    public static NetworkSnapshot collectNetworkFromCable(Level level, BlockPos seedCable) {
        return collectNetworkInternal(level, List.of(), null, seedCable);
    }

    public static NetworkSnapshot collectNetwork(Level level, List<BlockPos> seedEndpoints, @Nullable BlockPos seedBase) {
        return collectNetworkInternal(level, seedEndpoints, seedBase, null);
    }

    private static NetworkSnapshot collectNetworkInternal(
            Level level, List<BlockPos> seedEndpoints, @Nullable BlockPos seedBase, @Nullable BlockPos seedCable) {
        List<BlockPos> nodes = new ArrayList<>();
        Set<BlockPos> seenNodes = new HashSet<>();
        Set<BlockPos> seenEndpoints = new HashSet<>();
        Set<BlockPos> visitedBases = new HashSet<>();
        Set<BlockPos> visitedCables = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        ArrayDeque<Integer> depth = new ArrayDeque<>();

        if (seedBase != null) {
            enqueueBaseTower(level, seedBase, 0, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
        }
        if (seedCable != null) {
            floodUndergroundCables(level, seedCable, 0, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
        }
        for (BlockPos ep : seedEndpoints) {
            if (seenEndpoints.add(ep)) {
                queue.add(ep);
                depth.add(0);
            }
        }

        int endpointsVisited = 0;
        while (!queue.isEmpty() && endpointsVisited < MAX_TOWERS) {
            BlockPos epPos = queue.poll();
            int d = depth.poll();
            if (!level.isLoaded(epPos)) continue;
            if (!(level.getBlockEntity(epPos) instanceof IHvEndpoint ep)) continue;
            endpointsVisited++;

            if (ep instanceof HvConnectorBlockEntity conn) {
                if (seenNodes.add(epPos)) nodes.add(epPos);
                // If mounted on a pylon block (e.g. pylon_base), transformer, or underground cable, link into it too
                BlockPos attached = conn.getAttachedPos();
                if (level.isLoaded(attached)) {
                    BlockState as = level.getBlockState(attached);
                    if (isPylon(as)) {
                        PylonBaseBlockEntity base = resolveBase(level, attached);
                        if (base != null) {
                            enqueueBaseTower(level, base.getBlockPos(), d, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
                        }
                    } else if (as.getBlock() instanceof PylonTransformerBlock) {
                        if (seenEndpoints.add(attached)) {
                            queue.add(attached);
                            depth.add(d);
                        }
                    } else if (as.getBlock() instanceof UndergroundCableBlock) {
                        floodUndergroundCables(level, attached, d, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
                    }
                }
                // Also link to any adjacent underground cable on all 6 faces
                for (Direction dir : Direction.values()) {
                    BlockPos np = epPos.relative(dir);
                    if (level.isLoaded(np) && level.getBlockState(np).getBlock() instanceof UndergroundCableBlock) {
                        floodUndergroundCables(level, np, d, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
                    }
                }
            } else if (ep instanceof PylonTransformerBlockEntity) {
                if (seenNodes.add(epPos)) nodes.add(epPos);
                // Link to any adjacent pylon tower, mounted connector, underground cable, or neighbouring transformer
                for (Direction dir : Direction.values()) {
                    BlockPos np = epPos.relative(dir);
                    if (!level.isLoaded(np)) continue;
                    BlockState ns = level.getBlockState(np);
                    if (isPylon(ns)) {
                        PylonBaseBlockEntity base = resolveBase(level, np);
                        if (base != null) {
                            enqueueBaseTower(level, base.getBlockPos(), d, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
                        }
                    } else if (level.getBlockEntity(np) instanceof HvConnectorBlockEntity conn && conn.getAttachedPos().equals(epPos)) {
                        if (seenEndpoints.add(np)) {
                            queue.add(np);
                            depth.add(d);
                        }
                    } else if (ns.getBlock() instanceof PylonTransformerBlock) {
                        if (seenEndpoints.add(np)) {
                            queue.add(np);
                            depth.add(d);
                        }
                    } else if (ns.getBlock() instanceof UndergroundCableBlock) {
                        floodUndergroundCables(level, np, d, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
                    }
                }
            } else if (ep instanceof PylonTopBlockEntity || ep instanceof PylonForkBlockEntity) {
                TowerInfo tower = inspectTower(level, epPos);
                for (BlockPos bp : tower.bases()) {
                    enqueueBaseTower(level, bp, d, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
                }
                // Also traverse all sibling tops and forks on the same tower
                for (BlockPos siblingTop : tower.tops()) {
                    if (seenEndpoints.add(siblingTop)) {
                        queue.add(siblingTop);
                        depth.add(d);
                    }
                }
                for (BlockPos siblingFork : tower.forks()) {
                    if (seenEndpoints.add(siblingFork)) {
                        queue.add(siblingFork);
                        depth.add(d);
                    }
                }
            }

            if (d >= MAX_HOPS) continue;
            for (BlockPos remote : ep.getConnections()) {
                if (!level.isLoaded(remote)) continue;
                if (level.getBlockEntity(remote) instanceof IHvEndpoint rep && rep.isConnectedTo(epPos)) {
                    if (seenEndpoints.add(remote)) {
                        queue.add(remote);
                        depth.add(d + 1);
                    }
                }
            }
        }
        return new NetworkSnapshot(nodes, endpointsVisited);
    }

    /**
     * Pure live per-tick flow check: true iff ANY energy node in {@code nodePositions} moved real FE on the
     * current server tick. Zero timers or hysteresis.
     */
    public static boolean isNetworkFlowing(Level level, List<BlockPos> nodePositions, long currentGameTime) {
        for (BlockPos np : nodePositions) {
            if (!level.isLoaded(np)) continue;
            if (level.getBlockEntity(np) instanceof IHvEnergyNode node && node.flowedThisTick(currentGameTime)) {
                return true;
            }
        }
        return false;
    }


    private static final byte[] EMPTY_DIRS = new byte[0];

    /**
     * Computes the live flow direction ({@code +1} = {@code epPos -> remote}, {@code -1} = {@code remote -> epPos})
     * for every wire attached to {@code epPos} using 0-1 multi-source BFS over the connected endpoint graph:
     * <ul>
     *   <li>When external sources are actively feeding the grid, flow radiates outward from all active sources
     *       and naturally branches at forks/pylons toward every active consumer.</li>
     *   <li>When sources are idle and buffers are draining into consumers, flow points directly toward the
     *       nearest active consumer(s).</li>
     *   <li>Ties break by proximity to active consumers, then buffered energy gradient.</li>
     * </ul>
     */
    public static byte[] computeFlowDirections(Level level, BlockPos epPos, List<BlockPos> connections, long currentGameTime) {
        int count = connections.size();
        if (count == 0) return EMPTY_DIRS;

        // 1) Collect all reachable endpoints with wire edges (weight 1) and local/tower edges (weight 0).
        Map<BlockPos, List<BlockPos>> wireAdj = new HashMap<>();
        Map<BlockPos, List<BlockPos>> localAdj = new HashMap<>();
        Set<BlockPos> activeSources = new HashSet<>();
        Set<BlockPos> activeConsumers = new HashSet<>();
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        visited.add(epPos);
        q.add(epPos);

        while (!q.isEmpty() && visited.size() < MAX_TOWERS) {
            BlockPos cur = q.poll();
            if (!level.isLoaded(cur)) continue;
            if (!(level.getBlockEntity(cur) instanceof IHvEndpoint ep)) continue;

            List<BlockPos> wList = wireAdj.computeIfAbsent(cur, k -> new ArrayList<>());
            List<BlockPos> lList = localAdj.computeIfAbsent(cur, k -> new ArrayList<>());

            if (ep instanceof HvConnectorBlockEntity conn) {
                if (conn.isSupplyingThisTick(currentGameTime)) activeSources.add(cur);
                BlockPos attached = conn.getAttachedPos();
                if (level.isLoaded(attached)) {
                    BlockState as = level.getBlockState(attached);
                    if (isPylon(as)) {
                        linkTowerEndpoints(level, cur, attached, lList, visited, q);
                    } else if (as.getBlock() instanceof PylonTransformerBlock) {
                        addLocalLink(cur, attached, lList, localAdj, visited, q);
                    } else if (as.getBlock() instanceof UndergroundCableBlock) {
                        linkCableEndpoints(level, cur, attached, lList, localAdj, visited, q);
                    }
                }
                for (Direction d : Direction.values()) {
                    BlockPos np = cur.relative(d);
                    if (level.isLoaded(np) && level.getBlockState(np).getBlock() instanceof UndergroundCableBlock) {
                        linkCableEndpoints(level, cur, np, lList, localAdj, visited, q);
                    }
                }
            } else if (ep instanceof PylonTransformerBlockEntity tr) {
                if (tr.isConsumingThisTick(currentGameTime)) activeConsumers.add(cur);
                for (Direction d : Direction.values()) {
                    BlockPos np = cur.relative(d);
                    if (!level.isLoaded(np)) continue;
                    BlockState ns = level.getBlockState(np);
                    if (isPylon(ns)) {
                        linkTowerEndpoints(level, cur, np, lList, visited, q);
                    } else if (level.getBlockEntity(np) instanceof HvConnectorBlockEntity conn && conn.getAttachedPos().equals(cur)) {
                        addLocalLink(cur, np, lList, localAdj, visited, q);
                    } else if (ns.getBlock() instanceof PylonTransformerBlock) {
                        addLocalLink(cur, np, lList, localAdj, visited, q);
                    } else if (ns.getBlock() instanceof UndergroundCableBlock) {
                        linkCableEndpoints(level, cur, np, lList, localAdj, visited, q);
                    }
                }
            } else if (ep instanceof PylonTopBlockEntity || ep instanceof PylonForkBlockEntity) {
                TowerInfo tower = inspectTower(level, cur);
                for (BlockPos sibling : tower.tops()) {
                    if (!sibling.equals(cur)) addLocalLink(cur, sibling, lList, localAdj, visited, q);
                }
                for (BlockPos sibling : tower.forks()) {
                    if (!sibling.equals(cur)) addLocalLink(cur, sibling, lList, localAdj, visited, q);
                }
                for (BlockPos bp : tower.bases()) {
                    if (!level.isLoaded(bp)) continue;
                    for (Direction d : Direction.values()) {
                        BlockPos np = bp.relative(d);
                        if (!level.isLoaded(np)) continue;
                        if (level.getBlockEntity(np) instanceof HvConnectorBlockEntity conn && conn.getAttachedPos().equals(bp)) {
                            addLocalLink(cur, np, lList, localAdj, visited, q);
                        } else if (level.getBlockState(np).getBlock() instanceof PylonTransformerBlock) {
                            addLocalLink(cur, np, lList, localAdj, visited, q);
                        } else if (level.getBlockState(np).getBlock() instanceof UndergroundCableBlock) {
                            linkCableEndpoints(level, cur, np, lList, localAdj, visited, q);
                        }
                    }
                }
            }

            for (BlockPos remote : ep.getConnections()) {
                if (!level.isLoaded(remote)) continue;
                if (level.getBlockEntity(remote) instanceof IHvEndpoint rep && rep.isConnectedTo(cur)) {
                    wList.add(remote);
                    if (visited.add(remote)) q.add(remote);
                }
            }
        }

        // 2) 0-1 multi-source BFS from active sources and from active consumers
        Map<BlockPos, Integer> dSource = activeSources.isEmpty() ? Map.of() : zeroOneBfs(activeSources, wireAdj, localAdj);
        Map<BlockPos, Integer> dConsumer = activeConsumers.isEmpty() ? Map.of() : zeroOneBfs(activeConsumers, wireAdj, localAdj);

        int myDs = dSource.getOrDefault(epPos, Integer.MAX_VALUE);
        int myDc = dConsumer.getOrDefault(epPos, Integer.MAX_VALUE);
        int myEnergy = endpointEnergy(level, epPos);

        byte[] dirs = new byte[count];
        for (int i = 0; i < count; i++) {
            BlockPos remote = connections.get(i);
            int rDs = dSource.getOrDefault(remote, Integer.MAX_VALUE);
            int rDc = dConsumer.getOrDefault(remote, Integer.MAX_VALUE);

            if (myDs != rDs && (myDs != Integer.MAX_VALUE || rDs != Integer.MAX_VALUE)) {
                dirs[i] = (byte) (myDs < rDs ? 1 : -1);
            } else if (myDc != rDc && (myDc != Integer.MAX_VALUE || rDc != Integer.MAX_VALUE)) {
                dirs[i] = (byte) (rDc < myDc ? 1 : -1);
            } else {
                int rEnergy = endpointEnergy(level, remote);
                if (myEnergy != rEnergy) {
                    dirs[i] = (byte) (myEnergy > rEnergy ? 1 : -1);
                } else {
                    dirs[i] = (byte) (epPos.asLong() < remote.asLong() ? 1 : -1);
                }
            }
        }
        return dirs;
    }

    private static void addLocalLink(
            BlockPos from, BlockPos to, List<BlockPos> fromList,
            Map<BlockPos, List<BlockPos>> localAdj, Set<BlockPos> visited, ArrayDeque<BlockPos> q) {
        if (!fromList.contains(to)) fromList.add(to);
        List<BlockPos> back = localAdj.computeIfAbsent(to, k -> new ArrayList<>());
        if (!back.contains(from)) back.add(from);
        if (visited.add(to)) q.add(to);
    }

    private static void linkTowerEndpoints(
            Level level, BlockPos from, BlockPos pylonBlock,
            List<BlockPos> fromList, Set<BlockPos> visited, ArrayDeque<BlockPos> q) {
        TowerInfo tower = inspectTower(level, pylonBlock);
        for (BlockPos tp : tower.tops()) {
            if (!tp.equals(from)) {
                if (!fromList.contains(tp)) fromList.add(tp);
                if (visited.add(tp)) q.add(tp);
            }
        }
        for (BlockPos fp : tower.forks()) {
            if (!fp.equals(from)) {
                if (!fromList.contains(fp)) fromList.add(fp);
                if (visited.add(fp)) q.add(fp);
            }
        }
    }

    private static Map<BlockPos, Integer> zeroOneBfs(
            Set<BlockPos> seeds,
            Map<BlockPos, List<BlockPos>> wireAdj,
            Map<BlockPos, List<BlockPos>> localAdj) {
        Map<BlockPos, Integer> dist = new HashMap<>();
        ArrayDeque<BlockPos> dq = new ArrayDeque<>();
        for (BlockPos s : seeds) {
            dist.put(s, 0);
            dq.addFirst(s);
        }
        while (!dq.isEmpty()) {
            BlockPos cur = dq.pollFirst();
            int cd = dist.get(cur);
            List<BlockPos> locals = localAdj.get(cur);
            if (locals != null) {
                for (BlockPos nxt : locals) {
                    if (cd < dist.getOrDefault(nxt, Integer.MAX_VALUE)) {
                        dist.put(nxt, cd);
                        dq.addFirst(nxt);
                    }
                }
            }
            List<BlockPos> wires = wireAdj.get(cur);
            if (wires != null) {
                int nd = cd + 1;
                for (BlockPos nxt : wires) {
                    if (nd < dist.getOrDefault(nxt, Integer.MAX_VALUE)) {
                        dist.put(nxt, nd);
                        dq.addLast(nxt);
                    }
                }
            }
        }
        return dist;
    }

    private static int endpointEnergy(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return 0;
        var be = level.getBlockEntity(pos);
        if (be instanceof IHvEnergyNode node) return node.getBufferedEnergy();
        if (be instanceof PylonTopBlockEntity || be instanceof PylonForkBlockEntity) {
            PylonBaseBlockEntity base = baseOf(level, pos);
            return base != null ? base.getBufferedEnergy() : 0;
        }
        return 0;
    }

    private static void enqueueBaseTower(
            Level level, BlockPos basePos, int d,
            List<BlockPos> nodes, Set<BlockPos> seenNodes, Set<BlockPos> seenEndpoints,
            Set<BlockPos> visitedBases, Set<BlockPos> visitedCables,
            ArrayDeque<BlockPos> queue, ArrayDeque<Integer> depth) {
        if (!visitedBases.add(basePos)) return;
        if (seenNodes.add(basePos)) nodes.add(basePos);
        if (!level.isLoaded(basePos)) return;

        // Enqueue all tops and forks belonging to this tower (handles single-top and forked multi-top towers)
        TowerInfo tower = inspectTower(level, basePos);
        for (BlockPos bp : tower.bases()) {
            if (seenNodes.add(bp)) nodes.add(bp);
        }
        for (BlockPos tp : tower.tops()) {
            if (seenEndpoints.add(tp)) {
                queue.add(tp);
                depth.add(d);
            }
        }
        for (BlockPos fp : tower.forks()) {
            if (seenEndpoints.add(fp)) {
                queue.add(fp);
                depth.add(d);
            }
        }

        // Enqueue any connectors, transformers, or underground cables adjacent to this base
        for (Direction dir : Direction.values()) {
            BlockPos np = basePos.relative(dir);
            if (!level.isLoaded(np)) continue;
            BlockState ns = level.getBlockState(np);
            if (level.getBlockEntity(np) instanceof HvConnectorBlockEntity conn && conn.getAttachedPos().equals(basePos)) {
                if (seenEndpoints.add(np)) {
                    queue.add(np);
                    depth.add(d);
                }
            } else if (ns.getBlock() instanceof PylonTransformerBlock) {
                if (seenEndpoints.add(np)) {
                    queue.add(np);
                    depth.add(d);
                }
            } else if (ns.getBlock() instanceof UndergroundCableBlock) {
                floodUndergroundCables(level, np, d, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
            }
        }
    }

    /** Flood-fills contiguous underground cable blocks and links them directly to any touching tower, connector, or transformer. */
    private static void floodUndergroundCables(
            Level level, BlockPos startCable, int d,
            List<BlockPos> nodes, Set<BlockPos> seenNodes, Set<BlockPos> seenEndpoints,
            Set<BlockPos> visitedBases, Set<BlockPos> visitedCables,
            ArrayDeque<BlockPos> queue, ArrayDeque<Integer> depth) {
        if (!visitedCables.add(startCable)) return;
        ArrayDeque<BlockPos> cq = new ArrayDeque<>();
        cq.add(startCable);
        int count = 0;
        while (!cq.isEmpty() && count < MAX_CABLE_BLOCKS) {
            BlockPos cur = cq.poll();
            if (!level.isLoaded(cur)) continue;
            if (!(level.getBlockState(cur).getBlock() instanceof UndergroundCableBlock)) continue;
            count++;
            if (seenNodes.add(cur)) nodes.add(cur);

            for (Direction dir : Direction.values()) {
                BlockPos np = cur.relative(dir);
                if (!level.isLoaded(np)) continue;
                BlockState ns = level.getBlockState(np);
                Block b = ns.getBlock();
                if (b instanceof UndergroundCableBlock) {
                    if (visitedCables.add(np)) cq.add(np);
                } else if (isPylon(ns)) {
                    PylonBaseBlockEntity base = resolveBase(level, np);
                    if (base != null) {
                        enqueueBaseTower(level, base.getBlockPos(), d, nodes, seenNodes, seenEndpoints, visitedBases, visitedCables, queue, depth);
                    }
                } else if (b instanceof HvConnectorBlock || b instanceof PylonTransformerBlock) {
                    if (seenEndpoints.add(np)) {
                        queue.add(np);
                        depth.add(d);
                    }
                }
            }
        }
    }

    /** Links an endpoint {@code from} across a contiguous underground cable run to all endpoints touching that cable run. */
    private static void linkCableEndpoints(
            Level level, BlockPos from, BlockPos startCable,
            List<BlockPos> fromList, Map<BlockPos, List<BlockPos>> localAdj,
            Set<BlockPos> visited, ArrayDeque<BlockPos> q) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> cq = new ArrayDeque<>();
        seen.add(startCable);
        cq.add(startCable);
        int count = 0;
        while (!cq.isEmpty() && count < MAX_CABLE_BLOCKS) {
            BlockPos cur = cq.poll();
            if (!level.isLoaded(cur)) continue;
            if (!(level.getBlockState(cur).getBlock() instanceof UndergroundCableBlock)) continue;
            count++;
            for (Direction dir : Direction.values()) {
                BlockPos np = cur.relative(dir);
                if (!level.isLoaded(np)) continue;
                BlockState ns = level.getBlockState(np);
                Block b = ns.getBlock();
                if (b instanceof UndergroundCableBlock) {
                    if (seen.add(np)) cq.add(np);
                } else if (isPylon(ns)) {
                    linkTowerEndpoints(level, from, np, fromList, visited, q);
                } else if (b instanceof HvConnectorBlock || b instanceof PylonTransformerBlock) {
                    if (!np.equals(from)) addLocalLink(from, np, fromList, localAdj, visited, q);
                }
            }
        }
    }
}
