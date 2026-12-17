package com.createnewagepatch.pylon;

import com.createnewagepatch.CreateNewAgePatch;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.common.world.chunk.TicketHelper;
import net.neoforged.neoforge.common.world.chunk.TicketSet;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Persistent per-dimension chunk force-loader for underground power-line cables and overhead wire spans.
 * <p>
 * Stores all active cable positions and canonicalized overhead wire spans in {@link SavedData} NBT,
 * maintains reference-counted ticking chunk tickets via NeoForge's {@link TicketController}, and
 * automatically restores every forced chunk across server restarts.
 */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID)
public class PowerLineChunkLoader extends SavedData {
    public static final String DATA_NAME = "createnewagepatch_chunk_loader";
    /** Fixed canonical ticket owner position per ServerLevel so ref-counted tickets never duplicate. */
    private static final BlockPos TICKET_OWNER = BlockPos.ZERO;

    public static final TicketController TICKET_CONTROLLER = new TicketController(
            ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "power_line_chunks"),
            PowerLineChunkLoader::validateTickets);

    private static final SavedData.Factory<PowerLineChunkLoader> FACTORY =
            new SavedData.Factory<>(PowerLineChunkLoader::new, PowerLineChunkLoader::load);

    private record WireSpan(long a, long b) {
        static WireSpan of(BlockPos p1, BlockPos p2) {
            long l1 = p1.asLong();
            long l2 = p2.asLong();
            return l1 <= l2 ? new WireSpan(l1, l2) : new WireSpan(l2, l1);
        }
    }

    private final Set<Long> cables = new HashSet<>();
    private final Set<WireSpan> spans = new HashSet<>();
    /** Reference count per ChunkPos.toLong() derived from {@link #cables} and {@link #spans}. */
    private final Map<Long, Integer> chunkRefs = new HashMap<>();

    public PowerLineChunkLoader() {}

    public static void registerTicketControllers(RegisterTicketControllersEvent event) {
        event.register(TICKET_CONTROLLER);
    }

    public static PowerLineChunkLoader get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public static void registerCable(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl)) return;
        get(sl).addCable(sl, pos);
    }

    public static void unregisterCable(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl)) return;
        get(sl).removeCable(sl, pos);
    }

    public static void registerWireSpan(Level level, BlockPos a, BlockPos b) {
        if (!(level instanceof ServerLevel sl) || a.equals(b)) return;
        get(sl).addSpan(sl, a, b);
    }

    public static void unregisterWireSpan(Level level, BlockPos a, BlockPos b) {
        if (!(level instanceof ServerLevel sl) || a.equals(b)) return;
        get(sl).removeSpan(sl, a, b);
    }

    public static int getForcedChunkCount(Level level) {
        if (!(level instanceof ServerLevel sl)) return 0;
        return get(sl).chunkRefs.size();
    }

    // ---------------------------------------------------------------- mutations

    private void addCable(ServerLevel level, BlockPos pos) {
        long key = pos.asLong();
        if (!cables.add(key)) return;
        incChunk(level, ChunkPos.asLong(pos));
        setDirty();
    }

    private void removeCable(ServerLevel level, BlockPos pos) {
        long key = pos.asLong();
        if (!cables.remove(key)) return;
        decChunk(level, ChunkPos.asLong(pos));
        setDirty();
    }

    private void addSpan(ServerLevel level, BlockPos a, BlockPos b) {
        WireSpan span = WireSpan.of(a, b);
        if (!spans.add(span)) return;
        for (long chunkLong : collectSpanChunks(a, b)) {
            incChunk(level, chunkLong);
        }
        setDirty();
    }

    private void removeSpan(ServerLevel level, BlockPos a, BlockPos b) {
        WireSpan span = WireSpan.of(a, b);
        if (!spans.remove(span)) return;
        for (long chunkLong : collectSpanChunks(a, b)) {
            decChunk(level, chunkLong);
        }
        setDirty();
    }

    private void incChunk(ServerLevel level, long chunkLong) {
        int prev = chunkRefs.getOrDefault(chunkLong, 0);
        chunkRefs.put(chunkLong, prev + 1);
        if (prev == 0) {
            ChunkPos cp = new ChunkPos(chunkLong);
            TICKET_CONTROLLER.forceChunk(level, TICKET_OWNER, cp.x, cp.z, true, true);
        }
    }

    private void decChunk(ServerLevel level, long chunkLong) {
        int prev = chunkRefs.getOrDefault(chunkLong, 0);
        if (prev <= 1) {
            chunkRefs.remove(chunkLong);
            ChunkPos cp = new ChunkPos(chunkLong);
            TICKET_CONTROLLER.forceChunk(level, TICKET_OWNER, cp.x, cp.z, false, true);
        } else {
            chunkRefs.put(chunkLong, prev - 1);
        }
    }

    private void rebuildRefs() {
        chunkRefs.clear();
        for (long c : cables) {
            long cl = ChunkPos.asLong(BlockPos.of(c));
            chunkRefs.merge(cl, 1, Integer::sum);
        }
        for (WireSpan span : spans) {
            BlockPos a = BlockPos.of(span.a());
            BlockPos b = BlockPos.of(span.b());
            for (long cl : collectSpanChunks(a, b)) {
                chunkRefs.merge(cl, 1, Integer::sum);
            }
        }
    }

    /** Re-applies ticking force-load tickets for every tracked chunk in this dimension. */
    public void reapplyAll(ServerLevel level) {
        rebuildRefs();
        for (long chunkLong : chunkRefs.keySet()) {
            ChunkPos cp = new ChunkPos(chunkLong);
            TICKET_CONTROLLER.forceChunk(level, TICKET_OWNER, cp.x, cp.z, true, true);
        }
    }

    /**
     * 2D supercover traversal across chunk coordinates from {@code a} to {@code b}, guaranteeing every
     * chunk crossed by the line segment (including diagonal corner crossings) is included.
     */
    public static Set<Long> collectSpanChunks(BlockPos a, BlockPos b) {
        Set<Long> out = new HashSet<>();
        int x0 = a.getX();
        int z0 = a.getZ();
        int x1 = b.getX();
        int z1 = b.getZ();
        out.add(ChunkPos.asLong(x0 >> 4, z0 >> 4));
        out.add(ChunkPos.asLong(x1 >> 4, z1 >> 4));

        int dx = Math.abs(x1 - x0);
        int dz = Math.abs(z1 - z0);
        int steps = Math.max(dx, dz);
        if (steps == 0) return out;

        double stepX = (x1 - x0) / (double) steps;
        double stepZ = (z1 - z0) / (double) steps;
        for (int i = 0; i <= steps; i++) {
            int bx = (int) Math.floor(x0 + stepX * i);
            int bz = (int) Math.floor(z0 + stepZ * i);
            out.add(ChunkPos.asLong(bx >> 4, bz >> 4));
        }
        return out;
    }

    // ---------------------------------------------------------------- SavedData NBT

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        long[] cableArr = new long[cables.size()];
        int idx = 0;
        for (long c : cables) cableArr[idx++] = c;
        tag.putLongArray("Cables", cableArr);

        long[] spanArr = new long[spans.size() * 2];
        idx = 0;
        for (WireSpan s : spans) {
            spanArr[idx++] = s.a();
            spanArr[idx++] = s.b();
        }
        tag.putLongArray("Spans", spanArr);

        long[] chunkArr = new long[chunkRefs.size()];
        idx = 0;
        for (long cl : chunkRefs.keySet()) chunkArr[idx++] = cl;
        tag.putLongArray("ForcedChunks", chunkArr);
        return tag;
    }

    private static PowerLineChunkLoader load(CompoundTag tag, HolderLookup.Provider registries) {
        PowerLineChunkLoader data = new PowerLineChunkLoader();
        for (long c : tag.getLongArray("Cables")) {
            data.cables.add(c);
        }
        long[] spanArr = tag.getLongArray("Spans");
        for (int i = 0; i + 1 < spanArr.length; i += 2) {
            long a = spanArr[i];
            long b = spanArr[i + 1];
            data.spans.add(a <= b ? new WireSpan(a, b) : new WireSpan(b, a));
        }
        data.rebuildRefs();
        return data;
    }

    // ---------------------------------------------------------------- lifecycle / validation

    private static void validateTickets(ServerLevel level, TicketHelper helper) {
        PowerLineChunkLoader data = get(level);
        Set<Long> valid = data.chunkRefs.keySet();
        for (Map.Entry<BlockPos, TicketSet> entry : new HashMap<>(helper.getBlockTickets()).entrySet()) {
            BlockPos owner = entry.getKey();
            if (!owner.equals(TICKET_OWNER)) {
                helper.removeAllTickets(owner);
                continue;
            }
            TicketSet set = entry.getValue();
            for (long ch : set.nonTicking().toLongArray()) {
                helper.removeTicket(owner, ch, false);
            }
            for (long ch : set.ticking().toLongArray()) {
                if (!valid.contains(ch)) {
                    helper.removeTicket(owner, ch, true);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            get(sl).reapplyAll(sl);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        for (ServerLevel sl : event.getServer().getAllLevels()) {
            get(sl).reapplyAll(sl);
        }
    }
}
