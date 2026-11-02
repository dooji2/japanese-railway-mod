package com.dooji.jrm.client.render;

import com.dooji.jrm.client.model.ObjBlockModelRegistry;
import com.dooji.jrm.client.model.PidsModelRegistry;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.model.TracksideModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.client.script.RailwayPidsDisplay;
import com.dooji.jrm.client.script.TracksideScriptRuntime;
import com.dooji.jrm.obj.ObjModelBlock;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.registry.JRMBlocks;
import com.dooji.jrm.rail.RailAnchor;
import com.dooji.jrm.rail.RailClientSegmentCache;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentRegistry;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.speed.SpeedLimitMarker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class ObjModelBlockEntityRenderer implements BlockEntityRenderer<ObjModelBlockEntity> {
    public ObjModelBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(ObjModelBlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        renderBlockEntity(blockEntity, partialTick, poseStack, buffers, packedLight, packedOverlay);
    }

    public static void renderSceneBlock(ObjModelBlockEntity blockEntity, PoseStack poseStack, MultiBufferSource buffers) {
        renderBlockEntity(blockEntity, 0.0f, poseStack, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
    }

    private static void renderBlockEntity(ObjModelBlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (blockEntity.getModelId() == null) {
            return;
        }

        PidsModelRegistry.PidsModel pidsModel = blockEntity.isRailwayPids() ? PidsModelRegistry.get(blockEntity.railwayPidsModelId()) : null;
        TracksideModelRegistry.TracksideModel tracksideModel = TracksideModelRegistry.get(blockEntity.getBlockState(), blockEntity.tracksideModelId());
        ObjModel model;
        if (pidsModel != null) {
            model = pidsModel.model();
        } else if (tracksideModel != null) {
            model = tracksideModel.model();
        } else {
            model = ObjBlockModelRegistry.get(blockEntity.getModelId());
        }

        if (model == null) {
            return;
        }

        if (!(blockEntity.getBlockState().getBlock() instanceof ObjModelBlock modelBlock)) {
            return;
        }

        float placementYaw = blockEntity.getPlacementYaw();
        float yaw = placementYaw;
        Vec3 origin = new Vec3(0.5, 0.0, 0.5);
        RailAnchor railAnchor = blockEntity.getRailAnchor();
        if (railAnchor != null) {
            RailSegment railSegment = railAnchor.railSegment();
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            RailGeometry.RailSample sample = railTrace.sampleAtDistance(railAnchor.distanceAlong(), RailNodeBlockEntity.getSegmentCant(blockEntity.getLevel(), railSegment));
            Vec3 position = sample.position();
            Vec3 tangent = sample.tangent();
            Vec3 horizontalTangent = new Vec3(tangent.x, 0.0, tangent.z);
            if (horizontalTangent.lengthSqr() > 1e-9) {
                yaw = (float) (-Math.atan2(horizontalTangent.x, horizontalTangent.z) * Mth.RAD_TO_DEG);
                if (modelBlock == JRMBlocks.atsPBeacon || modelBlock == JRMBlocks.atsPStopBeacon) {
                    int direction = RailSegmentRegistry.computeSignDirection(railSegment, tangent, placementYaw);
                    boolean forwardNormalized = RailSegmentRegistry.normalizedDirection(railSegment, true);
                    if ((direction == SpeedLimitMarker.directionForward) != forwardNormalized) {
                        yaw += 180.0f;
                    }
                }
            }

            RailModelRegistry.RailModel railModel = RailModelRegistry.get(RailClientSegmentCache.getModelId(blockEntity.getLevel(), railSegment));
            double componentHeight = railModel != null ? railModel.componentHeight() : 0.0;
            BlockPos blockPos = blockEntity.getBlockPos();
            origin = new Vec3(position.x - blockPos.getX(), position.y - blockPos.getY() + componentHeight, position.z - blockPos.getZ());
        }

        Vec3 standingSignFenceNudge = Vec3.ZERO;
        if (blockEntity.getBlockState().getBlock() == JRMBlocks.sign1
                && blockEntity.getAttachFace() == ObjModelBlockEntity.AttachFace.FLOOR
                && blockEntity.getLevel() != null) {
            Direction backward = blockEntity.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
            Direction forward = backward.getOpposite();
            BlockState backState = blockEntity.getLevel().getBlockState(blockEntity.getBlockPos().relative(backward));
            if (backState.getBlock() == JRMBlocks.stationFenceCorner
                    || backState.getBlock() == JRMBlocks.stationFence
                    && backState.getValue(BlockStateProperties.HORIZONTAL_FACING) == forward) {
                standingSignFenceNudge = Vec3.atLowerCornerOf(backward.getNormal()).scale(19.0 / 16.0);
            }
        }

        poseStack.pushPose();
        poseStack.translate(origin.x + standingSignFenceNudge.x, origin.y + standingSignFenceNudge.y, origin.z + standingSignFenceNudge.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
        renderModel(model, pidsModel, tracksideModel, blockEntity, modelBlock, partialTick, poseStack, buffers, packedLight, packedOverlay);
        poseStack.popPose();
    }

    private static void renderModel(
            ObjModel model, PidsModelRegistry.PidsModel pidsModel, TracksideModelRegistry.TracksideModel tracksideModel, ObjModelBlockEntity blockEntity,
            ObjModelBlock modelBlock, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay
    ) {
        ObjModel.Bounds modelBounds = model.bounds();
        ObjModel.Bounds anchorBounds = model.resolveAnchorBounds(tracksideModel != null ? tracksideModel.anchorPartPrefix() : modelBlock.getAnchorPartPrefix());
        double sizeX = Math.max(modelBounds.sizeX(), 1e-6);
        double sizeY = Math.max(modelBounds.sizeY(), 1e-6);
        double sizeZ = Math.max(modelBounds.sizeZ(), 1e-6);
        double scale = modelBlock.isAutoFitToBlock() ? (1.0 / Math.max(sizeX, Math.max(sizeY, sizeZ))) * modelBlock.getModelScale() : modelBlock.getModelScale();
        double offsetX = -(anchorBounds.minX() + anchorBounds.maxX()) * 0.5;
        double offsetY = modelBlock.isAnchorToFloor() ? -anchorBounds.minY() : -(anchorBounds.minY() + anchorBounds.maxY()) * 0.5;
        double offsetZ = -(anchorBounds.minZ() + anchorBounds.maxZ()) * 0.5;

        if (modelBlock.placementMode() == ObjModelBlock.PlacementMode.SNAP_ATTACHMENT) {
            switch (blockEntity.getAttachFace()) {
                case FLOOR -> {
                    offsetY = -anchorBounds.minY();
                    offsetZ = -(anchorBounds.minZ() + anchorBounds.maxZ()) * 0.5;
                }
                
                case CEILING -> {
                    offsetY = (ceilingSurfaceY(blockEntity) / scale) - anchorBounds.maxY();
                    offsetZ = -(anchorBounds.minZ() + anchorBounds.maxZ()) * 0.5;
                }

                case WALL -> {
                    offsetY = (0.5 / scale) - (anchorBounds.minY() + anchorBounds.maxY()) * 0.5;
                    offsetZ = (-0.5 / scale) - anchorBounds.minZ() + (0.001 / scale);
                }
            }
        }

        poseStack.translate(offsetX, offsetY, offsetZ);
        poseStack.scale((float) scale, (float) scale, (float) scale);

        if (pidsModel != null && pidsModel.script() != null) {
            ObjRenderer.renderOptimized(model, poseStack, buffer, packedLight, packedOverlay, RailwayPidsDisplay.renderOptions(blockEntity, pidsModel));
            return;
        }

        if (tracksideModel != null) {
            ObjRenderer.renderOptimized(model, poseStack, buffer, packedLight, packedOverlay, TracksideScriptRuntime.renderOptions(blockEntity, tracksideModel, partialTick));
            return;
        }

        Map<String, Integer> ledTints = buildLedTints(model, blockEntity);
        Map<String, ObjTransform> transforms = new HashMap<>(blockEntity.buildPartTransforms(model, partialTick));
        Map<String, Integer> emissiveTints = buildLedEmissiveTints(model, blockEntity);
        Set<String> fullBrightMaterials = blockEntity.getBlockState().getBlock() == JRMBlocks.fluorescentLightCeiling
                && blockEntity.getBlockState().getValue(BlockStateProperties.LIT)
                ? Set.of("light")
                : Set.of();

        ObjRenderer.renderOptimized(model, poseStack, buffer, packedLight, packedOverlay, ObjRenderer.ObjRenderOptions.builder()
                .backfaceCulling(true)
                .tints(ledTints)
                .transforms(transforms)
                .fullBrightMaterials(fullBrightMaterials)
                .build());

        if (!emissiveTints.isEmpty()) {
            int fullBright = LightTexture.FULL_BRIGHT;
            Set<String> emissiveParts = emissiveTints.keySet();
            ObjRenderer.renderOptimized(model, poseStack, buffer, fullBright, packedOverlay, ObjRenderer.ObjRenderOptions.builder()
                    .backfaceCulling(true)
                    .tints(emissiveTints)
                    .includeParts(emissiveParts)
                    .transforms(transforms)
                    .build());
        }

        renderStationSignOverlay(model, blockEntity, poseStack, buffer, packedLight, packedOverlay);
        renderRailwaySignOverlay(model, blockEntity, poseStack, buffer, packedLight, packedOverlay);
        renderRailwayPidsOverlay(model, blockEntity, poseStack, buffer, packedLight, packedOverlay);
        RailwayPidsRenderHelper.render(model, blockEntity, poseStack, buffer, packedLight, packedOverlay);
    }

    private static Map<String, Integer> buildLedTints(ObjModel model, ObjModelBlockEntity entity) {
        if (!entity.hasLeds()) {
            return Map.of();
        }

        Map<String, Integer> tints = new HashMap<>();
        for (Map.Entry<String, ObjModel.Bounds> entry : model.partBounds().entrySet()) {
            String part = entry.getKey();
            for (Map.Entry<String, Integer> led : entity.getLedColors().entrySet()) {
                String ledName = led.getKey();
                if (!part.startsWith(ledName)) {
                    continue;
                }

                boolean isOn = Boolean.TRUE.equals(entity.getLedStates().get(ledName));
                if (isOn) {
                    tints.put(part, led.getValue());
                } else if (entity.tintOffWhenOff()) {
                    tints.put(part, darkenColor(led.getValue()));
                } else {
                    tints.put(part, entity.offTintColor());
                }
            }
        }

        return tints;
    }

    private static Map<String, Integer> buildLedEmissiveTints(ObjModel model, ObjModelBlockEntity entity) {
        if (!entity.hasLeds()) {
            return Map.of();
        }

        Map<String, Integer> tints = new HashMap<>();
        for (Map.Entry<String, ObjModel.Bounds> entry : model.partBounds().entrySet()) {
            String part = entry.getKey();
            for (Map.Entry<String, Integer> led : entity.getLedColors().entrySet()) {
                String ledName = led.getKey();
                if (!part.startsWith(ledName)) {
                    continue;
                }

                boolean isOn = Boolean.TRUE.equals(entity.getLedStates().get(ledName));
                if (isOn) {
                    tints.put(part, led.getValue());
                }
            }
        }
        
        return tints;
    }

    private static double ceilingSurfaceY(ObjModelBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null) {
            return 1.0;
        }

        BlockPos surfacePos = blockEntity.getBlockPos().above();
        double centerSurfaceY = JRMBlocks.ceilingMountedLightSurfaceY(level.getBlockState(surfacePos).getBlock());
        if (blockEntity.getBlockState().getBlock() == JRMBlocks.fluorescentLightCeiling) {
            return centerSurfaceY;
        }

        if (blockEntity.getBlockState().getBlock() != JRMBlocks.stationSignTop) {
            return 1.0;
        }

        Direction facing = blockEntity.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        BlockPos firstPoleSurfacePos = facing.getAxis() == Direction.Axis.Z ? surfacePos.west() : surfacePos.north();
        BlockPos secondPoleSurfacePos = facing.getAxis() == Direction.Axis.Z ? surfacePos.east() : surfacePos.south();
        double firstPoleSurfaceY = JRMBlocks.ceilingMountedLightSurfaceY(level.getBlockState(firstPoleSurfacePos).getBlock());
        double secondPoleSurfaceY = JRMBlocks.ceilingMountedLightSurfaceY(level.getBlockState(secondPoleSurfacePos).getBlock());
        if (firstPoleSurfaceY > 1.0 && secondPoleSurfaceY > 1.0) {
            return Math.max(centerSurfaceY, Math.max(firstPoleSurfaceY, secondPoleSurfaceY));
        }

        return centerSurfaceY;
    }
    private static int darkenColor(int color) {
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;
        red = Mth.clamp((int) (red * 0.2f), 0, 255);
        green = Mth.clamp((int) (green * 0.2f), 0, 255);
        blue = Mth.clamp((int) (blue * 0.2f), 0, 255);
        return (red << 16) | (green << 8) | blue;
    }

    private static void renderStationSignOverlay(ObjModel model, ObjModelBlockEntity blockEntity, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!blockEntity.isStationSign()) {
            return;
        }

        String overlayId = blockEntity.getStationSignOverlayId();
        if (overlayId.isEmpty()) {
            return;
        }

        ResourceLocation texture = ResourceLocation.tryParse(overlayId);
        if (texture == null || Minecraft.getInstance().getResourceManager().getResource(texture).isEmpty()) {
            return;
        }

        ObjModel.Bounds face = model.materialBounds().get("Material.001");
        if (face == null) {
            return;
        }

        float insetX = (float) (face.sizeX() * 0.01);
        float insetY = (float) (face.sizeY() * 0.01);
        float minX = (float) face.minX() + insetX;
        float maxX = (float) face.maxX() - insetX;
        float minY = (float) face.minY() + insetY;
        float maxY = (float) face.maxY() - insetY;

        float frontZ = (float) face.maxZ() + 0.001f;
        float backZ = (float) face.minZ() - 0.001f;
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutout(texture));
        consumer.addVertex(matrix, minX, minY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, minY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, maxY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, minX, maxY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, minY, backZ).setColor(255, 255, 255, 255).setUv(0.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, -1.0f);
        consumer.addVertex(matrix, minX, minY, backZ).setColor(255, 255, 255, 255).setUv(1.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, -1.0f);
        consumer.addVertex(matrix, minX, maxY, backZ).setColor(255, 255, 255, 255).setUv(1.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, -1.0f);
        consumer.addVertex(matrix, maxX, maxY, backZ).setColor(255, 255, 255, 255).setUv(0.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, -1.0f);
    }

    private static void renderRailwaySignOverlay(ObjModel model, ObjModelBlockEntity blockEntity, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!blockEntity.isRailwaySign()) {
            return;
        }

        String overlayId = blockEntity.getRailwaySignOverlayId();
        if (overlayId.isEmpty()) {
            return;
        }

        ResourceLocation texture = ResourceLocation.tryParse(overlayId);
        if (texture == null || Minecraft.getInstance().getResourceManager().getResource(texture).isEmpty()) {
            return;
        }

        ObjModel.Bounds face = model.partBounds().get("sign");
        if (face == null) {
            return;
        }

        float insetX = (float) (face.sizeX() * 0.01);
        float insetY = (float) (face.sizeY() * 0.01);
        float centerX = (float) ((face.minX() + face.maxX()) * 0.5);
        float centerY = (float) ((face.minY() + face.maxY()) * 0.5);
        float minX = (float) face.minX() + insetX;
        float maxX = (float) face.maxX() - insetX;
        float minY = (float) face.minY() + insetY;
        float maxY = (float) face.maxY() - insetY;

        float frontZ = (float) face.maxZ() + 0.002f;
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutout(texture));
        consumer.addVertex(matrix, centerX, maxY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, minX, centerY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, centerX, minY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, centerY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
    }

    private static void renderRailwayPidsOverlay(ObjModel model, ObjModelBlockEntity blockEntity, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!blockEntity.isRailwayPids()) {
            return;
        }

        String overlayId = blockEntity.getRailwayPidsOverlayId();
        if (overlayId.isEmpty()) {
            return;
        }

        ResourceLocation texture = ResourceLocation.tryParse(overlayId);
        if (texture == null || Minecraft.getInstance().getResourceManager().getResource(texture).isEmpty()) {
            return;
        }

        ObjModel.Bounds face = model.partBounds().get("Cube.001");
        if (face == null) {
            return;
        }

        float insetX = (float) (face.sizeX() * 0.01);
        float insetY = (float) (face.sizeY() * 0.01);
        float minX = (float) face.minX() + insetX;
        float maxX = (float) face.maxX() - insetX;
        float minY = (float) face.minY() + insetY;
        float maxY = (float) face.maxY() - insetY;
        float overlayZ = (float) face.maxZ() + 0.0006f;
        Matrix4f matrix = poseStack.last().pose();

        VertexConsumer overlayConsumer = buffer.getBuffer(RenderType.entityCutout(texture));
        overlayConsumer.addVertex(matrix, minX, minY, overlayZ).setColor(255, 255, 255, 255).setUv(0.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        overlayConsumer.addVertex(matrix, maxX, minY, overlayZ).setColor(255, 255, 255, 255).setUv(1.0f, 1.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        overlayConsumer.addVertex(matrix, maxX, maxY, overlayZ).setColor(255, 255, 255, 255).setUv(1.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        overlayConsumer.addVertex(matrix, minX, maxY, overlayZ).setColor(255, 255, 255, 255).setUv(0.0f, 0.0f).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
    }
}
