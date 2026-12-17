package com.createnewagepatch.pylon.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.pylon.PylonTopBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Renders the two sagging catenary HV wires of every line, with an expanded render box so wires never pop out. */
public class PylonTopRenderer implements BlockEntityRenderer<PylonTopBlockEntity> {
    private static final ResourceLocation CABLE = ResourceLocation.fromNamespaceAndPath(CreateNewAgePatch.MODID, "textures/block/hv_cable.png");
    private static final float RADIUS = 0.045F;

    public PylonTopRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PylonTopBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null || be.getConnections().isEmpty()) return;
        BlockPos pos = be.getBlockPos();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(CABLE));
        Vec3[] a = PylonTopBlockEntity.insulatorPoints(pos, be.getFacing());
        for (BlockPos remote : be.getConnections()) {
            PylonTopBlockEntity other = level.getBlockEntity(remote) instanceof PylonTopBlockEntity t ? t : null;
            // draw each line once: from the tower with the smaller packed position (or from us if the other end is not loaded)
            if (other != null && pos.asLong() > remote.asLong()) continue;
            Direction rf = other != null ? other.getFacing() : be.getFacing();
            Vec3[] b = PylonTopBlockEntity.insulatorPoints(remote, rf);
            boolean straight = a[0].distanceToSqr(b[0]) + a[1].distanceToSqr(b[1]) <= a[0].distanceToSqr(b[1]) + a[1].distanceToSqr(b[0]);
            renderWire(poseStack, vc, level, pos, a[0], straight ? b[0] : b[1]);
            renderWire(poseStack, vc, level, pos, a[1], straight ? b[1] : b[0]);
        }
    }

    private static Vec3 point(Vec3 from, Vec3 to, double sag, double t) {
        return new Vec3(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t - sag * 4.0 * t * (1.0 - t), from.z + (to.z - from.z) * t);
    }

    private static void renderWire(PoseStack poseStack, VertexConsumer vc, Level level, BlockPos origin, Vec3 from, Vec3 to) {
        double len = from.distanceTo(to);
        if (len < 0.01) return;
        double horiz = Math.sqrt((to.x - from.x) * (to.x - from.x) + (to.z - from.z) * (to.z - from.z));
        double sag = 0.25 + horiz * 0.045;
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
                // subtle highlight on the upper faces, darker underside
                int shade = n.y > 0.3 ? 92 : n.y < -0.3 ? 46 : 68;
                int r = shade, g = shade + 2, b = shade + 8;
                float v0 = k * 0.25F, v1 = v0 + 0.25F;
                vertex(vc, pose, p0, ox, oy, oz, r, g, b, u0, v0, lights[i], n);
                vertex(vc, pose, p1, ox, oy, oz, r, g, b, u0, v1, lights[i], n);
                vertex(vc, pose, p2, ox, oy, oz, r, g, b, u1, v1, lights[i + 1], n);
                vertex(vc, pose, p3, ox, oy, oz, r, g, b, u1, v0, lights[i + 1], n);
            }
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, double ox, double oy, double oz,
                               int r, int g, int b, float u, float v, int light, Vec3 n) {
        vc.addVertex(pose, (float) (p.x - ox), (float) (p.y - oy), (float) (p.z - oz))
                .setColor(r, g, b, 255)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
    }

    @Override
    public AABB getRenderBoundingBox(PylonTopBlockEntity be) {
        BlockPos pos = be.getBlockPos();
        AABB box = new AABB(pos).inflate(2.0);
        for (BlockPos remote : be.getConnections()) box = box.minmax(new AABB(remote).inflate(2.0, 3.0, 2.0));
        return box.expandTowards(0, -2.5, 0);
    }

    @Override
    public boolean shouldRenderOffScreen(PylonTopBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 160;
    }
}
