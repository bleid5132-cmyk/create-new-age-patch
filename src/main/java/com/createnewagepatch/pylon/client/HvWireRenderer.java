package com.createnewagepatch.pylon.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.pylon.IHvEndpoint;
import com.createnewagepatch.pylon.PylonTopBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Shared catenary HV wire renderer used by both {@link PylonTopRenderer} and {@link HvConnectorRenderer}.
 * Every HV line renders TWO parallel sagging wires (forward + return). Also triggers the steady electrical hum
 * sound and renders a continuous glowing electric flow along energized wires - forward on wire 1, reverse on
 * wire 2 (completely off when no energy is flowing).
 */
public final class HvWireRenderer {
    private static final ResourceLocation CABLE = ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "textures/block/hv_cable.png");
    private static final float RADIUS = 0.045F;
    /** Half-spacing of the two parallel wires at an HV connector tip / between connectors, in blocks. */
    private static final double CONNECTOR_WIRE_OFFSET = 0.09;

    private HvWireRenderer() {}

    public static void renderConnections(BlockEntity be, IHvEndpoint endpoint, float partialTick, PoseStack poseStack, MultiBufferSource buffers) {
        Level level = be.getLevel();
        if (level == null || endpoint.getConnections().isEmpty()) return;
        BlockPos pos = be.getBlockPos();

        if (endpoint.isEnergized()) {
            HvHumSoundManager.ensurePlaying(level, pos);
        }

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(CABLE));
        VertexConsumer sparkVc = null;

        for (BlockPos remote : endpoint.getConnections()) {
            IHvEndpoint other = level.getBlockEntity(remote) instanceof IHvEndpoint ep ? ep : null;
            // Draw each link once: from the endpoint with the smaller packed position (or from us if the remote is unloaded).
            if (other != null && pos.asLong() > remote.asLong()) continue;

            boolean energized = endpoint.isEnergized() || (other != null && other.isEnergized());
            long wireSeed = pos.asLong() * 31L ^ remote.asLong();

            Vec3 s0, e0, s1, e1;
            if (endpoint instanceof PylonTopBlockEntity topA && (other == null || other instanceof PylonTopBlockEntity)) {
                // Dual parallel sagging wires between two pylon tops (one per insulator clamp)
                Vec3[] a = PylonTopBlockEntity.insulatorPoints(pos, topA.getFacing());
                Direction rf = other instanceof PylonTopBlockEntity topB ? topB.getFacing() : topA.getFacing();
                Vec3[] b = PylonTopBlockEntity.insulatorPoints(remote, rf);
                boolean straight = a[0].distanceToSqr(b[0]) + a[1].distanceToSqr(b[1]) <= a[0].distanceToSqr(b[1]) + a[1].distanceToSqr(b[0]);
                s0 = a[0]; e0 = straight ? b[0] : b[1];
                s1 = a[1]; e1 = straight ? b[1] : b[0];
            } else if (endpoint instanceof PylonTopBlockEntity || other instanceof PylonTopBlockEntity) {
                // Pylon top <-> HV connector: two wires from both pylon insulator clamps to two offset clamps on the connector tip
                boolean usTop = endpoint instanceof PylonTopBlockEntity;
                PylonTopBlockEntity top = usTop ? (PylonTopBlockEntity) endpoint : (PylonTopBlockEntity) other;
                Vec3[] ins = PylonTopBlockEntity.insulatorPoints(usTop ? pos : remote, top.getFacing());
                Vec3 tip = usTop
                        ? (other != null ? other.getWireAnchor(ins[0].add(ins[1]).scale(0.5)) : Vec3.atCenterOf(remote))
                        : endpoint.getWireAnchor(ins[0].add(ins[1]).scale(0.5));
                Vec3 mid = ins[0].add(ins[1]).scale(0.5);
                Vec3 perp = horizontalPerp(tip, mid).scale(CONNECTOR_WIRE_OFFSET);
                Vec3 c0 = tip.add(perp);
                Vec3 c1 = tip.subtract(perp);
                boolean straight = c0.distanceToSqr(ins[0]) + c1.distanceToSqr(ins[1]) <= c0.distanceToSqr(ins[1]) + c1.distanceToSqr(ins[0]);
                Vec3 i0 = straight ? ins[0] : ins[1];
                Vec3 i1 = straight ? ins[1] : ins[0];
                if (usTop) { s0 = i0; e0 = c0; s1 = i1; e1 = c1; }
                else { s0 = c0; e0 = i0; s1 = c1; e1 = i1; }
            } else {
                // HV connector <-> HV connector: two parallel wires offset +/-0.09 blocks perpendicular to the span
                Vec3 approxTo = other != null ? other.getWireAnchor(Vec3.atCenterOf(pos)) : Vec3.atCenterOf(remote);
                Vec3 from = endpoint.getWireAnchor(approxTo);
                Vec3 to = other != null ? other.getWireAnchor(from) : approxTo;
                Vec3 perp = horizontalPerp(from, to).scale(CONNECTOR_WIRE_OFFSET);
                s0 = from.add(perp); e0 = to.add(perp);
                s1 = from.subtract(perp); e1 = to.subtract(perp);
            }
            renderWire(poseStack, vc, level, pos, s0, e0);
            renderWire(poseStack, vc, level, pos, s1, e1);
            if (energized) {
                if (sparkVc == null) sparkVc = buffers.getBuffer(RenderType.entityTranslucentEmissive(CABLE));
                // Drawn from the endpoint with the smaller position, so "us -> remote" is the canonical A -> B direction.
                // Wire 1 (forward): flow A -> B.  Wire 2 (return): flow B -> A.
                boolean usIsA = pos.asLong() <= remote.asLong();
                renderWireFlow(poseStack, sparkVc, level, pos, s0, e0, wireSeed, partialTick, !usIsA);
                renderWireFlow(poseStack, sparkVc, level, pos, s1, e1, wireSeed ^ 0x9E3779B97F4A7C15L, partialTick, usIsA);
            }
        }
    }

    public static AABB renderBoundingBox(BlockPos pos, List<BlockPos> connections) {
        AABB box = new AABB(pos).inflate(2.0);
        for (BlockPos remote : connections) box = box.minmax(new AABB(remote).inflate(2.0, 3.0, 2.0));
        return box.expandTowards(0, -2.5, 0);
    }

    private static double computeSag(Vec3 from, Vec3 to) {
        double horiz = Math.sqrt((to.x - from.x) * (to.x - from.x) + (to.z - from.z) * (to.z - from.z));
        return 0.25 + horiz * 0.045;
    }

    private static Vec3 point(Vec3 from, Vec3 to, double sag, double t) {
        return new Vec3(
                from.x + (to.x - from.x) * t,
                from.y + (to.y - from.y) * t - sag * 4.0 * t * (1.0 - t),
                from.z + (to.z - from.z) * t);
    }

    private static void renderWire(PoseStack poseStack, VertexConsumer vc, Level level, BlockPos origin, Vec3 from, Vec3 to) {
        double len = from.distanceTo(to);
        if (len < 0.01) return;
        double sag = computeSag(from, to);
        int segments = Math.max(8, Math.min(48, (int) Math.ceil(len * 1.2)));
        PoseStack.Pose pose = poseStack.last();

        Vec3[] centers = new Vec3[segments + 1];
        for (int i = 0; i <= segments; i++) centers[i] = point(from, to, sag, i / (double) segments);
        Vec3[][] rings = new Vec3[segments + 1][4];
        int[] lights = new int[segments + 1];
        Vec3 up = new Vec3(0, 1, 0);
        for (int i = 0; i <= segments; i++) {
            Vec3 tangent = centers[Math.min(segments, i + 1)].subtract(centers[Math.max(0, i - 1)]).normalize();
            Vec3 s1 = tangent.cross(up);
            if (s1.lengthSqr() < 1.0E-6) s1 = new Vec3(1, 0, 0);
            s1 = s1.normalize();
            Vec3 s2 = s1.cross(tangent).normalize();
            for (int k = 0; k < 4; k++) {
                double ang = Math.PI / 4.0 + k * Math.PI / 2.0;
                rings[i][k] = centers[i].add(s1.scale(Math.cos(ang) * RADIUS)).add(s2.scale(Math.sin(ang) * RADIUS));
            }
            lights[i] = LevelRenderer.getLightColor(level, BlockPos.containing(centers[i]));
        }
        double ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();
        for (int i = 0; i < segments; i++) {
            float u0 = (float) (i * len / segments), u1 = (float) ((i + 1) * len / segments);
            for (int k = 0; k < 4; k++) {
                int k2 = (k + 1) % 4;
                Vec3 p0 = rings[i][k], p1 = rings[i][k2], p2 = rings[i + 1][k2], p3 = rings[i + 1][k];
                Vec3 n = p0.add(p1).scale(0.5).subtract(centers[i]).normalize();
                int shade = n.y > 0.3 ? 92 : n.y < -0.3 ? 46 : 68;
                int r = shade, g = shade + 2, b = shade + 8;
                float v0 = k * 0.25F, v1 = v0 + 0.25F;
                vertex(vc, pose, p0, ox, oy, oz, r, g, b, 255, u0, v0, lights[i], n);
                vertex(vc, pose, p1, ox, oy, oz, r, g, b, 255, u0, v1, lights[i], n);
                vertex(vc, pose, p2, ox, oy, oz, r, g, b, 255, u1, v1, lights[i + 1], n);
                vertex(vc, pose, p3, ox, oy, oz, r, g, b, 255, u1, v0, lights[i + 1], n);
            }
        }
    }

    private static Vec3 horizontalPerp(Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        Vec3 p = new Vec3(-d.z, 0, d.x);
        if (p.lengthSqr() < 1.0E-6) p = new Vec3(1, 0, 0);
        return p.normalize();
    }

    /**
     * Continuous electric effect along an energized wire (completely off when {@code !energized}):
     * a delicate glowing pale cyan/blue-white sheath shimmering along the whole wire, plus a steady train of
     * evenly spaced bright pulses with tiny crisp spark ripples gliding uninterruptedly along it.
     * {@code reverse == false}: flow from {@code from} to {@code to}; {@code reverse == true}: opposite direction.
     */
    private static void renderWireFlow(PoseStack poseStack, VertexConsumer vc, Level level, BlockPos origin,
                                       Vec3 from, Vec3 to, long seed, float partialTick, boolean reverse) {
        double len = from.distanceTo(to);
        if (len < 0.3) return;
        double sag = computeSag(from, to);
        PoseStack.Pose pose = poseStack.last();
        double ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();

        double timeSec = (level.getGameTime() + partialTick) * 0.05;
        double dir = reverse ? -1.0 : 1.0;
        double phaseBlocks = seedPhase(seed);

        // 1) Continuous glowing sheath along the entire wire with a gentle shimmer traveling in the flow direction
        int segs = Math.max(8, Math.min(64, (int) Math.ceil(len * 2.0)));
        double shimmerWave = 2.5;   // blocks per shimmer wavelength
        double shimmerSpeed = 3.0;  // blocks/sec
        for (int i = 0; i < segs; i++) {
            double ta = i / (double) segs;
            double tb = (i + 1) / (double) segs;
            double dist = (ta + tb) * 0.5 * len;
            double sh = 0.5 + 0.5 * Math.sin(2.0 * Math.PI * ((dist - dir * timeSec * shimmerSpeed) / shimmerWave + phaseBlocks));
            int alpha = (int) (42 + 30 * sh);
            Vec3 pa = point(from, to, sag, ta);
            Vec3 pb = point(from, to, sag, tb);
            drawGlowSegment(vc, pose, ox, oy, oz, pa, pb, 0.062F, 150, 220, 255, alpha);
        }

        // 2) Steady train of evenly spaced bright pulses + tiny spark ripples gliding in the flow direction
        double speed = 6.0;                       // blocks/sec
        double spacing = Math.max(2.5, len / Math.max(1, Math.round(len / 3.5)));
        int pulses = Math.max(1, (int) Math.round(len / spacing));
        double pulseHalf = Math.min(0.07, 0.6 / len);
        double travel = (timeSec * speed + phaseBlocks * spacing) / len;
        for (int p = 0; p < pulses; p++) {
            double base = travel + p / (double) pulses;
            base = base - Math.floor(base);
            double centerT = reverse ? 1.0 - base : base;
            double tStart = Math.max(0.0, centerT - pulseHalf);
            double tEnd = Math.min(1.0, centerT + pulseHalf);
            if (tEnd - tStart < 0.004) continue;
            int sub = 4;
            for (int i = 0; i < sub; i++) {
                double u0 = i / (double) sub;
                double u1 = (i + 1) / (double) sub;
                double ta = tStart + (tEnd - tStart) * u0;
                double tb = tStart + (tEnd - tStart) * u1;
                double env = Math.sin(Math.PI * (u0 + u1) * 0.5);
                int alpha = (int) (165 * env);
                if (alpha < 12) continue;
                Vec3 pa = point(from, to, sag, ta);
                Vec3 pb = point(from, to, sag, tb);
                drawGlowSegment(vc, pose, ox, oy, oz, pa, pb, 0.07F, 185, 236, 255, alpha);
            }

            // Tiny crisp spark ripple riding on the pulse: always present, gently flickering, never blinking off
            if (centerT > 0.02 && centerT < 0.98) {
                double sparkSpan = Math.min(0.05, 0.4 / len);
                double sa = Math.max(0.0, centerT - sparkSpan);
                double sb = Math.min(1.0, centerT + sparkSpan);
                Vec3 baseA = point(from, to, sag, sa);
                Vec3 baseM1 = point(from, to, sag, sa + (sb - sa) * 0.33);
                Vec3 baseM2 = point(from, to, sag, sa + (sb - sa) * 0.66);
                Vec3 baseB = point(from, to, sag, sb);
                Vec3 tangent = baseB.subtract(baseA);
                if (tangent.lengthSqr() < 1.0E-8) continue;
                tangent = tangent.normalize();
                Vec3 s1v = tangent.cross(new Vec3(0, 1, 0));
                if (s1v.lengthSqr() < 1.0E-6) s1v = new Vec3(1, 0, 0);
                s1v = s1v.normalize();
                Vec3 s2v = s1v.cross(tangent).normalize();

                double flick = timeSec * 14.0 + p * 1.7 + phaseBlocks * 6.0;
                double amp = 0.05;
                Vec3 m1 = baseM1.add(s1v.scale(Math.sin(flick) * amp)).add(s2v.scale(Math.cos(flick * 1.3) * amp));
                Vec3 m2 = baseM2.add(s1v.scale(Math.sin(flick * 1.1 + 2.1) * -amp)).add(s2v.scale(Math.cos(flick * 0.9 + 1.0) * amp));
                int sparkAlpha = (int) (150 + 45 * (0.5 + 0.5 * Math.sin(flick * 1.7)));
                drawGlowSegment(vc, pose, ox, oy, oz, baseA, m1, 0.024F, 220, 246, 255, sparkAlpha);
                drawGlowSegment(vc, pose, ox, oy, oz, m1, m2, 0.026F, 232, 250, 255, sparkAlpha);
                drawGlowSegment(vc, pose, ox, oy, oz, m2, baseB, 0.024F, 220, 246, 255, sparkAlpha);
            }
        }
    }

    private static double seedPhase(long seed) {
        return Math.abs(mix(seed) % 1000L) / 1000.0;
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static double signed(long bits) {
        return ((bits & 0xFFFFL) / 32767.5) - 1.0;
    }

    private static void drawGlowSegment(VertexConsumer vc, PoseStack.Pose pose, double ox, double oy, double oz,
                                        Vec3 a, Vec3 b, float radius, int r, int g, int bl, int alpha) {
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-7) return;
        Vec3 tangent = dir.normalize();
        Vec3 s1 = tangent.cross(new Vec3(0, 1, 0));
        if (s1.lengthSqr() < 1.0E-6) s1 = new Vec3(1, 0, 0);
        s1 = s1.normalize().scale(radius);
        Vec3 s2 = tangent.cross(s1).normalize().scale(radius);

        Vec3[] ra = { a.add(s1), a.add(s2), a.subtract(s1), a.subtract(s2) };
        Vec3[] rb = { b.add(s1), b.add(s2), b.subtract(s1), b.subtract(s2) };
        Vec3 n = new Vec3(0, 1, 0);
        for (int k = 0; k < 4; k++) {
            int k2 = (k + 1) % 4;
            vertex(vc, pose, ra[k], ox, oy, oz, r, g, bl, alpha, 0.0F, 0.0F, LightTexture.FULL_BRIGHT, n);
            vertex(vc, pose, ra[k2], ox, oy, oz, r, g, bl, alpha, 0.0F, 0.25F, LightTexture.FULL_BRIGHT, n);
            vertex(vc, pose, rb[k2], ox, oy, oz, r, g, bl, alpha, 1.0F, 0.25F, LightTexture.FULL_BRIGHT, n);
            vertex(vc, pose, rb[k], ox, oy, oz, r, g, bl, alpha, 1.0F, 0.0F, LightTexture.FULL_BRIGHT, n);
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, double ox, double oy, double oz,
                               int r, int g, int b, int a, float u, float v, int light, Vec3 n) {
        vc.addVertex(pose, (float) (p.x - ox), (float) (p.y - oy), (float) (p.z - oz))
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
    }
}
