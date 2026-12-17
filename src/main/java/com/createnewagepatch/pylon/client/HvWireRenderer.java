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
 * Also triggers the gentle electrical hum sound and renders delicate traveling electric pulses/sparks
 * along energized wires (completely off when no energy is flowing).
 */
public final class HvWireRenderer {
    private static final ResourceLocation CABLE = ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "textures/block/hv_cable.png");
    private static final float RADIUS = 0.045F;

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

            if (endpoint instanceof PylonTopBlockEntity topA && (other == null || other instanceof PylonTopBlockEntity)) {
                // Iconic dual parallel sagging wires between two pylon tops
                Vec3[] a = PylonTopBlockEntity.insulatorPoints(pos, topA.getFacing());
                Direction rf = other instanceof PylonTopBlockEntity topB ? topB.getFacing() : topA.getFacing();
                Vec3[] b = PylonTopBlockEntity.insulatorPoints(remote, rf);
                boolean straight = a[0].distanceToSqr(b[0]) + a[1].distanceToSqr(b[1]) <= a[0].distanceToSqr(b[1]) + a[1].distanceToSqr(b[0]);
                Vec3 b0 = straight ? b[0] : b[1];
                Vec3 b1 = straight ? b[1] : b[0];
                renderWire(poseStack, vc, level, pos, a[0], b0);
                renderWire(poseStack, vc, level, pos, a[1], b1);
                if (energized) {
                    if (sparkVc == null) sparkVc = buffers.getBuffer(RenderType.entityTranslucentEmissive(CABLE));
                    renderWireSparks(poseStack, sparkVc, level, pos, a[0], b0, wireSeed, partialTick);
                    renderWireSparks(poseStack, sparkVc, level, pos, a[1], b1, wireSeed ^ 0x9E3779B97F4A7C15L, partialTick);
                }
            } else {
                // Single crisp sagging HV cable involving an HV connector (connector <-> top or connector <-> connector)
                Vec3 approxTo = other != null ? other.getWireAnchor(Vec3.atCenterOf(pos)) : Vec3.atCenterOf(remote);
                Vec3 from = endpoint.getWireAnchor(approxTo);
                Vec3 to = other != null ? other.getWireAnchor(from) : approxTo;
                renderWire(poseStack, vc, level, pos, from, to);
                if (energized) {
                    if (sparkVc == null) sparkVc = buffers.getBuffer(RenderType.entityTranslucentEmissive(CABLE));
                    renderWireSparks(poseStack, sparkVc, level, pos, from, to, wireSeed, partialTick);
                }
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

    /**
     * Renders delicate pale cyan/blue-white electrical pulses gliding along an energized wire,
     * plus occasional brief (3-tick) micro-spark zig-zags. Subtle and crisp, never noisy.
     */
    private static void renderWireSparks(PoseStack poseStack, VertexConsumer vc, Level level, BlockPos origin,
                                         Vec3 from, Vec3 to, long seed, float partialTick) {
        double len = from.distanceTo(to);
        if (len < 0.5) return;
        double sag = computeSag(from, to);
        PoseStack.Pose pose = poseStack.last();
        double ox = origin.getX(), oy = origin.getY(), oz = origin.getZ();

        long gameTime = level.getGameTime();
        double timeSec = (gameTime + partialTick) * 0.05;
        int pulseCount = len > 14.0 ? 2 : 1;
        // Speed ~7 blocks/sec along the wire
        double speedT = 7.0 / Math.max(4.0, len);
        double pulseHalfT = Math.min(0.08, 0.55 / len);

        for (int p = 0; p < pulseCount; p++) {
            double phase = (Math.abs((seed * 131L + p * 7919L) % 1000) / 1000.0);
            double centerT = (timeSec * speedT + phase) % 1.0;
            double tStart = Math.max(0.0, centerT - pulseHalfT);
            double tEnd = Math.min(1.0, centerT + pulseHalfT);
            if (tEnd - tStart < 0.005) continue;

            // Smooth glowing sleeve segment (4 sub-segments with soft fade at both tips)
            int sub = 4;
            for (int i = 0; i < sub; i++) {
                double u0 = i / (double) sub;
                double u1 = (i + 1) / (double) sub;
                double ta = tStart + (tEnd - tStart) * u0;
                double tb = tStart + (tEnd - tStart) * u1;
                double env = Math.sin(Math.PI * (u0 + u1) * 0.5);
                int alpha = (int) (150 * env);
                if (alpha < 12) continue;
                Vec3 pa = point(from, to, sag, ta);
                Vec3 pb = point(from, to, sag, tb);
                drawGlowSegment(vc, pose, ox, oy, oz, pa, pb, 0.066F, 165, 228, 255, alpha);
            }

            // Occasional brief micro-spark zig-zag (3 ticks every ~38 ticks per pulse)
            long cycle = Math.floorMod(gameTime + (seed ^ (p * 97L)), 38L);
            if (cycle < 3L && centerT > 0.06 && centerT < 0.94) {
                double sparkSpan = Math.min(0.055, 0.45 / len);
                Vec3 baseA = point(from, to, sag, centerT - sparkSpan);
                Vec3 baseM1 = point(from, to, sag, centerT - sparkSpan * 0.33);
                Vec3 baseM2 = point(from, to, sag, centerT + sparkSpan * 0.33);
                Vec3 baseB = point(from, to, sag, centerT + sparkSpan);

                Vec3 tangent = baseB.subtract(baseA).normalize();
                Vec3 s1 = tangent.cross(new Vec3(0, 1, 0));
                if (s1.lengthSqr() < 1.0E-6) s1 = new Vec3(1, 0, 0);
                s1 = s1.normalize();
                Vec3 s2 = s1.cross(tangent).normalize();

                long h1 = mix(seed ^ (gameTime * 31L) ^ (p * 17L));
                long h2 = mix(h1 ^ 0x517CC1B727220A95L);
                Vec3 m1 = baseM1.add(s1.scale(signed(h1) * 0.055)).add(s2.scale(signed(h1 >>> 16) * 0.055));
                Vec3 m2 = baseM2.add(s1.scale(signed(h2) * 0.055)).add(s2.scale(signed(h2 >>> 16) * 0.055));

                int sparkAlpha = cycle == 1L ? 195 : 135;
                drawGlowSegment(vc, pose, ox, oy, oz, baseA, m1, 0.026F, 215, 245, 255, sparkAlpha);
                drawGlowSegment(vc, pose, ox, oy, oz, m1, m2, 0.028F, 230, 250, 255, sparkAlpha);
                drawGlowSegment(vc, pose, ox, oy, oz, m2, baseB, 0.026F, 215, 245, 255, sparkAlpha);
            }
        }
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
