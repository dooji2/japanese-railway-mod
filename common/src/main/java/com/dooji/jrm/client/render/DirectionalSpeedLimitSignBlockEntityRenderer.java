package com.dooji.jrm.client.render;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.model.ObjBlockModelRegistry;
import com.dooji.jrm.client.model.TracksideModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.script.TracksideScriptRuntime;
import com.dooji.jrm.rail.block.DirectionalSpeedLimitSignBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

public class DirectionalSpeedLimitSignBlockEntityRenderer implements BlockEntityRenderer<DirectionalSpeedLimitSignBlockEntity> {
    public DirectionalSpeedLimitSignBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DirectionalSpeedLimitSignBlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        TracksideModelRegistry.TracksideModel tracksideModel = TracksideModelRegistry.get(blockEntity.getBlockState(), blockEntity.tracksideModelId());
        ObjModel model = tracksideModel != null ? tracksideModel.model() : ObjBlockModelRegistry.get(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "sign_speed"));
        if (model == null) {
            return;
        }

        float yaw = blockEntity.getPlacementYaw();
        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));

        ObjModel.Bounds anchorBounds = model.resolveAnchorBounds(tracksideModel != null ? tracksideModel.anchorPartPrefix() : "pole");
        double scale = 1.0;
        double offsetX = -(anchorBounds.minX() + anchorBounds.maxX()) * 0.5;
        double offsetY = -anchorBounds.minY();
        double offsetZ = -(anchorBounds.minZ() + anchorBounds.maxZ()) * 0.5;

        poseStack.translate(offsetX, offsetY, offsetZ);
        poseStack.scale((float) scale, (float) scale, (float) scale);

        if (tracksideModel != null) {
            ObjRenderer.renderOptimized(model, poseStack, buffers, packedLight, packedOverlay, TracksideScriptRuntime.renderOptions(blockEntity, tracksideModel));
        } else {
            ObjRenderer.renderOptimized(model, poseStack, buffers, packedLight, packedOverlay, ObjRenderer.ObjRenderOptions.builder()
                    .backfaceCulling(true)
                    .build());
            ObjModel.Bounds face = model.partBounds().get("Cube.001");
            if (face == null) {
                face = model.bounds();
            }

            renderOverlay(blockEntity, face, poseStack, buffers, packedLight, packedOverlay);
            renderSpeedText(blockEntity.getSpeedLimit(), face, poseStack, buffers, packedLight, packedOverlay);
        }

        poseStack.popPose();
    }

    private static void renderOverlay(DirectionalSpeedLimitSignBlockEntity blockEntity, ObjModel.Bounds face, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        String overlayId = blockEntity.getOverlayId();
        if (overlayId.isEmpty()) {
            return;
        }

        ResourceLocation texture = ResourceLocation.tryParse(overlayId);
        if (texture == null || Minecraft.getInstance().getResourceManager().getResource(texture).isEmpty()) {
            return;
        }

        renderFace(texture, (float) face.minX(), (float) face.maxX(), (float) face.minY(), (float) face.maxY(),
                (float) face.maxZ() + 0.0005f, poseStack, buffers, packedLight, packedOverlay);
    }

    private static void renderSpeedText(int speedLimit, ObjModel.Bounds face, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (speedLimit == 0) {
            ResourceLocation texture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/block/unlimited.png");
            renderFace(texture, (float) face.minX(), (float) face.maxX(), (float) face.minY(), (float) face.maxY(),
                    (float) face.maxZ() + 0.001f, poseStack, buffers, packedLight, packedOverlay);
            return;
        }

        int textureWidth = (int) Math.round(512 * face.sizeX() / face.sizeY());
        ResourceLocation texture = RailwayPidsRenderHelper.textTexture(Integer.toString(speedLimit), 0x00000000, 0xFF000000, false, 0.9, 1.05, textureWidth, 512);
        float insetX = (float) (face.sizeX() * 0.03);
        float insetY = (float) (face.sizeY() * 0.03);
        renderFace(texture, (float) face.minX() + insetX, (float) face.maxX() - insetX,
                (float) face.minY() + insetY, (float) face.maxY() - insetY,
                (float) face.maxZ() + 0.001f, poseStack, buffers, packedLight, packedOverlay);
    }

    private static void renderFace(ResourceLocation texture, float minX, float maxX, float minY, float maxY, float frontZ, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutout(texture));
        consumer.addVertex(matrix, minX, minY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, minY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, maxY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, minX, maxY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
    }
}
