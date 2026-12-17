package com.fissioncore.client;

import com.fissioncore.block.ReactorBlock;
import com.fissioncore.blockentity.ReactorBlockEntity;
import com.fissioncore.multiblock.ReactorPhysics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/** Live rod/core temperature drawn on the controller's CRT (front face, follows FACING, full-bright). */
public class ReactorControllerRenderer implements BlockEntityRenderer<ReactorBlockEntity> {
    /** CRT element of the controller model: x 3.5..12.5, y 8.5..13, front at z = -0.6 px. */
    private static final float SCREEN_CENTER_Y = 10.75F / 16F - 0.5F;
    private static final float SCREEN_FRONT = 0.5F + 0.66F / 16F;
    private static final float SCREEN_WIDTH = 8.2F / 16F;

    private final Font font;

    public ReactorControllerRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    public static int color(double t) {
        if (t >= ReactorPhysics.CRITICAL) return 0xFFFF3B30;
        if (t >= ReactorPhysics.AUTO_SCRAM) return 0xFFFFB000;
        return 0xFF39FF14;
    }

    @Override
    public void render(ReactorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ReactorBlock)) return;
        Direction facing = state.getValue(ReactorBlock.FACING);
        double rod = be.getRodTemperature();
        double core = be.getTemperature();
        String line1 = "ROD " + Math.round(rod) + "\u00B0C";
        String line2;
        int color2;
        if (be.isScram()) {
            line2 = "SCRAM " + Math.round(core) + "\u00B0";
            color2 = 0xFFFF3B30;
        } else if (!be.isFormed()) {
            line2 = "INVALID";
            color2 = 0xFFFF3B30;
        } else if (be.isRunning()) {
            line2 = "ON " + Math.round(core) + "\u00B0C";
            color2 = color(core);
        } else {
            line2 = "STOP " + Math.round(core) + "\u00B0C";
            color2 = 0xFFB0B8C0;
        }
        float w = Math.max(font.width(line1), font.width(line2));
        float scale = Math.min(1F / 96F, SCREEN_WIDTH / Math.max(1F, w));

        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(0.0, SCREEN_CENTER_Y, SCREEN_FRONT);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(line1, -font.width(line1) / 2F, -9F, color(rod), false, pose.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(line2, -font.width(line2) / 2F, 1F, color2, false, pose.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
