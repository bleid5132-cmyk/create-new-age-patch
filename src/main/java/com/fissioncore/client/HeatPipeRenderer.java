package com.fissioncore.client;

import com.fissioncore.FissionCore;
import com.fissioncore.block.HeatPipeBlock;
import com.fissioncore.block.PipeConnection;
import com.fissioncore.blockentity.HeatPipeBlockEntity;
import com.fissioncore.multiblock.ReactorPhysics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Steam inside a glass heat pipe, the way Create's TransparentStraightPipeRenderer draws fluid inside a glass fluid
 * pipe: one straight translucent column along the pipe axis, centred in the 8x8 glass tube (5..11 px, so it never
 * touches the 4 / 12 px glass walls), textured with the animated {@code heat_pipe_steam} sprite and tinted
 * white / light cyan.
 * <p>Steam only: drawn exclusively while a running reactor circulates boiling primary water through the pipe
 * ({@link HeatPipeBlockEntity#isSteaming()}: circulating AND >= 100 ˚T). Reactor off, SCRAM, closed port or a cold
 * loop: the glass pipe is empty - no water, no steam, nothing.
 */
public class HeatPipeRenderer implements BlockEntityRenderer<HeatPipeBlockEntity> {
    private static final ResourceLocation STEAM = ResourceLocation.fromNamespaceAndPath(FissionCore.MODID, "block/heat_pipe_steam");
    private static final float LO = 5F / 16F, HI = 11F / 16F;

    public HeatPipeRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(HeatPipeBlockEntity pipe, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        BlockState state = pipe.getBlockState();
        Direction.Axis axis = HeatPipeBlock.glassAxis(state);
        if (axis == null || !pipe.isSteaming()) return;

        double t = pipe.getTemperature();
        float heat = (float) Mth.clamp((t - ReactorPhysics.BOILING_POINT) / 500.0, 0.0, 1.0);
        float flowK = (float) Mth.clamp(pipe.getLastThroughput() / 400.0, 0.0, 1.0);
        float time = pipe.getLevel() == null ? 0F : (pipe.getLevel().getGameTime() % 24000L) + partialTick;
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.15F + pipe.getBlockPos().asLong() * 0.37F);
        float alpha = Mth.clamp(0.38F + 0.22F * heat + 0.12F * flowK + 0.06F * pulse, 0.35F, 0.80F);
        float r = Mth.lerp(heat, 0.84F, 0.97F), g = Mth.lerp(heat, 0.95F, 0.99F), b = 1.0F;

        // Column ends: open at a pipe neighbour (the steam continues seamlessly), capped at a device / open end.
        Direction neg = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE);
        boolean capNeg = state.getValue(HeatPipeBlock.PROPERTY_BY_DIRECTION.get(neg)) != PipeConnection.PIPE;
        boolean capPos = state.getValue(HeatPipeBlock.PROPERTY_BY_DIRECTION.get(neg.getOpposite())) != PipeConnection.PIPE;

        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(STEAM);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        if (axis == Direction.Axis.X) pose.mulPose(Axis.ZP.rotationDegrees(-90F));      // local +Y -> world +X
        else if (axis == Direction.Axis.Z) pose.mulPose(Axis.XP.rotationDegrees(90F));  // local +Y -> world +Z
        pose.translate(-0.5F, -0.5F, -0.5F);
        column(vc, pose.last(), sprite, capNeg ? 1F / 16F : 0F, capPos ? 15F / 16F : 1F, capNeg, capPos, r, g, b, alpha, light);
        pose.popPose();
    }

    /** Vertical (local Y) steam column 5..11 px wide from y0 to y1. */
    private static void column(VertexConsumer vc, PoseStack.Pose p, TextureAtlasSprite s, float y0, float y1,
                               boolean capBottom, boolean capTop, float r, float g, float b, float a, int light) {
        float x0 = LO, x1 = HI, z0 = LO, z1 = HI;
        float uA = s.getU(LO * 16F), uB = s.getU(HI * 16F);
        float vA = s.getV(y0 * 16F), vB = s.getV(y1 * 16F);
        // four long faces, wound to face outward
        quad(vc, p, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, uA, vA, uB, vB, 0, 0, -1, r, g, b, a, light);
        quad(vc, p, x1, y1, z1, x0, y1, z1, x0, y0, z1, x1, y0, z1, uA, vA, uB, vB, 0, 0, 1, r, g, b, a, light);
        quad(vc, p, x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1, uA, vA, uB, vB, -1, 0, 0, r, g, b, a, light);
        quad(vc, p, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, uA, vA, uB, vB, 1, 0, 0, r, g, b, a, light);
        float cA = s.getV(LO * 16F), cB = s.getV(HI * 16F);
        if (capTop) quad(vc, p, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, uA, cA, uB, cB, 0, 1, 0, r, g, b, a, light);
        if (capBottom) quad(vc, p, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, uA, cA, uB, cB, 0, -1, 0, r, g, b, a, light);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float v0, float u1, float v1, float nx, float ny, float nz,
                             float r, float g, float b, float a, int light) {
        vertex(vc, p, ax, ay, az, u0, v0, nx, ny, nz, r, g, b, a, light);
        vertex(vc, p, bx, by, bz, u1, v0, nx, ny, nz, r, g, b, a, light);
        vertex(vc, p, cx, cy, cz, u1, v1, nx, ny, nz, r, g, b, a, light);
        vertex(vc, p, dx, dy, dz, u0, v1, nx, ny, nz, r, g, b, a, light);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, float r, float g, float b, float a, int light) {
        vc.addVertex(p, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(p, nx, ny, nz);
    }

    @Override
    public AABB getRenderBoundingBox(HeatPipeBlockEntity pipe) {
        return new AABB(pipe.getBlockPos());
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
