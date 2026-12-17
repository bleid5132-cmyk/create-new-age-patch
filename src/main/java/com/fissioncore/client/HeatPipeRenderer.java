package com.fissioncore.client;

import com.fissioncore.block.HeatPipeBlock;
import com.fissioncore.blockentity.HeatPipeBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * Steam / heat stream seen through a windowed (glass) heat pipe. Additive, full-bright translucent puffs drift along
 * every connected arm through the core: thin white wisps at 100-400 C, dense steam with an amber/orange glow above 500 C.
 */
public class HeatPipeRenderer implements BlockEntityRenderer<HeatPipeBlockEntity> {
    private static final int PUFFS_PER_ARM = 3;

    public HeatPipeRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(HeatPipeBlockEntity pipe, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        BlockState state = pipe.getBlockState();
        if (!state.hasProperty(HeatPipeBlock.WINDOWED) || !state.getValue(HeatPipeBlock.WINDOWED)) return;
        double t = pipe.getTemperature();
        double flow = pipe.getLastThroughput();
        if (t <= 100.0 && flow <= 1.0) return;
        if (pipe.getLevel() == null) return;

        // intensity 0..1 from temperature, 0..1 from flow
        float heat = (float) Mth.clamp((t - 100.0) / 700.0, 0.0, 1.0);
        float flowK = (float) Mth.clamp(flow / 400.0, 0.0, 1.0);
        float density = Mth.clamp(0.25f + 0.55f * heat + 0.2f * flowK, 0.15f, 1.0f);

        // colour: white-blue wisps -> warm white -> amber/orange glow above 500 C
        float glow = (float) Mth.clamp((t - 450.0) / 350.0, 0.0, 1.0);
        float r = 0.80f + 0.20f * glow;
        float g = 0.88f - 0.33f * glow;
        float bl = 0.95f - 0.75f * glow;
        float alpha = 0.10f + 0.28f * density;

        float time = (pipe.getLevel().getGameTime() % 24000L) + partialTick;
        float speed = 0.012f + 0.03f * flowK + 0.01f * heat;
        long seed = pipe.getBlockPos().asLong();

        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();

        // soft core glow
        float cs = 0.10f + 0.06f * density;
        box(vc, m, 0.5f - cs, 0.5f - cs, 0.5f - cs, 0.5f + cs, 0.5f + cs, 0.5f + cs, r, g, bl, alpha * 0.8f);

        int connected = 0;
        for (Direction d : Direction.values()) {
            if (!HeatPipeBlock.isConnected(state, d)) continue;
            connected++;
            for (int i = 0; i < PUFFS_PER_ARM; i++) {
                float phase = (float) (((seed >> (d.ordinal() * 3)) & 7) / 8.0);
                float p = frac(time * speed + phase + i / (float) PUFFS_PER_ARM);
                // flow outward from the centre; puffs swell and fade along the arm
                float dist = p * 0.5f;
                float size = (0.055f + 0.05f * density) * (0.7f + 0.6f * Mth.sin(p * Mth.PI));
                float a = alpha * Mth.sin(p * Mth.PI);
                float wob = 0.025f * Mth.sin(time * 0.15f + i * 2.1f + d.ordinal());
                float cx = 0.5f + d.getStepX() * dist + (d.getAxis() == Direction.Axis.X ? 0 : wob);
                float cy = 0.5f + d.getStepY() * dist + (d.getAxis() == Direction.Axis.Y ? 0 : wob * 0.6f);
                float cz = 0.5f + d.getStepZ() * dist + (d.getAxis() == Direction.Axis.Z ? 0 : -wob);
                size = Math.min(size, 0.235f);
                box(vc, m, cx - size, cy - size, cz - size, cx + size, cy + size, cz + size, r, g, bl, a);
                if (glow > 0.05f) { // hot inner ember
                    float s2 = size * 0.45f;
                    box(vc, m, cx - s2, cy - s2, cz - s2, cx + s2, cy + s2, cz + s2, 1.0f, 0.55f, 0.15f, a * glow);
                }
            }
        }
        if (connected == 0) { // isolated windowed pipe: swirl inside the core
            float p = frac(time * speed);
            float s = 0.12f * (0.6f + 0.4f * Mth.sin(p * Mth.TWO_PI));
            box(vc, m, 0.5f - s, 0.5f - s, 0.5f - s, 0.5f + s, 0.5f + s, 0.5f + s, r, g, bl, alpha);
        }
    }

    private static float frac(float v) {
        return v - (float) Math.floor(v);
    }

    private static void box(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1,
                            float r, float g, float b, float a) {
        if (a <= 0.003f) return;
        // down
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a);
        // up
        quad(vc, m, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        // north
        quad(vc, m, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, a);
        // south
        quad(vc, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
        // west
        quad(vc, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a);
        // east
        quad(vc, m, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, a);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, float r, float g, float b, float a) {
        vc.addVertex(m, ax, ay, az).setColor(r, g, b, a);
        vc.addVertex(m, bx, by, bz).setColor(r, g, b, a);
        vc.addVertex(m, cx, cy, cz).setColor(r, g, b, a);
        vc.addVertex(m, dx, dy, dz).setColor(r, g, b, a);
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
