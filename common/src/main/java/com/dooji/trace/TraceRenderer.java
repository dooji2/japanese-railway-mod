package com.dooji.trace;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

public final class TraceRenderer {
    private TraceRenderer() {
    }

    public static Vec2 render(GuiGraphics guiGraphics, TraceScene scene, int x, int y, int width, int height, Vec3 cameraFocus, float cameraZoom) {
        guiGraphics.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();

        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(x + width / 2.0f, y + height / 2.0f + 16, 200.0f);
        float scale = scene.sceneScale(width, height) * cameraZoom;
        poseStack.scale(scale, -scale, scale);
        poseStack.mulPose(Axis.XP.rotationDegrees(35));
        poseStack.mulPose(Axis.YP.rotationDegrees(-35));
        poseStack.translate(-cameraFocus.x, -cameraFocus.y, -cameraFocus.z);

        Lighting.setupFor3DItems();
        scene.render(guiGraphics);
        for (TraceScene.SceneBlock block : scene.blocks()) {
            if (block.time() <= scene.time()) {
                if (block.state().getBlock() instanceof EntityBlock) {
                    scene.renderEntityBlock(guiGraphics, block);
                } else {
                    renderBlock(guiGraphics, block.blockPos(), block.state());
                }
            }
        }
        Vector3f target = poseStack.last().pose().transformPosition((float) scene.currentTarget().x, (float) scene.currentTarget().y, (float) scene.currentTarget().z, new Vector3f());
        guiGraphics.bufferSource().endBatch();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);

        poseStack.popPose();
        return new Vec2(target.x, target.y);
    }

    private static void renderBlock(GuiGraphics guiGraphics, BlockPos blockPos, BlockState state) {
        PoseStack poseStack = guiGraphics.pose();
        poseStack.pushPose();
        poseStack.translate(blockPos.getX(), blockPos.getY(), blockPos.getZ());
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                state,
                poseStack,
                guiGraphics.bufferSource(),
                LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY
        );
        poseStack.popPose();
    }
}
