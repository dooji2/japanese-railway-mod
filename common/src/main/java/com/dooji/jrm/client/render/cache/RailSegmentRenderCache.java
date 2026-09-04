package com.dooji.jrm.client.render.cache;

import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjRenderer;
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
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RailSegmentRenderCache {
    private static final int piecesPerChunk = 4;
    private static final long cachePruneIntervalNanos = 5_000_000_000L;
    private static final long cacheTtlNanos = 30_000_000_000L;
    private static final long lightCheckIntervalNanos = 100_000_000L;
    private static long lastCachePruneNanos = 0L;
    private static final Map<SegmentKey, CachedRailSegment> railSegmentCache = new HashMap<>();

    private RailSegmentRenderCache() {
    }

    private static class CachedRailChunk implements AutoCloseable {
        private final List<RenderCacheBuffers.CachedDraw> draws;
        private final double x;
        private final double y;
        private final double z;
        private final AABB cullingBounds;

        private CachedRailChunk(List<RenderCacheBuffers.CachedDraw> draws, double x, double y, double z, AABB cullingBounds) {
            this.draws = draws;
            this.x = x;
            this.y = y;
            this.z = z;
            this.cullingBounds = cullingBounds;
        }

        private boolean isWithinDistance(Vec3 cameraPosition, double maxDistanceSquared) {
            return cullingBounds.distanceToSqr(cameraPosition) <= maxDistanceSquared;
        }

        private boolean isVisible(Frustum frustum) {
            return frustum.isVisible(cullingBounds);
        }

        private double fogDistance(Vec3 cameraPosition) {
            double centerX = (cullingBounds.minX + cullingBounds.maxX) * 0.5;
            double centerY = (cullingBounds.minY + cullingBounds.maxY) * 0.5;
            double centerZ = (cullingBounds.minZ + cullingBounds.maxZ) * 0.5;
            return Math.sqrt(cameraPosition.distanceToSqr(centerX, centerY, centerZ));
        }

        @Override
        public void close() {
            RenderCacheBuffers.closeDraws(draws);
        }
    }

    private static class CachedRailSegment implements AutoCloseable {
        private final List<CachedRailChunk> railChunks;
        private final BlockPos[] lightSamplePositions;
        private final int[] lightValues;
        private long lastUsedNanos;
        private long lastLightCheckNanos;

        private CachedRailSegment(List<CachedRailChunk> railChunks, BlockPos[] lightSamplePositions, int[] lightValues, long lastUsedNanos) {
            this.railChunks = railChunks;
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
            for (CachedRailChunk railChunk : railChunks) {
                railChunk.close();
            }
        }
    }

    public static boolean renderSegment(
            Level level, RailSegment railSegment, RailModelRegistry.RailModel railModel,
            RailGeometry.RailCant cant, int packedOverlay,
            RenderCacheBuffers.DrawQueue drawCollector, Frustum frustum, Vec3 cameraPosition,
            double renderDistanceBlocks, double startTrim, double endTrim
    ) {
        if (level == null || railSegment == null || railModel == null || railModel.model() == null) {
            return false;
        }

        long nowNanos = System.nanoTime();
        double pieceLength = Math.max(0.05, railModel.pieceLength());
        startTrim = Math.max(0.0, startTrim);
        endTrim = Math.max(0.0, endTrim);
        SegmentKey key = new SegmentKey(
                level.dimension(), railSegment.startPos().asLong(), railSegment.endPos().asLong(),
                railSegment.startFacing(), railSegment.endFacing(), System.identityHashCode(railModel.model()),
                Double.doubleToLongBits(pieceLength), cant,
                Double.doubleToLongBits(startTrim), Double.doubleToLongBits(endTrim)
        );
        CachedRailSegment cachedRailSegment = railSegmentCache.get(key);
        if (cachedRailSegment != null && cachedRailSegment.lightingChanged(level, nowNanos)) {
            cachedRailSegment.close();
            railSegmentCache.remove(key);
            cachedRailSegment = null;
        }

        if (cachedRailSegment == null) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            double totalLength = railTrace.length();
            double usableStart = Math.min(startTrim, totalLength);
            double usableEnd = Math.max(usableStart, totalLength - endTrim);
            double halfPieceLength = pieceLength * 0.5;
            boolean replaceRail = startTrim > 0.0 || endTrim > 0.0;
            boolean hasOrdinaryRail = usableEnd - usableStart >= 0.03;
            ObjRenderer.ObjRenderOptions bedOnly = null;
            RailModelRegistry.ProceduralJunction junction = railModel.proceduralJunction();
            if (replaceRail && junction != null) {
                Set<String> materials = new HashSet<>();
                for (ObjModel.PreparedMesh mesh : railModel.model().preparedMeshes()) {
                    if (!mesh.material().equals(junction.railMaterial())) {
                        materials.add(mesh.material());
                    }
                }

                if (!materials.isEmpty()) {
                    bedOnly = ObjRenderer.ObjRenderOptions.builder()
                            .includeMaterials(materials)
                            .build();
                }
            }

            int pieceCount = Math.max(1, (int) Math.ceil(totalLength / pieceLength));
            BlockPos[] lightSamplePositions = new BlockPos[pieceCount + 1];
            int[] lightValues = new int[pieceCount + 1];
            List<CachedRailChunk> railChunks = new ArrayList<>(pieceCount / piecesPerChunk + 1);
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
            RenderCacheBuffers.CaptureBufferSource capture = null;
            Vec3 chunkOrigin = null;
            double minX = 0.0;
            double minY = 0.0;
            double minZ = 0.0;
            double maxX = 0.0;
            double maxY = 0.0;
            double maxZ = 0.0;
            for (int pieceIndex = 0; pieceIndex <= pieceCount; pieceIndex++) {
                double progress = pieceCount > 0 ? (double) pieceIndex / pieceCount : 0.0;
                double distanceAlong = progress * totalLength;
                RailGeometry.RailSample sample = railTrace.sampleAtDistance(distanceAlong, cant);
                Vec3 position = sample.position();
                if (capture == null) {
                    capture = new RenderCacheBuffers.CaptureBufferSource();
                    chunkOrigin = position;
                    minX = position.x - cullPadding;
                    minY = position.y - cullPadding;
                    minZ = position.z - cullPadding;
                    maxX = position.x + cullPadding;
                    maxY = position.y + cullPadding;
                    maxZ = position.z + cullPadding;
                } else {
                    minX = Math.min(minX, position.x - cullPadding);
                    minY = Math.min(minY, position.y - cullPadding);
                    minZ = Math.min(minZ, position.z - cullPadding);
                    maxX = Math.max(maxX, position.x + cullPadding);
                    maxY = Math.max(maxY, position.y + cullPadding);
                    maxZ = Math.max(maxZ, position.z + cullPadding);
                }

                Vec3 tangent = sample.tangent();
                float yaw = (float) Math.toDegrees(Math.atan2(tangent.x, tangent.z));
                double horizontalLength = tangent.horizontalDistance();
                float pitch = horizontalLength > 1e-6 ? (float) (-Math.toDegrees(Math.atan2(tangent.y, horizontalLength))) : 0.0f;
                BlockPos lightPos = BlockPos.containing(position.x, position.y, position.z);
                int pieceLight = LevelRenderer.getLightColor(level, lightPos);
                lightSamplePositions[pieceIndex] = lightPos;
                lightValues[pieceIndex] = pieceLight;
                cachedPoseStack.pushPose();
                cachedPoseStack.translate(position.x - chunkOrigin.x, position.y - chunkOrigin.y, position.z - chunkOrigin.z);
                cachedPoseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                cachedPoseStack.mulPose(Axis.XP.rotationDegrees(pitch));
                cachedPoseStack.mulPose(Axis.ZP.rotationDegrees(sample.rollRadians() * Mth.RAD_TO_DEG));
                cachedPoseStack.translate(offset.x, offset.y, offset.z);
                cachedPoseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
                cachedPoseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
                cachedPoseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
                cachedPoseStack.scale(scaleX, scaleY, scaleAlongSegment);
                if (!replaceRail || (hasOrdinaryRail && distanceAlong + halfPieceLength >= usableStart && distanceAlong - halfPieceLength <= usableEnd)) {
                    railModel.model().render(cachedPoseStack, capture, pieceLight, packedOverlay);
                } else if (bedOnly != null) {
                    railModel.model().render(cachedPoseStack, capture, pieceLight, packedOverlay, bedOnly);
                }

                cachedPoseStack.popPose();
                if ((pieceIndex + 1) % piecesPerChunk == 0 || pieceIndex == pieceCount) {
                    List<RenderCacheBuffers.CachedDraw> draws = capture.bakeDraws();
                    if (!draws.isEmpty()) {
                        railChunks.add(new CachedRailChunk(draws, chunkOrigin.x, chunkOrigin.y, chunkOrigin.z, new AABB(minX, minY, minZ, maxX, maxY, maxZ)));
                    }

                    capture = null;
                    chunkOrigin = null;
                }
            }

            if (!railChunks.isEmpty()) {
                cachedRailSegment = new CachedRailSegment(railChunks, lightSamplePositions, lightValues, nowNanos);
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
        for (CachedRailChunk railChunk : cachedRailSegment.railChunks) {
            if (!railChunk.isVisible(frustum)) {
                continue;
            }

            if (!railChunk.isWithinDistance(cameraPosition, maxDistanceSquared)) {
                continue;
            }

            for (RenderCacheBuffers.CachedDraw draw : railChunk.draws) {
                drawCollector.add(draw, railChunk.x - cameraPosition.x, railChunk.y - cameraPosition.y, railChunk.z - cameraPosition.z, railChunk.fogDistance(cameraPosition));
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

    public static void clear() {
        for (CachedRailSegment cachedRailSegment : railSegmentCache.values()) {
            cachedRailSegment.close();
        }

        railSegmentCache.clear();
    }

    private static double computePieceCullPadding(ObjModel.Bounds bounds, double scaleX, double scaleY, double scaleZ) {
        double halfX = Math.abs(bounds.sizeX() * scaleX) * 0.5;
        double halfY = Math.abs(bounds.sizeY() * scaleY) * 0.5;
        double halfZ = Math.abs(bounds.sizeZ() * scaleZ) * 0.5;
        return Math.sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ);
    }

    private record SegmentKey(
            ResourceKey<Level> dimension, long start, long end, Direction startDir,
            Direction endDir, int modelIdentity, long pieceLengthBits, RailGeometry.RailCant cant,
            long startTrimBits, long endTrimBits
    ) {}
}
