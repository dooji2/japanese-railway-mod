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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;

import java.util.Map;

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
            renderOverlay(blockEntity, model, poseStack, buffers, packedLight, packedOverlay);
            renderSpeedText(blockEntity, model, poseStack, buffers, packedLight, packedOverlay);
        }

        poseStack.popPose();
    }

    private static void renderOverlay(DirectionalSpeedLimitSignBlockEntity blockEntity, ObjModel model, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        String overlayId = blockEntity.getOverlayId();
        if (overlayId.isEmpty()) {
            return;
        }

        ResourceLocation texture = ResourceLocation.tryParse(overlayId);
        if (texture == null || Minecraft.getInstance().getResourceManager().getResource(texture).isEmpty()) {
            return;
        }

        ObjModel.Bounds face = model.partBounds().get("Cube.001");
        if (face == null) {
            face = model.bounds();
        }

        float insetX = (float) (face.sizeX() * 0.01);
        float insetY = (float) (face.sizeY() * 0.01);
        float minX = (float) face.minX() + insetX;
        float maxX = (float) face.maxX() - insetX;
        float minY = (float) face.minY() + insetY;
        float maxY = (float) face.maxY() - insetY;
        float frontZ = (float) face.maxZ() + 0.0005f;
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutout(texture));
        consumer.addVertex(matrix, minX, minY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, minY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, maxY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, minX, maxY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
    }

    private static void renderSpeedText(DirectionalSpeedLimitSignBlockEntity blockEntity, ObjModel model, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        Map<String, ObjModel.Bounds> parts = model.partBounds();
        ObjModel.Bounds face = parts.get("Cube.001");
        if (face == null) {
            face = model.bounds();
        }

        double centerX = (face.minX() + face.maxX()) * 0.5;
        double centerY = (face.minY() + face.maxY()) * 0.5;
        double frontZ = face.maxZ();

        int speedLimit = blockEntity.getSpeedLimit();
        poseStack.pushPose();
        poseStack.translate(centerX, centerY, frontZ + 0.001);
        if (speedLimit == 0) {
            renderUnlimitedSymbol(buffers, poseStack, packedLight, packedOverlay, face);
        } else {
            ResourceLocation texture = RailwayPidsRenderHelper.textTexture(Integer.toString(speedLimit), 0x00000000, 0xFF000000, false, 0.78, 0.78, 512, 512);
            float size = (float) (Math.min(face.sizeX(), face.sizeY()) * 0.94);
            float halfSize = size * 0.5f;
            Matrix4f matrix = poseStack.last().pose();
            VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(texture));
            consumer.addVertex(matrix, -halfSize, -halfSize, 0.0f).setColor(255, 255, 255, 255).setUv(0.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
            consumer.addVertex(matrix, halfSize, -halfSize, 0.0f).setColor(255, 255, 255, 255).setUv(1.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
            consumer.addVertex(matrix, halfSize, halfSize, 0.0f).setColor(255, 255, 255, 255).setUv(1.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
            consumer.addVertex(matrix, -halfSize, halfSize, 0.0f).setColor(255, 255, 255, 255).setUv(0.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        }
        
        poseStack.popPose();
    }

    private static void renderUnlimitedSymbol(MultiBufferSource buffers, PoseStack poseStack, int packedLight, int packedOverlay, ObjModel.Bounds face) {
        TextureAtlasSprite sprite = getSprite(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "block/unlimited"));
        double size = Math.min(face.sizeX(), face.sizeY()) * 0.4;
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        buffer.addVertex(matrix, (float) -size, (float) -size, 0).setColor(255, 255, 255, 255)
                .setUv(sprite.getU0(), sprite.getV1()).setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        buffer.addVertex(matrix, (float) size, (float) -size, 0).setColor(255, 255, 255, 255)
                .setUv(sprite.getU1(), sprite.getV1()).setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        buffer.addVertex(matrix, (float) size, (float) size, 0).setColor(255, 255, 255, 255)
                .setUv(sprite.getU1(), sprite.getV0()).setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        buffer.addVertex(matrix, (float) -size, (float) size, 0).setColor(255, 255, 255, 255)
                .setUv(sprite.getU0(), sprite.getV0()).setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
    }

    private static TextureAtlasSprite getSprite(ResourceLocation location) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(location);
    }
}
