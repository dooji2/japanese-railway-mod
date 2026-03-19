package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.network.ScenarioPlatformMarkersCreatePayload;
import com.dooji.jrm.network.ScenarioPlatformMarkersRequestPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailGraph;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailSegmentIndex;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PathSection;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.SegmentPoint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ScenarioPlatformMarkerClient {
    private static final List<PlatformMarker> platformMarkers = new ArrayList<>();
    private static RailHit currentRailHit;
    private static Vec3 currentRailPoint;
    private static RailSegment startRailSegment;
    private static double startDistanceAlong;
    private static List<PathSection> previewPathSections = List.of();
    private static boolean useKeyDown;
    private static final List<RailSegment> raycastSegments = new ArrayList<>();
    private static ResourceKey<Level> raycastDimension;
    private static ResourceKey<Level> markerSyncDimension;
    private static Vec3 lastRefreshPosition;
    private static long lastRefreshTick;

    public static void onClientTick(Minecraft client) {
        if (client == null) {
            return;
        }

        if (client.level != null && client.player != null && ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            if (markerSyncDimension == null || !markerSyncDimension.equals(client.level.dimension())) {
                markerSyncDimension = client.level.dimension();
                platformMarkers.clear();
                Services.PLATFORM.sendToServer(new ScenarioPlatformMarkersRequestPayload());
            }
        } else if (client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            markerSyncDimension = null;
            platformMarkers.clear();
        }

        boolean mouseDownNow = client.options.keyUse.isDown();
        if (!ScenarioEditorClient.isPlatformMarkerMode() || client.level == null || client.player == null) {
            clearPreview();
            useKeyDown = mouseDownNow;
            return;
        }

        Vec3 rayOrigin = client.player.getEyePosition();
        Vec3 rayDirection = client.player.getViewVector(1.0F);
        currentRailHit = raycast(client.level, rayOrigin, rayDirection, 48.0, 0.65);
        currentRailPoint = currentRailHit == null ? null : RailGeometry.sampleAtProgress(currentRailHit.railSegment(), currentRailHit.bestProgress());
        if (startRailSegment != null && currentRailHit != null) {
            previewPathSections = buildPathSections(client.level, startRailSegment, startDistanceAlong, currentRailHit.railSegment(), currentRailHit.bestDistanceAlong());
        } else {
            previewPathSections = List.of();
        }

        if (mouseDownNow && !useKeyDown && currentRailHit != null) {
            handleRightClick(client.level, currentRailHit);
        }

        useKeyDown = mouseDownNow;
    }

    public static void render(PoseStack poseStack, Vec3 cameraPosition, VertexConsumer vertexConsumer) {
        if (poseStack == null || cameraPosition == null || vertexConsumer == null) {
            return;
        }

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

        for (PlatformMarker platformMarker : platformMarkers) {
            double markerHeight = 0.0;
            for (PathSection pathSection : platformMarker.pathSections()) {
                markerHeight = Math.max(markerHeight, railSegmentComponentHeight(client.level, pathSection.railSegment()));
            }

            for (PathSection pathSection : platformMarker.pathSections()) {
                drawPath(vertexConsumer, pose, cameraPosition, pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), markerHeight);
            }

            RailTrace startTrace = RailTrace.build(platformMarker.startPoint().railSegment(), RailTrace.sampleCount(platformMarker.startPoint().railSegment()));
            double startClampedDistance = Math.clamp(platformMarker.startPoint().distanceAlong(), 0.0, startTrace.length());
            Vec3 startPoint = startTrace.sampleAtDistance(startClampedDistance).position();
            drawCircle(vertexConsumer, pose, cameraPosition, startPoint, markerHeight);

            RailTrace endTrace = RailTrace.build(platformMarker.endPoint().railSegment(), RailTrace.sampleCount(platformMarker.endPoint().railSegment()));
            double endClampedDistance = Math.clamp(platformMarker.endPoint().distanceAlong(), 0.0, endTrace.length());
            Vec3 endPoint = endTrace.sampleAtDistance(endClampedDistance).position();
            drawCircle(vertexConsumer, pose, cameraPosition, endPoint, markerHeight);
        }

        if (!ScenarioEditorClient.isPlatformMarkerMode()) {
            return;
        }

        if (startRailSegment != null) {
            RailTrace startTrace = RailTrace.build(startRailSegment, RailTrace.sampleCount(startRailSegment));
            double startClampedDistance = Math.clamp(startDistanceAlong, 0.0, startTrace.length());
            Vec3 startPoint = startTrace.sampleAtDistance(startClampedDistance).position();
            drawCircle(vertexConsumer, pose, cameraPosition, startPoint, previewHeight);
        }

        if (currentRailPoint != null) {
            drawCircle(vertexConsumer, pose, cameraPosition, currentRailPoint, previewHeight);
        }

        if (startRailSegment != null && !previewPathSections.isEmpty()) {
            for (PathSection pathSection : previewPathSections) {
                drawPath(vertexConsumer, pose, cameraPosition, pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), previewHeight);
            }
        }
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

        List<PathSection> pathSections = buildPathSections(level, startRailSegment, startDistanceAlong, railHit.railSegment(), railHit.bestDistanceAlong());
        if (!pathSections.isEmpty()) {
            PlatformMarker marker = new PlatformMarker(List.copyOf(pathSections), new SegmentPoint(startRailSegment, startDistanceAlong), new SegmentPoint(railHit.railSegment(), railHit.bestDistanceAlong()));
            Services.PLATFORM.sendToServer(new ScenarioPlatformMarkersCreatePayload(marker));
        }

        clearPreview();
    }

    private static void clearPreview() {
        currentRailHit = null;
        currentRailPoint = null;
        startRailSegment = null;
        startDistanceAlong = 0.0;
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

                if (distanceSquared > bestDistanceSquared + 1.0e-9) {
                    continue;
                }

                if (Math.abs(distanceSquared - bestDistanceSquared) <= 1.0e-9 && rayDistance >= bestRayDistance) {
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
        long tick = Minecraft.getInstance().level == null ? 0L : Minecraft.getInstance().level.getGameTime();
        if (raycastDimension != null && raycastDimension.equals(level.dimension()) && lastRefreshPosition != null && lastRefreshPosition.distanceToSqr(origin) < 64.0 && tick - lastRefreshTick < 10L) {
            return;
        }

        int radiusXZ = 48;
        raycastSegments.clear();
        Set<Long> seenSegments = new HashSet<>();
        List<RailHit> hits = RailSegmentIndex.get(level).findWithin(level, origin, radiusXZ);
        for (RailHit railHit : hits) {
            RailSegment railSegment = railHit.railSegment();
            long start = railSegment.startPos().asLong();
            long end = railSegment.endPos().asLong();
            long segmentKey = start < end ? (start * 31L) ^ end : (end * 31L) ^ start;
            if (!seenSegments.add(segmentKey)) {
                continue;
            }

            raycastSegments.add(railSegment);
        }

        raycastDimension = level.dimension();
        lastRefreshPosition = origin;
        lastRefreshTick = tick;
    }

    private static List<PathSection> buildPathSections(Level level, RailSegment startSegment, double startDistance, RailSegment endSegment, double endDistance) {
        if (level == null || startSegment == null || endSegment == null) {
            return List.of();
        }

        List<PathSection> forward = traversePath(level, startSegment, startDistance, true, endSegment, endDistance);
        List<PathSection> backward = traversePath(level, startSegment, startDistance, false, endSegment, endDistance);
        if (forward.isEmpty()) {
            return backward;
        }

        if (backward.isEmpty()) {
            return forward;
        }

        return pathLength(forward) <= pathLength(backward) ? forward : backward;
    }

    private static List<PathSection> traversePath(Level level, RailSegment startSegment, double startDistance, boolean moveTowardEnd, RailSegment endSegment, double endDistance) {
        List<PathSection> sections = new ArrayList<>();
        RailSegment currentSegment = startSegment;
        double currentDistance = startDistance;
        boolean movingTowardSegmentEnd = moveTowardEnd;

        for (int hop = 0; hop < 256; hop++) {
            RailTrace currentTrace = RailTrace.build(currentSegment, RailTrace.sampleCount(currentSegment));
            double currentLength = currentTrace.length();

            if (RailGraph.sameSegment(currentSegment, endSegment)) {
                if (movingTowardSegmentEnd && endDistance >= currentDistance) {
                    sections.add(new PathSection(currentSegment, currentDistance, endDistance));
                    return sections;
                }

                if (!movingTowardSegmentEnd && endDistance <= currentDistance) {
                    sections.add(new PathSection(currentSegment, currentDistance, endDistance));
                    return sections;
                }
            }

            double edgeDistance = movingTowardSegmentEnd ? currentLength - currentDistance : currentDistance;
            double segmentEndDistance = movingTowardSegmentEnd ? currentLength : 0.0;
            if (edgeDistance > 1.0e-6) {
                sections.add(new PathSection(currentSegment, currentDistance, segmentEndDistance));
            }

            Vec3 exitTangent = currentTrace.sampleAtDistance(segmentEndDistance).tangent();
            if (!movingTowardSegmentEnd) {
                exitTangent = exitTangent.scale(-1.0);
            }

            RailSegment nextSegment = RailGraph.chooseConnection(level, movingTowardSegmentEnd ? currentSegment.endPos() : currentSegment.startPos(), currentSegment, exitTangent);
            if (nextSegment == null) {
                return List.of();
            }

            boolean entersAtStart = nextSegment.startPos().distManhattan(movingTowardSegmentEnd ? currentSegment.endPos() : currentSegment.startPos()) <= 1;
            RailTrace nextTrace = RailTrace.build(nextSegment, RailTrace.sampleCount(nextSegment));
            currentSegment = nextSegment;
            currentDistance = entersAtStart ? 0.0 : nextTrace.length();
            movingTowardSegmentEnd = entersAtStart;
        }

        return List.of();
    }

    private static double pathLength(List<PathSection> sections) {
        double total = 0.0;
        for (PathSection section : sections) {
            total += Math.abs(section.endDistanceAlong() - section.startDistanceAlong());
        }

        return total;
    }

    private static void drawPath(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, RailSegment railSegment, double startDistanceAlong, double endDistanceAlong, double componentHeight) {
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
            drawLineSprite(vertexConsumer, pose, cameraPosition, firstPoint, secondPoint);
        }
    }

    private static void drawLineSprite(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, Vec3 firstPoint, Vec3 secondPoint) {
        Vec3 direction = secondPoint.subtract(firstPoint);
        Vec3 horizontalDirection = new Vec3(direction.x, 0.0, direction.z);
        double horizontalLength = horizontalDirection.length();
        if (horizontalLength < 1.0e-6) {
            return;
        }

        Vec3 sideOffset = new Vec3(-horizontalDirection.z / horizontalLength, 0.0, horizontalDirection.x / horizontalLength).scale(0.06);
        Vec3 firstLeft = firstPoint.add(sideOffset).subtract(cameraPosition);
        Vec3 firstRight = firstPoint.subtract(sideOffset).subtract(cameraPosition);
        Vec3 secondLeft = secondPoint.add(sideOffset).subtract(cameraPosition);
        Vec3 secondRight = secondPoint.subtract(sideOffset).subtract(cameraPosition);
        drawTexturedQuad(vertexConsumer, pose, firstLeft, secondLeft, secondRight, firstRight, 8.0f / 320.0f, 170.0f / 320.0f, 10.0f / 320.0f, 171.0f / 320.0f);
    }

    private static void drawCircle(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, Vec3 center, double componentHeight) {
        Vec3 localCenter = center.add(0.0, componentHeight + 0.03, 0.0).subtract(cameraPosition);
        double size = 0.36;
        Vec3 topLeft = new Vec3(localCenter.x - size, localCenter.y, localCenter.z - size);
        Vec3 topRight = new Vec3(localCenter.x + size, localCenter.y, localCenter.z - size);
        Vec3 bottomRight = new Vec3(localCenter.x + size, localCenter.y, localCenter.z + size);
        Vec3 bottomLeft = new Vec3(localCenter.x - size, localCenter.y, localCenter.z + size);
        drawTexturedQuad(vertexConsumer, pose, topLeft, topRight, bottomRight, bottomLeft, 0.0f / 320.0f, 152.0f / 320.0f, 18.0f / 320.0f, 170.0f / 320.0f);
    }

    private static double railSegmentComponentHeight(Level level, RailSegment railSegment) {
        ResourceLocation modelId = RailNodeBlockEntity.getSegmentModelId(level, railSegment);
        RailModelRegistry.RailModel railModel = RailModelRegistry.get(modelId);
        if (railModel == null) {
            return 0.0;
        }

        return railModel.componentHeight();
    }

    private static void drawTexturedQuad(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, float u0, float v0, float u1, float v1) {
        Matrix4f matrix = pose.pose();
        vertexConsumer.addVertex(matrix, (float) p1.x, (float) p1.y, (float) p1.z).setColor(1.0f, 1.0f, 1.0f, 1.0f).setUv(u0, v0).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p2.x, (float) p2.y, (float) p2.z).setColor(1.0f, 1.0f, 1.0f, 1.0f).setUv(u1, v0).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p3.x, (float) p3.y, (float) p3.z).setColor(1.0f, 1.0f, 1.0f, 1.0f).setUv(u1, v1).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p4.x, (float) p4.y, (float) p4.z).setColor(1.0f, 1.0f, 1.0f, 1.0f).setUv(u0, v1).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
    }

    public static void applySyncedMarkers(List<PlatformMarker> markers) {
        platformMarkers.clear();
        platformMarkers.addAll(markers);
    }

    public static void addSyncedMarker(PlatformMarker marker) {
        platformMarkers.add(marker);
    }
}
