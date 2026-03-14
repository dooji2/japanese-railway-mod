package com.dooji.jrm.client.render;

import com.dooji.jrm.Constants;
import com.dooji.jrm.util.JRMRenderUtil;
import com.dooji.jrm.rail.block.SpeedLimitSignBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.joml.Matrix4f;

import java.util.function.Function;

public class SpeedLimitSignBlockEntityRenderer implements BlockEntityRenderer<SpeedLimitSignBlockEntity> {
    private static final ResourceLocation unlimitedTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "block/unlimited");

    public SpeedLimitSignBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(SpeedLimitSignBlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(0.5, 0, 0.5);

        renderPole(poseStack, buffers, packedLight, packedOverlay);

        poseStack.translate(0, 0.6, 0);
        renderSignBox(blockEntity, poseStack, buffers, packedLight, packedOverlay);

        poseStack.popPose();
    }

    private void renderPole(PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        VertexConsumer buffer = buffers.getBuffer(RenderType.entitySolid(TextureAtlas.LOCATION_BLOCKS));
        TextureAtlasSprite sprite = getSprite(Blocks.GRAY_CONCRETE);
        PoseStack.Pose pose = poseStack.last();
        float radius = 0.03125f;
        float height = 0.6f;
        int segments = 12;

        for (int i = 0; i < segments; i++) {
            float t0 = (float) i / segments;
            float t1 = (float) (i + 1) / segments;
            float angle1 = (float) (t0 * 2 * Math.PI);
            float angle2 = (float) (t1 * 2 * Math.PI);
            float x1 = Mth.cos(angle1) * radius;
            float z1 = Mth.sin(angle1) * radius;
            float x2 = Mth.cos(angle2) * radius;
            float z2 = Mth.sin(angle2) * radius;

            float nx = Mth.cos((angle1 + angle2) * 0.5f);
            float nz = Mth.sin((angle1 + angle2) * 0.5f);
            JRMRenderUtil.addQuad(
                    buffer, pose, sprite, x1,
                    0, z1, x2, 0,
                    z2, x2, height, z2,
                    x1, height, z1, nx,
                    0.0f, nz, t0, 0.0f,
                    t1, 1.0f, packedLight, packedOverlay
            );
        }

        float u0 = sprite.getU0();
        float v0 = sprite.getV0();
        float u1 = sprite.getU1();
        float v1 = sprite.getV1();
        float nx = 0.0f;
        float ny = 1.0f;
        float nz = 0.0f;
        for (int i = 0; i < segments; i++) {
            float t0 = (float) i / segments;
            float t1 = (float) (i + 1) / segments;
            float angle1 = (float) (t0 * 2 * Math.PI);
            float angle2 = (float) (t1 * 2 * Math.PI);
            float x1 = Mth.cos(angle1) * radius;
            float z1 = Mth.sin(angle1) * radius;
            float x2 = Mth.cos(angle2) * radius;
            float z2 = Mth.sin(angle2) * radius;
            JRMRenderUtil.addTriangle(
                    buffer, pose, 0.0f, height,
                    0.0f, x2, height, z2,
                    x1, height, z1, u0,
                    v0, u1, v1, u1,
                    v1, nx, ny, nz,
                    packedLight, packedOverlay
            );
        }

        nx = 0.0f;
        ny = -1.0f;
        nz = 0.0f;
        for (int i = 0; i < segments; i++) {
            float t0 = (float) i / segments;
            float t1 = (float) (i + 1) / segments;
            float angle1 = (float) (t0 * 2 * Math.PI);
            float angle2 = (float) (t1 * 2 * Math.PI);
            float x1 = Mth.cos(angle1) * radius;
            float z1 = Mth.sin(angle1) * radius;
            float x2 = Mth.cos(angle2) * radius;
            float z2 = Mth.sin(angle2) * radius;
            JRMRenderUtil.addTriangle(
                    buffer, pose, 0.0f, 0.0f,
                    0.0f, x1, 0.0f, z1,
                    x2, 0.0f, z2, u0,
                    v0, u1, v1, u1,
                    v1, nx, ny, nz,
                    packedLight, packedOverlay
            );
        }
    }

    private void renderSignBox(SpeedLimitSignBlockEntity blockEntity, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        float size = 0.25f;
        float thickness = 0.05f;

        float yaw = blockEntity.getPlacementYaw();

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));

        VertexConsumer solidBuffer = buffers.getBuffer(RenderType.entitySolid(TextureAtlas.LOCATION_BLOCKS));
        VertexConsumer cutoutBuffer = buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        TextureAtlasSprite white = getSprite(Blocks.WHITE_CONCRETE);
        TextureAtlasSprite gray = getSprite(Blocks.GRAY_CONCRETE);
        int speedLimit = blockEntity.getSpeedLimit();

        poseStack.pushPose();
        poseStack.translate(0, 0, thickness);
        JRMRenderUtil.addQuad(
                solidBuffer, poseStack.last(), white, -size,
                -size, 0, size, -size,
                0, size, size, 0,
                -size, size, 0, 0.0f,
                0.0f, 1.0f, 0.0f, 0.0f,
                1.0f, 1.0f, packedLight, packedOverlay
        );

        if (speedLimit == 0) {
            renderUnlimitedSymbol(cutoutBuffer, poseStack, packedLight, packedOverlay);
        } else {
            renderText(poseStack, buffers, String.valueOf(speedLimit), packedLight);
        }

        poseStack.popPose();

        poseStack.pushPose();
        poseStack.translate(0, 0, -thickness);
        poseStack.mulPose(Axis.YP.rotationDegrees(180));
        JRMRenderUtil.addQuad(
                solidBuffer, poseStack.last(), white, -size,
                -size, 0, size, -size,
                0, size, size, 0,
                -size, size, 0, 0.0f,
                0.0f, -1.0f, 0.0f, 0.0f,
                1.0f, 1.0f, packedLight, packedOverlay
        );

        if (speedLimit == 0) {
            renderUnlimitedSymbol(cutoutBuffer, poseStack, packedLight, packedOverlay);
        } else {
            renderText(poseStack, buffers, String.valueOf(speedLimit), packedLight);
        }

        poseStack.popPose();

        JRMRenderUtil.addQuad(
                solidBuffer, poseStack.last(), gray, -size,
                size, -thickness, size, size,
                -thickness, size, size, thickness,
                -size, size, thickness, 0.0f,
                1.0f, 0.0f, 0.0f, 0.0f,
                1.0f, 1.0f, packedLight, packedOverlay
        );

        JRMRenderUtil.addQuad(
                solidBuffer, poseStack.last(), gray, -size,
                -size, thickness, size, -size,
                thickness, size, -size, -thickness,
                -size, -size, -thickness, 0.0f,
                -1.0f, 0.0f, 0.0f, 0.0f,
                1.0f, 1.0f, packedLight, packedOverlay
        );

        JRMRenderUtil.addQuad(
                solidBuffer, poseStack.last(), gray, -size,
                -size, thickness, -size, -size,
                -thickness, -size, size, -thickness,
                -size, size, thickness, -1.0f,
                0.0f, 0.0f, 0.0f, 0.0f,
                1.0f, 1.0f, packedLight, packedOverlay
        );

        JRMRenderUtil.addQuad(
                solidBuffer, poseStack.last(), gray, size,
                -size, -thickness, size, -size,
                thickness, size, size, thickness,
                size, size, -thickness, 1.0f,
                0.0f, 0.0f, 0.0f, 0.0f,
                1.0f, 1.0f, packedLight, packedOverlay
        );

        poseStack.popPose();
    }

    private void renderText(PoseStack poseStack, MultiBufferSource buffers, String text, int packedLight) {
        Font font = Minecraft.getInstance().font;
        poseStack.pushPose();
        poseStack.translate(0, 0, 0.001f);
        float scale = 0.035f;
        poseStack.scale(scale, -scale, scale);
        int width = font.width(text);
        font.drawInBatch(text, -width / 2f, -4, 0xFF000000, false, poseStack.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, packedLight);
        poseStack.popPose();
    }

    private void renderUnlimitedSymbol(VertexConsumer buffer, PoseStack poseStack, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(0, 0, 0.001f);
        float size = 0.25f;
        TextureAtlasSprite sprite = getSprite(unlimitedTexture);
        float u0 = sprite.getU0();
        float v0 = sprite.getV0();
        float u1 = sprite.getU1();
        float v1 = sprite.getV1();
        Matrix4f matrix = poseStack.last().pose();
        buffer.addVertex(matrix, -size, -size, 0).setColor(255, 255, 255, 255).setUv(u0, v1)
                .setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        buffer.addVertex(matrix, size, -size, 0).setColor(255, 255, 255, 255).setUv(u1, v1)
                .setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        buffer.addVertex(matrix, size, size, 0).setColor(255, 255, 255, 255).setUv(u1, v0)
                .setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        buffer.addVertex(matrix, -size, size, 0).setColor(255, 255, 255, 255).setUv(u0, v0)
                .setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        poseStack.popPose();
    }

    private TextureAtlasSprite getSprite(Block block) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(block.defaultBlockState()).getParticleIcon();
    }

    private TextureAtlasSprite getSprite(ResourceLocation location) {
        Function<ResourceLocation, TextureAtlasSprite> atlas = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        return atlas.apply(location);
    }
}
