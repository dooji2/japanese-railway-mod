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
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public final class RailSegmentRenderCache {
    private static final long cachePruneIntervalNanos = 5_000_000_000L;
    private static final long cacheTtlNanos = 30_000_000_000L;
    private static final long lightCheckIntervalNanos = 100_000_000L;
    private static long lastCachePruneNanos = 0L;
    private static final Map<SegmentKey, CachedRailSegment> railSegmentCache = new HashMap<>();

    private RailSegmentRenderCache() {
    }

    private static class CachedRailPiece implements AutoCloseable {
        private final List<RenderCacheCommon.CachedDraw> draws;
        private final double x;
        private final double y;
        private final double z;
        private final AABB cullingBounds;

        private CachedRailPiece(List<RenderCacheCommon.CachedDraw> draws, double x, double y, double z, double cullPadding) {
            this.draws = draws;
            this.x = x;
            this.y = y;
            this.z = z;
            this.cullingBounds = new AABB(
                    x - cullPadding,
                    y - cullPadding,
                    z - cullPadding,
                    x + cullPadding,
                    y + cullPadding,
                    z + cullPadding
            );
        }

        private boolean isWithinDistance(Vec3 cameraPosition, double maxDistanceSquared) {
            double dx = x - cameraPosition.x;
            double dy = y - cameraPosition.y;
            double dz = z - cameraPosition.z;
            return dx * dx + dy * dy + dz * dz <= maxDistanceSquared;
        }

        private boolean isVisible(Frustum frustum) {
            return frustum.isVisible(cullingBounds);
        }

        @Override
        public void close() {
            RenderCacheCommon.closeDraws(draws);
        }
    }

    private static class CachedRailSegment implements AutoCloseable {
        private final List<CachedRailPiece> railPieces;
        private final BlockPos[] lightSamplePositions;
        private final int[] lightValues;
        private long lastUsedNanos;
        private long lastLightCheckNanos;

        private CachedRailSegment(List<CachedRailPiece> railPieces, BlockPos[] lightSamplePositions, int[] lightValues, long lastUsedNanos) {
            this.railPieces = railPieces;
            this.lightSamplePositions = lightSamplePositions;
            this.lightValues = lightValues;
            this.lastUsedNanos = lastUsedNanos;
            this.lastLightCheckNanos = 0L;
        }

        private void touch(long nowNanos) {
            this.lastUsedNanos = nowNanos;
        }

        private boolean lightingChanged(Level level, long nowNanos) {
            if (nowNanos - lastLightCheckNanos < lightCheckIntervalNanos) {
                return false;
            }

            lastLightCheckNanos = nowNanos;
            for (int index = 0; index < lightSamplePositions.length; index++) {
                if (LevelRenderer.getLightColor(level, lightSamplePositions[index]) != lightValues[index]) {
                    return true;
                }
            }

            return false;
        }

        @Override
        public void close() {
            for (CachedRailPiece railPiece : railPieces) {
                railPiece.close();
            }
        }
    }

    public static boolean renderSegment(Level level, RailSegment railSegment, RailModelRegistry.RailModel railModel, int packedOverlay, RenderCacheCommon.DrawCollector drawCollector, Frustum frustum, Vec3 cameraPosition, double renderDistanceBlocks) {
        if (level == null || railSegment == null || railModel == null || railModel.model() == null) {
            return false;
        }

        long nowNanos = System.nanoTime();
        double pieceLength = Math.max(0.05, railModel.pieceLength());
        SegmentKey key = new SegmentKey(level.dimension(), railSegment.startPos().asLong(), railSegment.endPos().asLong(), railSegment.startFacing(), railSegment.endFacing(), System.identityHashCode(railModel.model()), Double.doubleToLongBits(pieceLength));
        CachedRailSegment cachedRailSegment = railSegmentCache.get(key);
        if (cachedRailSegment != null && cachedRailSegment.lightingChanged(level, nowNanos)) {
            cachedRailSegment.close();
            railSegmentCache.remove(key);
            cachedRailSegment = null;
        }

        if (cachedRailSegment == null) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            double totalLength = railTrace.length();
            int pieceCount = Math.max(1, (int) Math.ceil(totalLength / pieceLength));
            BlockPos[] lightSamplePositions = new BlockPos[pieceCount + 1];
            int[] lightValues = new int[pieceCount + 1];
            List<CachedRailPiece> railPieces = new ArrayList<>(pieceCount + 1);
            PoseStack cachedPoseStack = new PoseStack();
            ObjModel.Bounds bounds = railModel.model().bounds();
            double sizeZ = Math.max(bounds.sizeZ(), 1e-6);
            double scaleZ = pieceLength / sizeZ;
            Vec3 scale = railModel.transform().scale();
            float scaleX = (float) scale.x;
            float scaleY = (float) scale.y;
            float scaleAlongSegment = (float) (scaleZ * scale.z);
            Vec3 offset = railModel.transform().offset();
            Vec3 rotation = railModel.transform().rotation();
            double cullPadding = computePieceCullPadding(bounds, scaleX, scaleY, scaleAlongSegment);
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
                lightSamplePositions[pieceIndex] = lightPos;
                lightValues[pieceIndex] = pieceLight;
                RenderCacheCommon.CaptureBufferSource capture = new RenderCacheCommon.CaptureBufferSource();

                cachedPoseStack.pushPose();
                cachedPoseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                cachedPoseStack.mulPose(Axis.XP.rotationDegrees(pitch));
                cachedPoseStack.translate(offset.x, offset.y, offset.z);
                cachedPoseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
                cachedPoseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
                cachedPoseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
                cachedPoseStack.scale(scaleX, scaleY, scaleAlongSegment);
                railModel.model().render(cachedPoseStack, capture, pieceLight, packedOverlay);
                cachedPoseStack.popPose();

                List<RenderCacheCommon.CachedDraw> draws = capture.bakeDraws();
                if (!draws.isEmpty()) {
                    railPieces.add(new CachedRailPiece(draws, position.x, position.y, position.z, cullPadding));
                }
            }

            if (!railPieces.isEmpty()) {
                cachedRailSegment = new CachedRailSegment(railPieces, lightSamplePositions, lightValues, nowNanos);
            }
            if (cachedRailSegment != null) {
                railSegmentCache.put(key, cachedRailSegment);
            }
        }

        if (cachedRailSegment == null) {
            return false;
        }

        cachedRailSegment.touch(nowNanos);
        double maxDistanceSquared = renderDistanceBlocks * renderDistanceBlocks;
        for (CachedRailPiece railPiece : cachedRailSegment.railPieces) {
            if (!railPiece.isVisible(frustum)) {
                continue;
            }

            if (!railPiece.isWithinDistance(cameraPosition, maxDistanceSquared)) {
                continue;
            }

            for (RenderCacheCommon.CachedDraw draw : railPiece.draws) {
                drawCollector.add(draw, railPiece.x - cameraPosition.x, railPiece.y - cameraPosition.y, railPiece.z - cameraPosition.z);
            }
        }

        if (nowNanos - lastCachePruneNanos >= cachePruneIntervalNanos) {
            lastCachePruneNanos = nowNanos;
            Iterator<Map.Entry<SegmentKey, CachedRailSegment>> iterator = railSegmentCache.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<SegmentKey, CachedRailSegment> entry = iterator.next();
                if (nowNanos - entry.getValue().lastUsedNanos > cacheTtlNanos) {
                    entry.getValue().close();
                    iterator.remove();
                }
            }
        }

        return true;
    }

    private static double computePieceCullPadding(ObjModel.Bounds bounds, double scaleX, double scaleY, double scaleZ) {
        double halfX = Math.abs(bounds.sizeX() * scaleX) * 0.5;
        double halfY = Math.abs(bounds.sizeY() * scaleY) * 0.5;
        double halfZ = Math.abs(bounds.sizeZ() * scaleZ) * 0.5;
        return Math.sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ);
    }

    private record SegmentKey(
            ResourceKey<Level> dimension, long start, long end, Direction startDir,
            Direction endDir, int modelIdentity, long pieceLengthBits
    ) {}
}
