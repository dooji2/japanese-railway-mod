package com.dooji.jrm.client.render;

import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.client.model.ModelTransform;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
import com.dooji.jrm.client.render.cache.RenderCacheBuffers;
import com.dooji.jrm.client.render.cache.RailJunctionRenderCache;
import com.dooji.jrm.client.render.cache.RailSegmentRenderCache;
import com.dooji.jrm.network.RailSegmentsSyncPayload;
import com.dooji.jrm.network.RailSegmentsSubscriptionPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailClientSegmentCache;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailNodeBlock;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.registry.JRMItems;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

public final class RailWorldRenderer {
    private static final int minRenderDistanceChunks = 2;
    private static final int subscriptionPaddingBlocks = 64;
    private static final int subscriptionRefreshMarginBlocks = 32;
    private static ResourceKey<Level> subscriptionDimension;
    private static int subscriptionMinX;
    private static int subscriptionMaxX;
    private static int subscriptionMinY;
    private static int subscriptionMaxY;
    private static int subscriptionMinZ;
    private static int subscriptionMaxZ;

    private RailWorldRenderer() {
    }

    public static void render(PoseStack poseStack, MultiBufferSource buffers, Vec3 cameraPosition) {
        Minecraft client = Minecraft.getInstance();
        Level level = client.level;
        if (level == null) {
            clearSubscription();
            return;
        }

        int renderDistanceChunks = client.options.renderDistance().get();
        renderDistanceChunks = Mth.clamp(renderDistanceChunks, minRenderDistanceChunks, JRMClientConfig.railRenderDistanceChunks());
        double renderDistanceBlocks = renderDistanceChunks * 16.0;
        BlockPos cameraBlockPos = BlockPos.containing(cameraPosition);
        int viewRadius = (int) Math.ceil(renderDistanceBlocks);
        int viewMinX = cameraBlockPos.getX() - viewRadius;
        int viewMaxX = cameraBlockPos.getX() + viewRadius;
        int viewMinY = cameraBlockPos.getY() - viewRadius;
        int viewMaxY = cameraBlockPos.getY() + viewRadius;
        int viewMinZ = cameraBlockPos.getZ() - viewRadius;
        int viewMaxZ = cameraBlockPos.getZ() + viewRadius;
        ensureSubscription(level, viewMinX, viewMaxX, viewMinY, viewMaxY, viewMinZ, viewMaxZ);

        RenderCacheBuffers.DrawQueue drawCollector = new RenderCacheBuffers.DrawQueue();
        Frustum frustum = new Frustum(new Matrix4f(RenderSystem.getModelViewMatrix()), new Matrix4f(RenderSystem.getProjectionMatrix()));
        frustum.prepare(cameraPosition.x, cameraPosition.y, cameraPosition.z);
        List<RailClientSegmentCache.CachedRailSegment> nearbySegments = RailClientSegmentCache.collectNearby(level, cameraPosition, renderDistanceBlocks);
        ProceduralJunctionGeometry.Frame junctionFrame = ProceduralJunctionGeometry.collect(level, nearbySegments);
        for (RailClientSegmentCache.CachedRailSegment cachedRailSegment : nearbySegments) {
            if (!frustum.isVisible(cachedRailSegment.cullingBounds())) {
                continue;
            }

            RailSegment railSegment = cachedRailSegment.railSegment();
            ResourceLocation modelId = cachedRailSegment.modelId();
            RailModelRegistry.RailModel railModel = RailModelRegistry.get(modelId);
            if (railModel == null || railModel.model() == null) {
                continue;
            }

            int packedOverlay = OverlayTexture.NO_OVERLAY;
            ProceduralJunctionGeometry.SegmentTrim trim = junctionFrame.trim(railSegment);
            if (RailSegmentRenderCache.renderSegment(
                    level, railSegment, railModel,
                    cachedRailSegment.cant(), packedOverlay, drawCollector, frustum, cameraPosition,
                    renderDistanceBlocks, trim.start(), trim.end()
            )) {
                continue;
            }

            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            double totalLength = railTrace.length();
            double usableStart = Math.min(trim.start(), totalLength);
            double usableEnd = Math.max(usableStart, totalLength - trim.end());
            double usableLength = usableEnd - usableStart;
            if (usableLength < 0.03) {
                continue;
            }

            double pieceLength = Math.max(0.05, railModel.pieceLength());
            int pieceCount = Math.max(1, (int) Math.ceil(usableLength / pieceLength));
            double maxDistanceSquared = renderDistanceBlocks * renderDistanceBlocks;
            for (int pieceIndex = 0; pieceIndex <= pieceCount; pieceIndex++) {
                double progress = pieceCount > 0 ? (double) pieceIndex / pieceCount : 0.0;
                double distanceAlong = usableStart + progress * usableLength;
                RailGeometry.RailSample sample = railTrace.sampleAtDistance(distanceAlong, cachedRailSegment.cant());
                Vec3 position = sample.position();
                if (position.distanceToSqr(cameraPosition) > maxDistanceSquared) {
                    continue;
                }

                BlockPos lightPos = BlockPos.containing(position.x, position.y, position.z);
                Vec3 tangent = sample.tangent();
                float yaw = (float) Math.toDegrees(Math.atan2(tangent.x, tangent.z));
                double horizontalLength = tangent.horizontalDistance();
                float pitch = horizontalLength > 1.0e-6 ? (float) (-Math.toDegrees(Math.atan2(tangent.y, horizontalLength))) : 0.0f;
                int packedLight = LevelRenderer.getLightColor(level, lightPos);

                poseStack.pushPose();
                poseStack.translate(position.x - cameraPosition.x, position.y - cameraPosition.y, position.z - cameraPosition.z);
                poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
                poseStack.mulPose(Axis.ZP.rotationDegrees(sample.rollRadians() * Mth.RAD_TO_DEG));
                renderModel(railModel.model(), railModel.transform(), poseStack, buffers, packedLight, packedOverlay, pieceLength);
                poseStack.popPose();
            }
        }

        RailJunctionRenderCache.render(level, junctionFrame.layouts(), drawCollector, frustum, cameraPosition, renderDistanceBlocks);
        drawCollector.draw(poseStack);
        if (client.player.getMainHandItem().is(JRMItems.railNode) || client.player.getOffhandItem().is(JRMItems.railNode)) {
            for (RailClientSegmentCache.CachedRailSegment cachedRailSegment : nearbySegments) {
                renderOverlayNode(poseStack, buffers, level, cameraPosition, cachedRailSegment.railSegment().startPos());
                renderOverlayNode(poseStack, buffers, level, cameraPosition, cachedRailSegment.railSegment().endPos());
            }
        }
    }

