package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioMarkerNameScreen;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.network.ScenarioMarkersCreatePayload;
import com.dooji.jrm.network.ScenarioMarkersRequestPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailNodeBlock;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ScenarioMarkerClient {
    private static final int raycastRange = 48;
    private static final int raycastSegmentPadding = 96;
    private static final List<ScenarioMarkerData> markers = new ArrayList<>();
    private static RailHit currentRailHit;
    private static Vec3 currentRailPoint;
    private static RailSegment startRailSegment;
    private static double startDistanceAlong;
    private static BlockPos pendingLinkBlockPos;
    private static List<PathSection> previewPathSections = List.of();
    private static ScenarioMarkerData hoveredMarker;
    private static boolean useKeyDown;
    private static final List<RailSegment> raycastSegments = new ArrayList<>();
    private static ResourceKey<Level> raycastDimension;
    private static ResourceKey<Level> markerSyncDimension;
    private static Vec3 lastRefreshPosition;
    private static Vec3 lastRefreshDirection;
    private static long lastRefreshTick;

    private ScenarioMarkerClient() {
    }

    public static void onClientTick(Minecraft client) {
        if (client.level != null && client.player != null && ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            if (markerSyncDimension == null || !markerSyncDimension.equals(client.level.dimension())) {
                markerSyncDimension = client.level.dimension();
                markers.clear();
                Services.PLATFORM.sendToServer(new ScenarioMarkersRequestPayload());
            }
        } else if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            markerSyncDimension = null;
            markers.clear();
        }

        boolean mouseDownNow = client.options.keyUse.isDown();
        if ((!ScenarioEditorClient.isMarkerMode() && !ScenarioEditorClient.isMarkerManageMode()) || client.level == null || client.player == null) {
            clearPreview();
            hoveredMarker = null;
            useKeyDown = mouseDownNow;
            return;
        }

        Vec3 rayOrigin = client.player.getEyePosition();
        Vec3 rayDirection = client.player.getViewVector(1.0F);
        currentRailHit = raycast(client.level, rayOrigin, rayDirection, raycastRange, 0.65);
        currentRailPoint = currentRailHit == null ? null : RailGeometry.sampleAtProgress(currentRailHit.railSegment(), currentRailHit.bestProgress());

        if (ScenarioEditorClient.isMarkerMode() && startRailSegment != null && currentRailHit != null) {
            previewPathSections = ScenarioRailPathing.buildPathSections(client.level, startRailSegment, startDistanceAlong, currentRailHit.railSegment(), currentRailHit.bestDistanceAlong());
        } else {
            previewPathSections = List.of();
        }

        if (ScenarioEditorClient.isMarkerManageMode() && currentRailHit != null) {
            hoveredMarker = findHoveredMarker(currentRailHit);
        } else {
            hoveredMarker = null;
        }

        if (mouseDownNow && !useKeyDown) {
            if (ScenarioEditorClient.isMarkerMode()) {
                if (ScenarioEditorClient.activeMarkerType() == MarkerType.LINK) {
                    handleLinkMarkerClick(client.level, currentRailHit);
                } else if (currentRailHit != null) {
                    handleRightClick(client.level, currentRailHit);
                }
            }

            if (ScenarioEditorClient.isMarkerManageMode() && hoveredMarker != null) {
                client.setScreen(new ScenarioMarkerNameScreen(hoveredMarker));
            }
        }

        useKeyDown = mouseDownNow;
    }

    public static void render(PoseStack poseStack, Vec3 cameraPosition, VertexConsumer vertexConsumer, MultiBufferSource bufferSource) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return;
        }

        PoseStack.Pose pose = poseStack.last();
        double previewHeight = 0.0;
        if (!previewPathSections.isEmpty()) {
            for (PathSection pathSection : previewPathSections) {
                previewHeight = Math.max(previewHeight, railSegmentComponentHeight(client.level, pathSection.railSegment()));
            }
        }

        if (startRailSegment != null) {
            previewHeight = Math.max(previewHeight, railSegmentComponentHeight(client.level, startRailSegment));
        }

        if (currentRailHit != null) {
            previewHeight = Math.max(previewHeight, railSegmentComponentHeight(client.level, currentRailHit.railSegment()));
        }

        for (ScenarioMarkerData marker : markers) {
            if (ScenarioEditorClient.isMarkerManageMode() && hoveredMarker != null && marker.markerType() == hoveredMarker.markerType() && marker.markerId() == hoveredMarker.markerId()) {
                continue;
            }

            double markerHeight = markerHeight(client.level, marker);

            for (PathSection pathSection : marker.pathSections()) {
                drawPath(vertexConsumer, pose, cameraPosition, marker.markerType(), pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), markerHeight, 0.06, 1.0f);
            }

            Vec3 startPoint = segmentPointPosition(marker.startPoint());
            drawCircle(vertexConsumer, pose, cameraPosition, marker.markerType(), startPoint, markerHeight, 0.36, 1.0f);

            if (shouldDrawEndPoint(marker)) {
                Vec3 endPoint = segmentPointPosition(marker.endPoint());
                drawCircle(vertexConsumer, pose, cameraPosition, marker.markerType(), endPoint, markerHeight, 0.36, 1.0f);
            }
        }

        if (ScenarioEditorClient.isMarkerManageMode() && hoveredMarker != null) {
            double markerHeight = markerHeight(client.level, hoveredMarker);

            float pulse = (float) ((Math.sin(client.player.tickCount * 0.25) + 1.0) * 0.5);
            for (PathSection pathSection : hoveredMarker.pathSections()) {
                drawPath(vertexConsumer, pose, cameraPosition, hoveredMarker.markerType(), pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), markerHeight, 0.06 + 0.04 * pulse, 1.0f);
            }

            Vec3 startPoint = segmentPointPosition(hoveredMarker.startPoint());
            drawCircle(vertexConsumer, pose, cameraPosition, hoveredMarker.markerType(), startPoint, markerHeight, 0.36 + 0.08 * pulse, 1.0f);

            if (shouldDrawEndPoint(hoveredMarker)) {
                Vec3 endPoint = segmentPointPosition(hoveredMarker.endPoint());
                drawCircle(vertexConsumer, pose, cameraPosition, hoveredMarker.markerType(), endPoint, markerHeight, 0.36 + 0.08 * pulse, 1.0f);
            }
        }

        if (ScenarioEditorClient.isMarkerMode()) {
            if (startRailSegment != null) {
                RailTrace startTrace = RailTrace.build(startRailSegment, RailTrace.sampleCount(startRailSegment));
                double startClampedDistance = Math.clamp(startDistanceAlong, 0.0, startTrace.length());
                Vec3 startPoint = startTrace.sampleAtDistance(startClampedDistance).position();
                drawCircle(vertexConsumer, pose, cameraPosition, ScenarioEditorClient.activeMarkerType(), startPoint, previewHeight, 0.36, 1.0f);
            }

            if (currentRailPoint != null) {
                drawCircle(vertexConsumer, pose, cameraPosition, ScenarioEditorClient.activeMarkerType(), currentRailPoint, previewHeight, 0.36, 1.0f);
            }

            if (startRailSegment != null && !previewPathSections.isEmpty()) {
                for (PathSection pathSection : previewPathSections) {
                    drawPath(vertexConsumer, pose, cameraPosition, ScenarioEditorClient.activeMarkerType(), pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), previewHeight, 0.06, 1.0f);
                }
            }
        }

        renderMarkerNames(poseStack, bufferSource);
    }

    private static void renderMarkerNames(PoseStack poseStack, MultiBufferSource bufferSource) {
        Minecraft client = Minecraft.getInstance();
        for (ScenarioMarkerData marker : markers) {
            if (marker.displayName().isEmpty()) {
                continue;
            }

            Vec3 centerPoint = centerPoint(marker);
            double markerHeight = markerHeight(client.level, marker);

            DebugRenderer.renderFloatingText(poseStack, bufferSource, marker.displayName(), centerPoint.x, centerPoint.y + markerHeight + 0.9, centerPoint.z, 0xFFFFFF);
        }
    }

    private static Vec3 centerPoint(ScenarioMarkerData marker) {
        if (marker.pathSections().isEmpty()) {
            RailTrace startTrace = RailTrace.build(marker.startPoint().railSegment(), RailTrace.sampleCount(marker.startPoint().railSegment()));
            RailTrace endTrace = RailTrace.build(marker.endPoint().railSegment(), RailTrace.sampleCount(marker.endPoint().railSegment()));
            Vec3 startPoint = startTrace.sampleAtDistance(Math.clamp(marker.startPoint().distanceAlong(), 0.0, startTrace.length())).position();
            Vec3 endPoint = endTrace.sampleAtDistance(Math.clamp(marker.endPoint().distanceAlong(), 0.0, endTrace.length())).position();
            return startPoint.add(endPoint).scale(0.5);
        }

        return segmentPointPosition(ScenarioRailPathing.midpoint(marker.pathSections()));
    }

    private static ScenarioMarkerData findHoveredMarker(RailHit railHit) {
        Vec3 hoveredRailPoint = RailGeometry.sampleAtProgress(railHit.railSegment(), railHit.bestProgress());
        ScenarioMarkerData bestMarker = null;
        double bestDistanceSquared = 0.49;
        for (ScenarioMarkerData marker : markers) {
            Vec3 startPoint = segmentPointPosition(marker.startPoint());
            double startDistanceSquared = hoveredRailPoint.distanceToSqr(startPoint);
            if (startDistanceSquared < bestDistanceSquared) {
                bestDistanceSquared = startDistanceSquared;
                bestMarker = marker;
            }

            if (shouldDrawEndPoint(marker)) {
                Vec3 endPoint = segmentPointPosition(marker.endPoint());
                double endDistanceSquared = hoveredRailPoint.distanceToSqr(endPoint);
                if (endDistanceSquared < bestDistanceSquared) {
                    bestDistanceSquared = endDistanceSquared;
                    bestMarker = marker;
                }
            }

            for (PathSection pathSection : marker.pathSections()) {
                RailTrace railTrace = RailTrace.build(pathSection.railSegment(), RailTrace.sampleCount(pathSection.railSegment()));
                RailHit pathHit = railTrace.nearest(hoveredRailPoint);
                double minDistance = Math.min(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) - 0.4;
                double maxDistance = Math.max(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) + 0.4;
                if (pathHit.bestDistanceAlong() < minDistance || pathHit.bestDistanceAlong() > maxDistance) {
                    continue;
                }

                if (pathHit.bestDistanceSquared() < bestDistanceSquared) {
                    bestDistanceSquared = pathHit.bestDistanceSquared();
                    bestMarker = marker;
                }
            }
        }

        return bestMarker;
    }

    private static void handleRightClick(Level level, RailHit railHit) {
        if (startRailSegment == null) {
            startRailSegment = railHit.railSegment();
            startDistanceAlong = railHit.bestDistanceAlong();
            return;
        }

        RailTrace startTrace = RailTrace.build(startRailSegment, RailTrace.sampleCount(startRailSegment));
        RailTrace endTrace = RailTrace.build(railHit.railSegment(), RailTrace.sampleCount(railHit.railSegment()));
        double startClampedDistance = Math.clamp(startDistanceAlong, 0.0, startTrace.length());
        double endClampedDistance = Math.clamp(railHit.bestDistanceAlong(), 0.0, endTrace.length());
        Vec3 startPoint = startTrace.sampleAtDistance(startClampedDistance).position();
        Vec3 endPoint = endTrace.sampleAtDistance(endClampedDistance).position();
        if (startPoint.distanceToSqr(endPoint) <= 0.09) {
            clearPreview();
            return;
        }

        List<PathSection> pathSections = ScenarioRailPathing.buildPathSections(level, startRailSegment, startDistanceAlong, railHit.railSegment(), railHit.bestDistanceAlong());
        if (!pathSections.isEmpty()) {
            ScenarioMarkerData marker = new ScenarioMarkerData(
                    ScenarioEditorClient.activeMarkerType(),
                    0,
                    "",
                    ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM ? ScenarioPlatformMarkerRegistry.defaultDwellSeconds() : 0,
                    List.copyOf(pathSections),
                    List.of(),
                    List.of(),
                    new SegmentPoint(startRailSegment, startDistanceAlong),
                    new SegmentPoint(railHit.railSegment(), railHit.bestDistanceAlong()),
                    null
            );
            Services.PLATFORM.sendToServer(new ScenarioMarkersCreatePayload(marker));
        }

        clearPreview();
    }

    private static void handleLinkMarkerClick(Level level, RailHit railHit) {
        Minecraft client = Minecraft.getInstance();
        if (pendingLinkBlockPos == null) {
            pendingLinkBlockPos = lookedLinkTargetPos(client);
            return;
        }

        if (railHit == null) {
            return;
        }

        SegmentPoint point = new SegmentPoint(railHit.railSegment(), railHit.bestDistanceAlong());
        ScenarioMarkerData marker = new ScenarioMarkerData(
                MarkerType.LINK,
                0,
                "",
                0,
                List.of(),
                List.of(),
                List.of(),
                point,
                point,
                pendingLinkBlockPos
        );
        Services.PLATFORM.sendToServer(new ScenarioMarkersCreatePayload(marker));
        clearPreview();
    }

    private static BlockPos lookedLinkTargetPos(Minecraft client) {
        if (client == null || client.level == null) {
            return null;
        }

        if (!(client.hitResult instanceof BlockHitResult blockHitResult) || client.hitResult.getType() != HitResult.Type.BLOCK) {
            return null;
        }

        BlockPos blockPos = blockHitResult.getBlockPos();
        return ScenarioLinkMarkerRegistry.isLinkableBlock(client.level, blockPos) ? blockPos : null;
    }

    private static void clearPreview() {
        currentRailHit = null;
        currentRailPoint = null;
        startRailSegment = null;
        startDistanceAlong = 0.0;
        pendingLinkBlockPos = null;
        previewPathSections = List.of();
    }

    private static RailHit raycast(Level level, Vec3 origin, Vec3 direction, double maxDistance, double hitRadius) {
        if (direction.lengthSqr() < 1.0e-9) {
            return null;
        }

        refreshRaycastSegments(level, origin);
        if (raycastSegments.isEmpty()) {
            return null;
        }

        Vec3 rayDirection = direction.normalize();
        double hitRadiusSquared = hitRadius * hitRadius;
        RailHit bestHit = null;
        double bestDistanceSquared = Double.MAX_VALUE;
        double bestRayDistance = maxDistance + 1.0;

        for (RailSegment railSegment : raycastSegments) {
            RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
            Vec3[] points = railTrace.points();
            double[] distances = railTrace.distances();
            for (int i = 0; i < points.length - 1; i++) {
                Vec3 segmentStart = points[i];
                Vec3 segmentEnd = points[i + 1];
                Vec3 segmentVector = segmentEnd.subtract(segmentStart);
                double segmentLengthSquared = segmentVector.lengthSqr();
                if (segmentLengthSquared < 1.0e-9) {
                    continue;
                }

                Vec3 startToOrigin = origin.subtract(segmentStart);
                double rayDotSegment = rayDirection.dot(segmentVector);
                double rayDotOrigin = rayDirection.dot(startToOrigin);
                double segmentDotOrigin = segmentVector.dot(startToOrigin);
                double divisor = segmentLengthSquared - rayDotSegment * rayDotSegment;

                double segmentAlpha;
                if (Math.abs(divisor) > 1.0e-9) {
                    segmentAlpha = (segmentDotOrigin - rayDotOrigin * rayDotSegment) / divisor;
                } else {
                    segmentAlpha = segmentDotOrigin / segmentLengthSquared;
                }

                segmentAlpha = Math.clamp(segmentAlpha, 0.0, 1.0);
                double rayDistance = -rayDotOrigin + segmentAlpha * rayDotSegment;
                if (rayDistance < 0.0) {
                    rayDistance = 0.0;
                    segmentAlpha = Math.clamp(origin.subtract(segmentStart).dot(segmentVector) / segmentLengthSquared, 0.0, 1.0);
                }

                if (rayDistance > maxDistance) {
                    continue;
                }

                Vec3 closestOnRay = origin.add(rayDirection.scale(rayDistance));
                Vec3 closestOnSegment = segmentStart.add(segmentVector.scale(segmentAlpha));
                double distanceSquared = closestOnRay.distanceToSqr(closestOnSegment);
                if (distanceSquared > hitRadiusSquared) {
                    continue;
                }

                if (rayDistance > bestRayDistance + 1.0e-9) {
                    continue;
                }

                if (Math.abs(rayDistance - bestRayDistance) <= 1.0e-9 && distanceSquared >= bestDistanceSquared) {
                    continue;
                }

                double segmentLength = Math.sqrt(segmentLengthSquared);
                double distanceAlong = distances[i] + segmentLength * segmentAlpha;
                double progress = railTrace.progressAtDistance(distanceAlong);
                bestDistanceSquared = distanceSquared;
                bestRayDistance = rayDistance;
                bestHit = new RailHit(railSegment, progress, distanceAlong, distanceSquared, railTrace.length());
            }
        }

        return bestHit;
    }

    private static void refreshRaycastSegments(Level level, Vec3 origin) {
        long tick = level.getGameTime();
        Vec3 direction = Minecraft.getInstance().player != null ? Minecraft.getInstance().player.getViewVector(1.0F) : Vec3.ZERO;
        Vec3 normalizedDirection = direction.lengthSqr() < 1.0e-9 ? Vec3.ZERO : direction.normalize();
        if (raycastDimension != null
                && raycastDimension.equals(level.dimension())
                && lastRefreshPosition != null
                && lastRefreshDirection != null
                && lastRefreshPosition.distanceToSqr(origin) < 64.0
                && lastRefreshDirection.dot(normalizedDirection) > 0.996
                && tick - lastRefreshTick < 10L) {
            return;
        }

        raycastSegments.clear();
        Vec3 rayEnd = origin.add(normalizedDirection.scale(raycastRange));
        AABB searchBounds = new AABB(origin, rayEnd).inflate(raycastSegmentPadding);
        int minChunkX = BlockPos.containing(searchBounds.minX, origin.y, origin.z).getX() >> 4;
        int maxChunkX = BlockPos.containing(searchBounds.maxX, origin.y, origin.z).getX() >> 4;
        int minChunkZ = BlockPos.containing(origin.x, origin.y, searchBounds.minZ).getZ() >> 4;
        int maxChunkZ = BlockPos.containing(origin.x, origin.y, searchBounds.maxZ).getZ() >> 4;
        Set<Long> seenSegments = new HashSet<>();
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                LevelChunk levelChunk = level.getChunk(chunkX, chunkZ);
                for (BlockEntity blockEntity : levelChunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof RailNodeBlockEntity railNode)) {
                        continue;
                    }

                    BlockPos startPos = railNode.getBlockPos();
                    for (BlockPos endPos : railNode.getLinkPositions()) {
                        long segmentKey = segmentKey(startPos, endPos);
                        if (!seenSegments.add(segmentKey)) {
                            continue;
                        }

                        if (!(level.getBlockEntity(endPos) instanceof RailNodeBlockEntity otherNode) || !otherNode.hasLink(startPos)) {
                            continue;
                        }

                        RailSegment railSegment = createSegment(level, startPos, endPos);
                        if (railSegment == null) {
                            continue;
                        }

                        raycastSegments.add(railSegment);
                    }
                }
            }
        }

        raycastDimension = level.dimension();
        lastRefreshPosition = origin;
        lastRefreshDirection = normalizedDirection;
        lastRefreshTick = tick;
    }


    private static void drawPath(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, MarkerType markerType, RailSegment railSegment, double startDistanceAlong, double endDistanceAlong, double componentHeight, double lineHalfWidth, float alpha) {
        double delta = endDistanceAlong - startDistanceAlong;
        int sampleCount = Math.max(2, (int) Math.ceil(Math.abs(delta) / 0.18));
        RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
        for (int sampleIndex = 0; sampleIndex < sampleCount; sampleIndex++) {
            double sampleStartProgress = (double) sampleIndex / sampleCount;
            double sampleEndProgress = (double) (sampleIndex + 1) / sampleCount;
            double firstDistance = Math.clamp(startDistanceAlong + delta * sampleStartProgress, 0.0, railTrace.length());
            double secondDistance = Math.clamp(startDistanceAlong + delta * sampleEndProgress, 0.0, railTrace.length());
            Vec3 firstPoint = railTrace.sampleAtDistance(firstDistance).position().add(0.0, componentHeight + 0.02, 0.0);
            Vec3 secondPoint = railTrace.sampleAtDistance(secondDistance).position().add(0.0, componentHeight + 0.02, 0.0);
            drawLineSprite(vertexConsumer, pose, cameraPosition, markerType, firstPoint, secondPoint, lineHalfWidth, alpha);
        }
    }

    private static void drawLineSprite(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, MarkerType markerType, Vec3 firstPoint, Vec3 secondPoint, double lineHalfWidth, float alpha) {
        Vec3 direction = secondPoint.subtract(firstPoint);
        Vec3 horizontalDirection = new Vec3(direction.x, 0.0, direction.z);
        double horizontalLength = horizontalDirection.length();
        if (horizontalLength < 1.0e-6) {
            return;
        }

        Vec3 sideOffset = new Vec3(-horizontalDirection.z / horizontalLength, 0.0, horizontalDirection.x / horizontalLength).scale(lineHalfWidth);
        Vec3 firstLeft = firstPoint.add(sideOffset).subtract(cameraPosition);
        Vec3 firstRight = firstPoint.subtract(sideOffset).subtract(cameraPosition);
        Vec3 secondLeft = secondPoint.add(sideOffset).subtract(cameraPosition);
        Vec3 secondRight = secondPoint.subtract(sideOffset).subtract(cameraPosition);
        float[] uv = markerLineUv(markerType);
        drawTexturedQuad(vertexConsumer, pose, firstLeft, secondLeft, secondRight, firstRight, uv[0], uv[1], uv[2], uv[3], alpha);
    }

    private static void drawCircle(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, MarkerType markerType, Vec3 center, double componentHeight, double size, float alpha) {
        Vec3 localCenter = center.add(0.0, componentHeight + 0.03, 0.0).subtract(cameraPosition);
        Vec3 topLeft = new Vec3(localCenter.x - size, localCenter.y, localCenter.z - size);
        Vec3 topRight = new Vec3(localCenter.x + size, localCenter.y, localCenter.z - size);
        Vec3 bottomRight = new Vec3(localCenter.x + size, localCenter.y, localCenter.z + size);
        Vec3 bottomLeft = new Vec3(localCenter.x - size, localCenter.y, localCenter.z + size);
        float[] uv = markerCircleUv(markerType);
        drawTexturedQuad(vertexConsumer, pose, topLeft, topRight, bottomRight, bottomLeft, uv[0], uv[1], uv[2], uv[3], alpha);
    }

    private static double railSegmentComponentHeight(Level level, RailSegment railSegment) {
        ResourceLocation modelId = RailNodeBlockEntity.getSegmentModelId(level, railSegment);
        RailModelRegistry.RailModel railModel = RailModelRegistry.get(modelId);
        if (railModel == null) {
            return 0.0;
        }

        return railModel.componentHeight();
    }

    private static double markerHeight(Level level, ScenarioMarkerData marker) {
        double markerHeight = 0.0;
        for (PathSection pathSection : marker.pathSections()) {
            markerHeight = Math.max(markerHeight, railSegmentComponentHeight(level, pathSection.railSegment()));
        }

        if (markerHeight <= 0.0 && marker.startPoint() != null) {
            markerHeight = Math.max(markerHeight, railSegmentComponentHeight(level, marker.startPoint().railSegment()));
        }

        if (markerHeight <= 0.0 && marker.endPoint() != null) {
            markerHeight = Math.max(markerHeight, railSegmentComponentHeight(level, marker.endPoint().railSegment()));
        }

        return markerHeight;
    }

    private static Vec3 segmentPointPosition(SegmentPoint segmentPoint) {
        RailTrace railTrace = RailTrace.build(segmentPoint.railSegment(), RailTrace.sampleCount(segmentPoint.railSegment()));
        double clampedDistance = Math.clamp(segmentPoint.distanceAlong(), 0.0, railTrace.length());
        return railTrace.sampleAtDistance(clampedDistance).position();
    }

    private static RailSegment createSegment(Level level, BlockPos startPos, BlockPos endPos) {
        BlockState startState = level.getBlockState(startPos);
        BlockState endState = level.getBlockState(endPos);
        if (!(startState.getBlock() instanceof RailNodeBlock) || !(endState.getBlock() instanceof RailNodeBlock)) {
            return null;
        }

        Direction startFacing = startState.getValue(RailNodeBlock.facing);
        Direction endFacing = endState.getValue(RailNodeBlock.facing).getOpposite();
        if (startPos.asLong() <= endPos.asLong()) {
            return new RailSegment(startPos, endPos, startFacing, endFacing);
        }

        return new RailSegment(endPos, startPos, endFacing.getOpposite(), startFacing.getOpposite());
    }

    private static long segmentKey(BlockPos firstPos, BlockPos secondPos) {
        long firstLong = firstPos.asLong();
        long secondLong = secondPos.asLong();
        return firstLong < secondLong ? (firstLong * 31L) ^ secondLong : (secondLong * 31L) ^ firstLong;
    }

    private static void drawTexturedQuad(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, float u0, float v0, float u1, float v1, float alpha) {
        Matrix4f matrix = pose.pose();
        vertexConsumer.addVertex(matrix, (float) p1.x, (float) p1.y, (float) p1.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u0, v0).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p2.x, (float) p2.y, (float) p2.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u1, v0).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p3.x, (float) p3.y, (float) p3.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u1, v1).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p4.x, (float) p4.y, (float) p4.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u0, v1).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
    }

    private static float[] markerLineUv(MarkerType markerType) {
        return switch (markerType) {
            case PLATFORM -> new float[]{8.0f / 320.0f, 170.0f / 320.0f, 10.0f / 320.0f, 171.0f / 320.0f};
            case SIDING -> new float[]{44.0f / 320.0f, 170.0f / 320.0f, 46.0f / 320.0f, 171.0f / 320.0f};
            case LINK -> new float[]{44.0f / 320.0f, 170.0f / 320.0f, 46.0f / 320.0f, 171.0f / 320.0f};
        };
    }

    private static float[] markerCircleUv(MarkerType markerType) {
        return switch (markerType) {
            case PLATFORM -> new float[]{0.0f / 320.0f, 152.0f / 320.0f, 18.0f / 320.0f, 170.0f / 320.0f};
            case SIDING -> new float[]{36.0f / 320.0f, 152.0f / 320.0f, 54.0f / 320.0f, 170.0f / 320.0f};
            case LINK -> new float[]{54.0f / 320.0f, 152.0f / 320.0f, 71.0f / 320.0f, 169.0f / 320.0f};
        };
    }

    private static boolean shouldDrawEndPoint(ScenarioMarkerData marker) {
        return marker.startPoint() != null && marker.endPoint() != null && !samePoint(marker.startPoint(), marker.endPoint());
    }

    private static boolean samePoint(SegmentPoint firstPoint, SegmentPoint secondPoint) {
        if (firstPoint == null || secondPoint == null) {
            return false;
        }

        if (!firstPoint.railSegment().startPos().equals(secondPoint.railSegment().startPos()) || !firstPoint.railSegment().endPos().equals(secondPoint.railSegment().endPos())) {
            return false;
        }

        return Math.abs(firstPoint.distanceAlong() - secondPoint.distanceAlong()) <= 1.0e-4;
    }

    public static void applySyncedMarkers(List<ScenarioMarkerData> syncedMarkers) {
        markers.clear();
        markers.addAll(syncedMarkers);
        hoveredMarker = null;
    }

    public static void addSyncedMarker(ScenarioMarkerData marker) {
        markers.add(marker);
    }

    public static void updateSyncedMarker(ScenarioMarkerData updatedMarker) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            ScenarioMarkerData marker = markers.get(markerIndex);
            if (marker.markerType() != updatedMarker.markerType() || marker.markerId() != updatedMarker.markerId()) {
                continue;
            }

            markers.set(markerIndex, updatedMarker);
            if (hoveredMarker != null && hoveredMarker.markerType() == updatedMarker.markerType() && hoveredMarker.markerId() == updatedMarker.markerId()) {
                hoveredMarker = markers.get(markerIndex);
            }

            return;
        }
    }

    public static void removeSyncedMarker(MarkerType markerType, int markerId) {
        for (int markerIndex = 0; markerIndex < markers.size(); markerIndex++) {
            ScenarioMarkerData marker = markers.get(markerIndex);
            if (marker.markerType() != markerType || marker.markerId() != markerId) {
                continue;
            }

            markers.remove(markerIndex);
            if (hoveredMarker != null && hoveredMarker.markerType() == markerType && hoveredMarker.markerId() == markerId) {
                hoveredMarker = null;
            }

            return;
        }
    }

    public static String markerName(MarkerType markerType, int markerId) {
        for (ScenarioMarkerData marker : markers) {
            if (marker.markerType() == markerType && marker.markerId() == markerId) {
                return marker.displayName();
            }
        }

        return "";
    }

    public static List<MarkerOption> markerOptions(MarkerType markerType) {
        List<MarkerOption> options = new ArrayList<>();
        for (ScenarioMarkerData marker : markers) {
            if (marker.markerType() != markerType) {
                continue;
            }

            options.add(new MarkerOption(marker.markerId(), marker.displayName()));
        }

        return options;
    }

    public record MarkerOption(int markerId, String displayName) {}
}
