package com.createnewagepatch.pylon;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Common interface for any block entity that HV wires can attach to (pylon tops and HV connectors). */
public interface IHvEndpoint {
    BlockPos getEndpointPos();

    List<BlockPos> getConnections();

    boolean isConnectedTo(BlockPos pos);

    boolean addConnection(BlockPos pos);

    boolean removeConnection(BlockPos pos);

    int disconnectAll();

    default int getMaxLines() {
        return PylonNetwork.MAX_LINES_PER_TOP;
    }

    /** World-space anchor point where a single HV cable attaches when heading toward {@code towards}. */
    Vec3 getWireAnchor(Vec3 towards);

    /** True while energy is actively flowing across the connected power-line network (synced to client for hum & wire glow). */
    boolean isEnergized();

    /**
     * Flow direction for the wire connecting this endpoint to {@code remote}:
     * {@code +1} means energy flows from this endpoint toward {@code remote};
     * {@code -1} means energy flows from {@code remote} toward this endpoint.
     */
    default int getFlowDirection(BlockPos remote) {
        return 1;
    }

    /** True when this endpoint is encased inside a decorative Create casing block (hides connected wire spans). */
    default boolean isEncased() {
        return false;
    }
}