    public static void applySnapshot(RailSegmentsSyncPayload payload) {
        Minecraft client = Minecraft.getInstance();
        Level level = client.level;
        if (level == null || !level.dimension().equals(subscriptionDimension)) {
            return;
        }

        if (payload.minX() != subscriptionMinX
                || payload.maxX() != subscriptionMaxX
                || payload.minY() != subscriptionMinY
                || payload.maxY() != subscriptionMaxY
                || payload.minZ() != subscriptionMinZ
                || payload.maxZ() != subscriptionMaxZ) {
            return;
        }

        RailJunctionRenderCache.clear();
        RailClientSegmentCache.applySnapshot(level, payload);
    }

    public static void ensureSubscription(Level level, int viewMinX, int viewMaxX, int viewMinY, int viewMaxY, int viewMinZ, int viewMaxZ) {
        if (level == null) {
            clearSubscription();
            return;
        }

        if (subscriptionDimension != null && !subscriptionDimension.equals(level.dimension())) {
            clearSubscription();
        }

        if (!level.dimension().equals(subscriptionDimension)
                || viewMinX < subscriptionMinX + subscriptionRefreshMarginBlocks
                || viewMaxX > subscriptionMaxX - subscriptionRefreshMarginBlocks
                || viewMinY < subscriptionMinY + subscriptionRefreshMarginBlocks
                || viewMaxY > subscriptionMaxY - subscriptionRefreshMarginBlocks
                || viewMinZ < subscriptionMinZ + subscriptionRefreshMarginBlocks
                || viewMaxZ > subscriptionMaxZ - subscriptionRefreshMarginBlocks) {
            int minX = viewMinX - subscriptionPaddingBlocks;
            int maxX = viewMaxX + subscriptionPaddingBlocks;
            int minY = viewMinY - subscriptionPaddingBlocks;
            int maxY = viewMaxY + subscriptionPaddingBlocks;
            int minZ = viewMinZ - subscriptionPaddingBlocks;
            int maxZ = viewMaxZ + subscriptionPaddingBlocks;

            Services.PLATFORM.sendToServer(new RailSegmentsSubscriptionPayload(minX, maxX, minY, maxY, minZ, maxZ, true));
            subscriptionMinX = minX;
            subscriptionMaxX = maxX;
            subscriptionMinY = minY;
            subscriptionMaxY = maxY;
            subscriptionMinZ = minZ;
            subscriptionMaxZ = maxZ;
            subscriptionDimension = level.dimension();
        }
    }

    private static void renderModel(ObjModel model, ModelTransform transform, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay, double pieceLength) {
        ObjModel.Bounds bounds = model.bounds();
        double sizeZ = Math.max(bounds.sizeZ(), 1.0e-6);
        double scaleZ = pieceLength / sizeZ;
        Vec3 scale = transform.scale();
        float scaleX = (float) scale.x;
        float scaleY = (float) scale.y;
        float scaleAlongSegment = (float) (scaleZ * scale.z);
        Vec3 offset = transform.offset();
        Vec3 rotation = transform.rotation();
        poseStack.translate(offset.x, offset.y, offset.z);
        poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
        poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
        poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
        poseStack.scale(scaleX, scaleY, scaleAlongSegment);
        ObjRenderer.renderOptimized(model, poseStack, buffers, packedLight, packedOverlay, ObjRenderer.ObjRenderOptions.DEFAULT);
    }

    private static void renderOverlayNode(PoseStack poseStack, MultiBufferSource buffers, Level level, Vec3 cameraPosition, BlockPos blockPos) {
        BlockState state = level.getBlockState(blockPos);
        if (!(state.getBlock() instanceof RailNodeBlock) || !state.getValue(RailNodeBlock.connected)) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(blockPos.getX() - cameraPosition.x, blockPos.getY() - cameraPosition.y, blockPos.getZ() - cameraPosition.z);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state.setValue(RailNodeBlock.connected, false), poseStack, buffers, LevelRenderer.getLightColor(level, blockPos), OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }

    private static void clearSubscription() {
        RailClientSegmentCache.clear();
        RailSegmentRenderCache.clear();
        RailJunctionRenderCache.clear();
        subscriptionDimension = null;
        subscriptionMinX = 0;
        subscriptionMaxX = 0;
        subscriptionMinY = 0;
        subscriptionMaxY = 0;
        subscriptionMinZ = 0;
        subscriptionMaxZ = 0;
    }
}
