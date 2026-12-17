package com.fissioncore.client;

import com.fissioncore.FissionCore;
import com.fissioncore.block.HeatPipeBlock;
import com.fissioncore.block.PipeConnection;
import com.fissioncore.blockentity.HeatPipeBlockEntity;
import com.fissioncore.multiblock.ReactorPhysics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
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

import java.util.Set;

/**
 * Steam inside a windowed (glass) heat pipe, rendered the way Create renders fluid inside a glass fluid pipe: one
 * continuous translucent volume filling the inner bore of the core and of every connected arm / open end, textured
 * with the animated, scrolling {@code heat_pipe_steam} sprite. 100-400 ˚T: thin white steam; above ~500 ˚T: dense
 * steam with an amber / orange glow (full-bright). Density grows with temperature and heat throughput.
 */
public class HeatPipeRenderer implements BlockEntityRenderer<HeatPipeBlockEntity> {
    private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("block/water_still");
    private static final ResourceLocation STEAM = ResourceLocation.fromNamespaceAndPath(FissionCore.MODID, "block/heat_pipe_steam");
    /** Inner bore of the 8x8 Create pipe (glass wall at 4 / 12 px). */
    private static final float IN = 4.4F / 16F, OUT = 11.6F / 16F;

    public HeatPipeRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(HeatPipeBlockEntity pipe, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        BlockState state = pipe.getBlockState();
        if (!state.hasProperty(HeatPipeBlock.WINDOWED) || !state.getValue(HeatPipeBlock.WINDOWED)) return;
        // Reactor off / SCRAM / valve closed: no circulation -> the glass pipe is empty (NO steam, whatever its heat).
        if (!pipe.isCirculating()) return;
        double t = pipe.getTemperature();
        double flow = pipe.getLastThroughput();
        if (t < ReactorPhysics.BOILING_POINT) {
            renderBore(pipe, state, pose, buffers, light, WATER, 0.25F, 0.46F, 0.89F, 0.42F, light); // clear primary water
            return;
        }

        float heat = (float) Mth.clamp((t - ReactorPhysics.BOILING_POINT) / 500.0, 0.0, 1.0);
        float flowK = (float) Mth.clamp(flow / 400.0, 0.0, 1.0);
        float glow = (float) Mth.clamp((t - 400.0) / 250.0, 0.0, 1.0);           // amber above ~500 ˚T
        float time = pipe.getLevel() == null ? 0F : (pipe.getLevel().getGameTime() % 24000L) + partialTick;
        float pulse = 0.5F + 0.5F * Mth.sin(time * 0.12F + pipe.getBlockPos().hashCode() * 0.37F);
        float alpha = Mth.clamp(0.30F + 0.35F * heat + 0.15F * flowK + 0.06F * pulse, 0.25F, 0.88F);
        float r = Mth.lerp(glow, 0.93F, 1.00F);
        float g = Mth.lerp(glow, 0.96F, 0.66F);
        float b = Mth.lerp(glow, 1.00F, 0.30F);
        int lightUsed = glow > 0.05F ? LightTexture.FULL_BRIGHT : light;

        renderBore(pipe, state, pose, buffers, light, STEAM, r, g, b, alpha, lightUsed);
    }

    /** One continuous translucent volume through the core and every connected arm / open end of the pipe. */
    private static void renderBore(HeatPipeBlockEntity pipe, BlockState state, PoseStack pose, MultiBufferSource buffers, int light,
                                   ResourceLocation texture, float r, float g, float b, float alpha, int lightUsed) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose last = pose.last();
        Set<Direction> open = HeatPipeBlock.openEnds(state);

        boolean[] tube = new boolean[6];
        for (Direction d : Direction.values()) tube[d.ordinal()] = HeatPipeBlock.isConnected(state, d) || open.contains(d);

        // core volume: skip the faces that continue into an arm
        box(vc, last, sprite, IN, IN, IN, OUT, OUT, OUT, tube, r, g, b, alpha, lightUsed);
        for (Direction d : Direction.values()) {
            if (!tube[d.ordinal()]) continue;
            float x0 = IN, y0 = IN, z0 = IN, x1 = OUT, y1 = OUT, z1 = OUT;
            switch (d) {
                case DOWN -> { y0 = 0F; y1 = IN; }
                case UP -> { y0 = OUT; y1 = 1F; }
                case NORTH -> { z0 = 0F; z1 = IN; }
                case SOUTH -> { z0 = OUT; z1 = 1F; }
                case WEST -> { x0 = 0F; x1 = IN; }
                case EAST -> { x0 = OUT; x1 = 1F; }
            }
            boolean[] skip = new boolean[6];
            skip[d.getOpposite().ordinal()] = true;                      // joins the core
            PipeConnection c = state.getValue(HeatPipeBlock.PROPERTY_BY_DIRECTION.get(d));
            skip[d.ordinal()] = c == PipeConnection.PIPE || c == PipeConnection.FLANGE; // continues into the next block
            box(vc, last, sprite, x0, y0, z0, x1, y1, z1, skip, r, g, b, alpha, lightUsed);
        }
    }

    private static void box(VertexConsumer vc, PoseStack.Pose p, TextureAtlasSprite s, float x0, float y0, float z0,
                            float x1, float y1, float z1, boolean[] skip, float r, float g, float b, float a, int light) {
        if (!skip[Direction.DOWN.ordinal()]) quad(vc, p, s, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, x1 - x0, z1 - z0, 0, -1, 0, r, g, b, a, light);
        if (!skip[Direction.UP.ordinal()]) quad(vc, p, s, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, x1 - x0, z1 - z0, 0, 1, 0, r, g, b, a, light);
        if (!skip[Direction.NORTH.ordinal()]) quad(vc, p, s, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1 - x0, y1 - y0, 0, 0, -1, r, g, b, a, light);
        if (!skip[Direction.SOUTH.ordinal()]) quad(vc, p, s, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x1 - x0, y1 - y0, 0, 0, 1, r, g, b, a, light);
        if (!skip[Direction.WEST.ordinal()]) quad(vc, p, s, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, z1 - z0, y1 - y0, -1, 0, 0, r, g, b, a, light);
        if (!skip[Direction.EAST.ordinal()]) quad(vc, p, s, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, z1 - z0, y1 - y0, 1, 0, 0, r, g, b, a, light);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, TextureAtlasSprite s,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float w, float h, float nx, float ny, float nz, float r, float g, float b, float a, int light) {
        float u0 = s.getU0(), v0 = s.getV0();
        float u1 = u0 + (s.getU1() - u0) * Math.min(1F, w);
        float v1 = v0 + (s.getV1() - v0) * Math.min(1F, h);
        vertex(vc, p, ax, ay, az, u0, v0, nx, ny, nz, r, g, b, a, light);
        vertex(vc, p, bx, by, bz, u0, v1, nx, ny, nz, r, g, b, a, light);
        vertex(vc, p, cx, cy, cz, u1, v1, nx, ny, nz, r, g, b, a, light);
        vertex(vc, p, dx, dy, dz, u1, v0, nx, ny, nz, r, g, b, a, light);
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
