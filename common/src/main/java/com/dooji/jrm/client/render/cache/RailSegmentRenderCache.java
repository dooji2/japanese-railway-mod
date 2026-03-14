package com.dooji.jrm.client.render.cache;

import com.dooji.jrm.client.model.ModelTransform;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class RailSegmentRenderCache {
    private static final long cachePruneIntervalNanos = 5_000_000_000L;
    private static final long cacheTtlNanos = 30_000_000_000L;
    private static long lastCachePruneNanos = 0L;
    private static final Map<SegmentKey, SegmentCacheEntry> segmentCache = new HashMap<>();

    private static class SegmentCacheEntry implements AutoCloseable {
        private final List<RenderCacheCommon.CachedDraw> draws;
        private long lastUsedNanos;

        private SegmentCacheEntry(List<RenderCacheCommon.CachedDraw> draws, long lastUsedNanos) {
            this.draws = draws;
            this.lastUsedNanos = lastUsedNanos;
        }

        private void touch(long nowNanos) {
            this.lastUsedNanos = nowNanos;
        }

        @Override
        public void close() {
            RenderCacheCommon.closeDraws(draws);
        }
    }

    public static boolean renderSegment(Level level, BlockPos origin, RailSegment railSegment, RailModelRegistry.RailModel railModel, int packedOverlay, PoseStack poseStack) {
        if (level == null || origin == null || railSegment == null || railModel == null || railModel.model() == null) {
            return false;
        }
        long nowNanos = System.nanoTime();
        double pieceLength = Math.max(0.05, railModel.pieceLength());
        SegmentKey key = new SegmentKey(level.dimension(), railSegment.startPos().asLong(), railSegment.endPos().asLong(),
                railSegment.startFacing(), railSegment.endFacing(),
                System.identityHashCode(railModel.model()), Double.doubleToLongBits(pieceLength));
        SegmentCacheEntry cacheEntry = segmentCache.get(key);
        if (cacheEntry == null) {
            cacheEntry = buildSegmentCache(level, origin, railSegment, railModel, packedOverlay, pieceLength, nowNanos);
            if (cacheEntry != null) {
                segmentCache.put(key, cacheEntry);
            }
        }
        if (cacheEntry == null) {
            return false;
        }
        cacheEntry.touch(nowNanos);
        drawCachedSegment(cacheEntry, poseStack);
        pruneSegmentCache(nowNanos);
        return true;
    }

    private static SegmentCacheEntry buildSegmentCache(
            Level level, BlockPos origin, RailSegment railSegment, RailModelRegistry.RailModel railModel,
            int packedOverlay, double pieceLength, long nowNanos
    ) {
        RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
        double totalLength = railTrace.length();
        int pieceCount = Math.max(1, (int) Math.ceil(totalLength / pieceLength));

        RenderCacheCommon.CaptureBufferSource capture = new RenderCacheCommon.CaptureBufferSource();
        PoseStack poseStack = new PoseStack();
        for (int pieceIndex = 0; pieceIndex <= pieceCount; pieceIndex++) {
            double progress = pieceCount > 0 ? (double) pieceIndex / pieceCount : 0.0;
            double distanceAlong = progress * totalLength;
            RailGeometry.RailSample sample = railTrace.sampleAtDistance(distanceAlong);
            Vec3 position = sample.position();
            Vec3 tangent = sample.tangent();
            float yaw = (float) Math.toDegrees(Math.atan2(tangent.x, tangent.z));
            double horizontalLength = Math.sqrt(tangent.x * tangent.x + tangent.z * tangent.z);
            float pitch = horizontalLength > 1e-6 ? (float) (-Math.toDegrees(Math.atan2(tangent.y, horizontalLength))) : 0.0f;
            BlockPos lightPos = BlockPos.containing(position.x, position.y, position.z);
            int pieceLight = LevelRenderer.getLightColor(level, lightPos);

            poseStack.pushPose();
            poseStack.translate(position.x - origin.getX(), position.y - origin.getY(), position.z - origin.getZ());
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            renderModel(railModel.model(), railModel.transform(), poseStack, capture, pieceLight, packedOverlay, pieceLength);
            poseStack.popPose();
        }
        List<RenderCacheCommon.CachedDraw> draws = capture.bakeDraws();
        if (draws.isEmpty()) {
            return null;
        }
        return new SegmentCacheEntry(draws, nowNanos);
    }

    private static void drawCachedSegment(SegmentCacheEntry cacheEntry, PoseStack poseStack) {
        RenderCacheCommon.drawCached(cacheEntry.draws, poseStack);
    }

    private static void pruneSegmentCache(long nowNanos) {
        if (nowNanos - lastCachePruneNanos < cachePruneIntervalNanos) {
            return;
        }
        lastCachePruneNanos = nowNanos;
        Iterator<Map.Entry<SegmentKey, SegmentCacheEntry>> iterator = segmentCache.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<SegmentKey, SegmentCacheEntry> entry = iterator.next();
            if (nowNanos - entry.getValue().lastUsedNanos > cacheTtlNanos) {
                entry.getValue().close();
                iterator.remove();
            }
        }
    }

    private static void renderModel(ObjModel model, ModelTransform transform, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay, double pieceLength) {
        ObjModel.Bounds bounds = model.bounds();
        double sizeZ = Math.max(bounds.sizeZ(), 1e-6);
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
        model.render(poseStack, buffers, packedLight, packedOverlay);
    }

    private record SegmentKey(
            ResourceKey<Level> dimension, long start, long end, Direction startDir,
            Direction endDir, int modelIdentity, long pieceLengthBits
    ) {}
}
