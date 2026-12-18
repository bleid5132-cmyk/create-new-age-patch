package com.createnewagepatch.cable.client;

import com.createnewagepatch.CreateNewAgePatch;
import com.createnewagepatch.cable.WallCableBlock;
import com.createnewagepatch.cable.WallCableTier;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;

/**
 * Client-side temporary X-ray outline/glow highlight for hidden (encased) wall cables.
 * Triggered ONLY when: isWearingGoggles && isHiddenCable && isRightClick.
 * Lasts 80 ticks (4.0 seconds), smoothly fading out over the final 15 ticks, then disappears completely.
 */
@EventBusSubscriber(modid = CreateNewAgePatch.MODID, value = Dist.CLIENT)
public final class HiddenCableHighlightClient {
    /** 4.0 seconds at 20 TPS (within the requested 3-5 second window). */
    public static final int HIGHLIGHT_DURATION_TICKS = 80;
    private static final int FADE_TICKS = 15;
    private static final int MAX_BFS_BLOCKS = 64;

    private static final class HighlightEntry {
        int ticksRemaining;
        final WallCableTier tier;

        HighlightEntry(int ticksRemaining, WallCableTier tier) {
            this.ticksRemaining = ticksRemaining;
            this.tier = tier;
        }
    }

    private static final Map<BlockPos, HighlightEntry> ACTIVE = new HashMap<>();

    private HiddenCableHighlightClient() {}

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Player player = event.getEntity();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);

        boolean isRightClick = true;
        boolean isWearingGoggles = GogglesItem.isWearingGoggles(player);
        boolean isHiddenCable = state.getBlock() instanceof WallCableBlock && state.getValue(WallCableBlock.ENCASED);

        if (!isWearingGoggles || !isHiddenCable || !isRightClick) {
            return;
        }

        triggerConnected(level, pos);
    }

    /** Client-side entry point used by {@link WallCableBlock} interaction hooks (either hand, with or without an item). */
    public static void onClientCableInteract(Level level, BlockPos pos, Player player) {
        if (!level.isClientSide) return;
        if (!GogglesItem.isWearingGoggles(player)) return;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof WallCableBlock) || !state.getValue(WallCableBlock.ENCASED)) return;
        triggerConnected(level, pos);
    }

    private static void triggerConnected(Level level, BlockPos origin) {
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(origin.immutable());
        visited.add(origin.immutable());

        while (!queue.isEmpty() && visited.size() <= MAX_BFS_BLOCKS) {
            BlockPos current = queue.poll();
            BlockState st = level.getBlockState(current);
            if (!(st.getBlock() instanceof WallCableBlock cable) || !st.getValue(WallCableBlock.ENCASED)) {
                continue;
            }
            ACTIVE.put(current, new HighlightEntry(HIGHLIGHT_DURATION_TICKS, cable.getTier()));

            for (Direction dir : Direction.values()) {
                BlockPos next = current.relative(dir).immutable();
                if (visited.size() >= MAX_BFS_BLOCKS) break;
                if (visited.contains(next)) continue;
                BlockState nextState = level.getBlockState(next);
                if (nextState.getBlock() instanceof WallCableBlock && nextState.getValue(WallCableBlock.ENCASED)) {
                    visited.add(next);
                    queue.add(next);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            ACTIVE.clear();
            return;
        }
        if (ACTIVE.isEmpty()) return;

        Iterator<Map.Entry<BlockPos, HighlightEntry>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, HighlightEntry> entry = it.next();
            entry.getValue().ticksRemaining--;
            if (entry.getValue().ticksRemaining <= 0) {
                it.remove();
            } else {
                BlockState st = mc.level.getBlockState(entry.getKey());
                if (!(st.getBlock() instanceof WallCableBlock) || !st.getValue(WallCableBlock.ENCASED)) {
                    it.remove();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            ACTIVE.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        // NOTE: do NOT use Stage.AFTER_LEVEL here. In NeoForge 1.21.1 GameRenderer.renderLevel fires AFTER_LEVEL with a
        // NULL PoseStack (and after LevelRenderer popped the camera model-view matrix), so event.getPoseStack()
        // threw a NullPointerException every frame and nothing was ever drawn. AFTER_PARTICLES provides the level
        // PoseStack while the camera transform is still applied.
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (!GogglesItem.isWearingGoggles(mc.player)) return;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        if (poseStack == null) {
            // Defensive: rebuild the camera-relative transform from the stage's model-view matrix.
            poseStack = new PoseStack();
            poseStack.mulPose(event.getModelViewMatrix());
        }
        // Draw onto the main framebuffer (with Fabulous graphics the particles target may be bound here).
        mc.getMainRenderTarget().bindWrite(false);
        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f matrix = poseStack.last().pose();

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // 1. Translucent X-ray inner conduit glow core
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder quads = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean hasQuads = false;
        for (Map.Entry<BlockPos, HighlightEntry> entry : ACTIVE.entrySet()) {
            BlockPos pos = entry.getKey();
            HighlightEntry data = entry.getValue();
            float fade = data.ticksRemaining < FADE_TICKS ? (data.ticksRemaining / (float) FADE_TICKS) : 1.0F;
            int rgb = data.tier.getHighlightColor();
            float r = ((rgb >> 16) & 0xFF) / 255.0F;
            float g = ((rgb >> 8) & 0xFF) / 255.0F;
            float b = (rgb & 0xFF) / 255.0F;
            float a = 0.28F * fade;

            float x0 = pos.getX() + 0.34F;
            float y0 = pos.getY() + 0.34F;
            float z0 = pos.getZ() + 0.34F;
            float x1 = pos.getX() + 0.66F;
            float y1 = pos.getY() + 0.66F;
            float z1 = pos.getZ() + 0.66F;
            addFilledBox(quads, matrix, x0, y0, z0, x1, y1, z1, r, g, b, a);
            hasQuads = true;
        }
        if (hasQuads) {
            RenderSystem.disableCull();
            BufferUploader.drawWithShader(quads.buildOrThrow());
            RenderSystem.enableCull();
        }

        // 2. Crisp X-ray wireframe outline around each hidden cable block + conduit axis lines
        RenderSystem.lineWidth(2.5F);
        BufferBuilder lines = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        boolean hasLines = false;
        for (Map.Entry<BlockPos, HighlightEntry> entry : ACTIVE.entrySet()) {
            BlockPos pos = entry.getKey();
            HighlightEntry data = entry.getValue();
            float fade = data.ticksRemaining < FADE_TICKS ? (data.ticksRemaining / (float) FADE_TICKS) : 1.0F;

            int primary = data.tier.getPrimaryColor();
            float pr = ((primary >> 16) & 0xFF) / 255.0F;
            float pg = ((primary >> 8) & 0xFF) / 255.0F;
            float pb = (primary & 0xFF) / 255.0F;
            float pa = 0.95F * fade;

            // Outer block outline (slightly inset for clean seams)
            addWireBox(lines, matrix,
                    pos.getX() + 0.02F, pos.getY() + 0.02F, pos.getZ() + 0.02F,
                    pos.getX() + 0.98F, pos.getY() + 0.98F, pos.getZ() + 0.98F,
                    pr, pg, pb, pa);

            // Inner conduit axis lines showing exact routing inside the wall
            int hi = data.tier.getHighlightColor();
            float hr = ((hi >> 16) & 0xFF) / 255.0F;
            float hg = ((hi >> 8) & 0xFF) / 255.0F;
            float hb = (hi & 0xFF) / 255.0F;

            BlockState st = mc.level.getBlockState(pos);
            float cx = pos.getX() + 0.5F;
            float cy = pos.getY() + 0.5F;
            float cz = pos.getZ() + 0.5F;
            if (st.getBlock() instanceof WallCableBlock) {
                for (Direction dir : Direction.values()) {
                    if (st.getValue(WallCableBlock.propertyFor(dir))) {
                        addLine(lines, matrix, cx, cy, cz,
                                cx + dir.getStepX() * 0.5F,
                                cy + dir.getStepY() * 0.5F,
                                cz + dir.getStepZ() * 0.5F,
                                hr, hg, hb, pa);
                    }
                }
            }
            hasLines = true;
        }
        if (hasLines) {
            BufferUploader.drawWithShader(lines.buildOrThrow());
        }

        RenderSystem.lineWidth(1.0F);
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        poseStack.popPose();
    }

    private static void addLine(BufferBuilder bb, Matrix4f m, float x0, float y0, float z0,
                                float x1, float y1, float z1, float r, float g, float b, float a) {
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
    }

    private static void addWireBox(BufferBuilder bb, Matrix4f m, float x0, float y0, float z0,
                                   float x1, float y1, float z1, float r, float g, float b, float a) {
        // Bottom face
        addLine(bb, m, x0, y0, z0, x1, y0, z0, r, g, b, a);
        addLine(bb, m, x1, y0, z0, x1, y0, z1, r, g, b, a);
        addLine(bb, m, x1, y0, z1, x0, y0, z1, r, g, b, a);
        addLine(bb, m, x0, y0, z1, x0, y0, z0, r, g, b, a);
        // Top face
        addLine(bb, m, x0, y1, z0, x1, y1, z0, r, g, b, a);
        addLine(bb, m, x1, y1, z0, x1, y1, z1, r, g, b, a);
        addLine(bb, m, x1, y1, z1, x0, y1, z1, r, g, b, a);
        addLine(bb, m, x0, y1, z1, x0, y1, z0, r, g, b, a);
        // Vertical edges
        addLine(bb, m, x0, y0, z0, x0, y1, z0, r, g, b, a);
        addLine(bb, m, x1, y0, z0, x1, y1, z0, r, g, b, a);
        addLine(bb, m, x1, y0, z1, x1, y1, z1, r, g, b, a);
        addLine(bb, m, x0, y0, z1, x0, y1, z1, r, g, b, a);
    }

    private static void addFilledBox(BufferBuilder bb, Matrix4f m, float x0, float y0, float z0,
                                     float x1, float y1, float z1, float r, float g, float b, float a) {
        // Down
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y0, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y0, z1).setColor(r, g, b, a);
        // Up
        bb.addVertex(m, x0, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z0).setColor(r, g, b, a);
        // North
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y0, z0).setColor(r, g, b, a);
        // South
        bb.addVertex(m, x1, y0, z1).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y0, z1).setColor(r, g, b, a);
        // West
        bb.addVertex(m, x0, y0, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x0, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        // East
        bb.addVertex(m, x1, y0, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z0).setColor(r, g, b, a);
        bb.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        bb.addVertex(m, x1, y0, z1).setColor(r, g, b, a);
    }
}
