package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioPlatformMarkerNameScreen;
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
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PathSection;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.SegmentPoint;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ScenarioPlatformMarkerClient {
    private static final List<PlatformMarker> platformMarkers = new ArrayList<>();
    private static RailHit currentRailHit;
    private static Vec3 currentRailPoint;
    private static RailSegment startRailSegment;
    private static double startDistanceAlong;
    private static List<PathSection> previewPathSections = List.of();
    private static PlatformMarker hoveredPlatformMarker;
    private static boolean useKeyDown;
    private static final List<RailSegment> raycastSegments = new ArrayList<>();
    private static ResourceKey<Level> raycastDimension;
    private static ResourceKey<Level> markerSyncDimension;
    private static Vec3 lastRefreshPosition;
    private static long lastRefreshTick;

    public static void onClientTick(Minecraft client) {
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
        if ((!ScenarioEditorClient.isPlatformMarkerMode() && !ScenarioEditorClient.isPlatformMarkerManageMode()) || client.level == null || client.player == null) {
            clearPreview();
            hoveredPlatformMarker = null;
            useKeyDown = mouseDownNow;
            return;
        }

        Vec3 rayOrigin = client.player.getEyePosition();
        Vec3 rayDirection = client.player.getViewVector(1.0F);
        currentRailHit = raycast(client.level, rayOrigin, rayDirection, 48.0, 0.65);
        currentRailPoint = currentRailHit == null ? null : RailGeometry.sampleAtProgress(currentRailHit.railSegment(), currentRailHit.bestProgress());

        if (ScenarioEditorClient.isPlatformMarkerMode() && startRailSegment != null && currentRailHit != null) {
            previewPathSections = buildPathSections(client.level, startRailSegment, startDistanceAlong, currentRailHit.railSegment(), currentRailHit.bestDistanceAlong());
        } else {
            previewPathSections = List.of();
        }

        if (ScenarioEditorClient.isPlatformMarkerManageMode() && currentRailHit != null) {
            hoveredPlatformMarker = findHoveredPlatformMarker(currentRailHit);
        } else {
            hoveredPlatformMarker = null;
        }

        if (mouseDownNow && !useKeyDown) {
            if (ScenarioEditorClient.isPlatformMarkerMode() && currentRailHit != null) {
                handleRightClick(client.level, currentRailHit);
            }

            if (ScenarioEditorClient.isPlatformMarkerManageMode() && hoveredPlatformMarker != null) {
                client.setScreen(new ScenarioPlatformMarkerNameScreen(hoveredPlatformMarker.markerId(), hoveredPlatformMarker.displayName()));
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

        for (PlatformMarker platformMarker : platformMarkers) {
            if (ScenarioEditorClient.isPlatformMarkerManageMode() && hoveredPlatformMarker != null && platformMarker.markerId() == hoveredPlatformMarker.markerId()) {
                continue;
            }

            double markerHeight = platformMarkerHeight(client.level, platformMarker);

            for (PathSection pathSection : platformMarker.pathSections()) {
                drawPath(vertexConsumer, pose, cameraPosition, pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), markerHeight, 0.06, 1.0f);
            }

            Vec3 startPoint = segmentPointPosition(platformMarker.startPoint());
            drawCircle(vertexConsumer, pose, cameraPosition, startPoint, markerHeight, 0.36, 1.0f);

            Vec3 endPoint = segmentPointPosition(platformMarker.endPoint());
            drawCircle(vertexConsumer, pose, cameraPosition, endPoint, markerHeight, 0.36, 1.0f);
        }

        if (ScenarioEditorClient.isPlatformMarkerManageMode() && hoveredPlatformMarker != null) {
            double markerHeight = platformMarkerHeight(client.level, hoveredPlatformMarker);

            float pulse = (float) ((Math.sin(client.player.tickCount * 0.25) + 1.0) * 0.5);
            for (PathSection pathSection : hoveredPlatformMarker.pathSections()) {
                drawPath(vertexConsumer, pose, cameraPosition, pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), markerHeight, 0.06 + 0.04 * pulse, 1.0f);
            }

            Vec3 startPoint = segmentPointPosition(hoveredPlatformMarker.startPoint());
            drawCircle(vertexConsumer, pose, cameraPosition, startPoint, markerHeight, 0.36 + 0.08 * pulse, 1.0f);

            Vec3 endPoint = segmentPointPosition(hoveredPlatformMarker.endPoint());
            drawCircle(vertexConsumer, pose, cameraPosition, endPoint, markerHeight, 0.36 + 0.08 * pulse, 1.0f);
        }

        if (ScenarioEditorClient.isPlatformMarkerMode()) {
            if (startRailSegment != null) {
                RailTrace startTrace = RailTrace.build(startRailSegment, RailTrace.sampleCount(startRailSegment));
                double startClampedDistance = Math.clamp(startDistanceAlong, 0.0, startTrace.length());
                Vec3 startPoint = startTrace.sampleAtDistance(startClampedDistance).position();
                drawCircle(vertexConsumer, pose, cameraPosition, startPoint, previewHeight, 0.36, 1.0f);
            }

            if (currentRailPoint != null) {
                drawCircle(vertexConsumer, pose, cameraPosition, currentRailPoint, previewHeight, 0.36, 1.0f);
            }

            if (startRailSegment != null && !previewPathSections.isEmpty()) {
                for (PathSection pathSection : previewPathSections) {
                    drawPath(vertexConsumer, pose, cameraPosition, pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), previewHeight, 0.06, 1.0f);
                }
            }
        }

        renderMarkerNames(poseStack, bufferSource);
    }

    private static void renderMarkerNames(PoseStack poseStack, MultiBufferSource bufferSource) {
        Minecraft client = Minecraft.getInstance();
        for (PlatformMarker platformMarker : platformMarkers) {
            if (platformMarker.displayName().isEmpty()) {
                continue;
            }

            Vec3 centerPoint = centerPoint(platformMarker);
            double markerHeight = platformMarkerHeight(client.level, platformMarker);

            DebugRenderer.renderFloatingText(poseStack, bufferSource, platformMarker.displayName(), centerPoint.x, centerPoint.y + markerHeight + 0.9, centerPoint.z, 0xFFFFFF);
        }
    }

    private static Vec3 centerPoint(PlatformMarker platformMarker) {
        if (platformMarker.pathSections().isEmpty()) {
            RailTrace startTrace = RailTrace.build(platformMarker.startPoint().railSegment(), RailTrace.sampleCount(platformMarker.startPoint().railSegment()));
            RailTrace endTrace = RailTrace.build(platformMarker.endPoint().railSegment(), RailTrace.sampleCount(platformMarker.endPoint().railSegment()));
            Vec3 startPoint = startTrace.sampleAtDistance(Math.clamp(platformMarker.startPoint().distanceAlong(), 0.0, startTrace.length())).position();
            Vec3 endPoint = endTrace.sampleAtDistance(Math.clamp(platformMarker.endPoint().distanceAlong(), 0.0, endTrace.length())).position();
            return startPoint.add(endPoint).scale(0.5);
        }

        double totalLength = 0.0;
        for (PathSection pathSection : platformMarker.pathSections()) {
            totalLength += Math.abs(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
        }

        if (totalLength < 1.0e-6) {
            PathSection firstSection = platformMarker.pathSections().get(0);
            RailTrace railTrace = RailTrace.build(firstSection.railSegment(), RailTrace.sampleCount(firstSection.railSegment()));
            return railTrace.sampleAtDistance(Math.clamp(firstSection.startDistanceAlong(), 0.0, railTrace.length())).position();
        }

        double targetDistance = totalLength * 0.5;
        double currentDistance = 0.0;
        for (PathSection pathSection : platformMarker.pathSections()) {
            double sectionLength = Math.abs(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
            if (currentDistance + sectionLength < targetDistance) {
                currentDistance += sectionLength;
                continue;
            }

            double remaining = targetDistance - currentDistance;
            double direction = Math.signum(pathSection.endDistanceAlong() - pathSection.startDistanceAlong());
            double sampleDistance = pathSection.startDistanceAlong() + direction * remaining;
            RailTrace railTrace = RailTrace.build(pathSection.railSegment(), RailTrace.sampleCount(pathSection.railSegment()));
            return railTrace.sampleAtDistance(Math.clamp(sampleDistance, 0.0, railTrace.length())).position();
        }

        PathSection lastSection = platformMarker.pathSections().get(platformMarker.pathSections().size() - 1);
        RailTrace railTrace = RailTrace.build(lastSection.railSegment(), RailTrace.sampleCount(lastSection.railSegment()));
        return railTrace.sampleAtDistance(Math.clamp(lastSection.endDistanceAlong(), 0.0, railTrace.length())).position();
    }

    private static PlatformMarker findHoveredPlatformMarker(RailHit railHit) {
        Vec3 hoveredRailPoint = RailGeometry.sampleAtProgress(railHit.railSegment(), railHit.bestProgress());
        PlatformMarker bestMarker = null;
        double bestDistanceSquared = 0.49;
        for (PlatformMarker platformMarker : platformMarkers) {
            for (PathSection pathSection : platformMarker.pathSections()) {
                RailTrace railTrace = RailTrace.build(pathSection.railSegment(), RailTrace.sampleCount(pathSection.railSegment()));
                RailHit pathHit = railTrace.nearest(hoveredRailPoint);
                double minDistance = Math.min(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) - 0.4;
                double maxDistance = Math.max(pathSection.startDistanceAlong(), pathSection.endDistanceAlong()) + 0.4;
                if (pathHit.bestDistanceAlong() < minDistance || pathHit.bestDistanceAlong() > maxDistance) {
                    continue;
                }

                if (pathHit.bestDistanceSquared() < bestDistanceSquared) {
                    bestDistanceSquared = pathHit.bestDistanceSquared();
                    bestMarker = platformMarker;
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

        List<PathSection> pathSections = buildPathSections(level, startRailSegment, startDistanceAlong, railHit.railSegment(), railHit.bestDistanceAlong());
        if (!pathSections.isEmpty()) {
            PlatformMarker marker = new PlatformMarker(0, "", List.copyOf(pathSections), new SegmentPoint(startRailSegment, startDistanceAlong), new SegmentPoint(railHit.railSegment(), railHit.bestDistanceAlong()));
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
        long tick = level.getGameTime();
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
        if (startSegment == null || endSegment == null) {
            return List.of();
        }

        if (RailGraph.sameSegment(startSegment, endSegment)) {
            return List.of(new PathSection(startSegment, startDistance, endDistance));
        }

        RailTrace startTrace = RailTrace.build(startSegment, RailTrace.sampleCount(startSegment));
        double startLength = startTrace.length();
        List<PathCandidate> pathCandidates = new ArrayList<>();
        Map<String, Double> bestPathCostByState = new HashMap<>();

        addPathCandidate(pathCandidates, bestPathCostByState, new PathCandidate(startSegment.startPos(), startSegment, sectionOrEmpty(startSegment, startDistance, 0.0), startDistance));
        addPathCandidate(pathCandidates, bestPathCostByState, new PathCandidate(startSegment.endPos(), startSegment, sectionOrEmpty(startSegment, startDistance, startLength), startLength - startDistance));

        while (!pathCandidates.isEmpty()) {
            int bestCandidateIndex = 0;
            for (int candidateIndex = 1; candidateIndex < pathCandidates.size(); candidateIndex++) {
                if (pathCandidates.get(candidateIndex).cost() < pathCandidates.get(bestCandidateIndex).cost()) {
                    bestCandidateIndex = candidateIndex;
                }
            }

            PathCandidate pathCandidate = pathCandidates.remove(bestCandidateIndex);

            List<RailSegment> connections = RailGraph.getConnections(level, pathCandidate.nodePos(), pathCandidate.previousSegment());
            for (RailSegment railSegment : connections) {
                RailTrace railTrace = RailTrace.build(railSegment, RailTrace.sampleCount(railSegment));
                double length = railTrace.length();
                boolean entersAtStart = railSegment.startPos().distManhattan(pathCandidate.nodePos()) <= 1;

                if (RailGraph.sameSegment(railSegment, endSegment)) {
                    List<PathSection> sections = new ArrayList<>(pathCandidate.sections());
                    double sectionStart = entersAtStart ? 0.0 : length;
                    if (Math.abs(endDistance - sectionStart) > 1.0e-6) {
                        sections.add(new PathSection(railSegment, sectionStart, endDistance));
                    }
                    return sections;
                }

                BlockPos nextNode = entersAtStart ? railSegment.endPos() : railSegment.startPos();
                List<PathSection> sections = new ArrayList<>(pathCandidate.sections());
                sections.add(new PathSection(railSegment, entersAtStart ? 0.0 : length, entersAtStart ? length : 0.0));
                addPathCandidate(pathCandidates, bestPathCostByState, new PathCandidate(nextNode, railSegment, sections, pathCandidate.cost() + length));
            }
        }

        return List.of();
    }

    private static List<PathSection> sectionOrEmpty(RailSegment railSegment, double startDistance, double endDistance) {
        if (Math.abs(endDistance - startDistance) <= 1.0e-6) {
            return List.of();
        }

        return List.of(new PathSection(railSegment, startDistance, endDistance));
    }

    private static void addPathCandidate(List<PathCandidate> pathCandidates, Map<String, Double> bestPathCostByState, PathCandidate pathCandidate) {
        String key = pathCandidateKey(pathCandidate.nodePos(), pathCandidate.previousSegment());
        Double bestPathCost = bestPathCostByState.get(key);
        if (bestPathCost != null && bestPathCost <= pathCandidate.cost()) {
            return;
        }

        bestPathCostByState.put(key, pathCandidate.cost());
        pathCandidates.add(pathCandidate);
    }

    private static String pathCandidateKey(BlockPos nodePos, RailSegment railSegment) {
        long start = railSegment.startPos().asLong();
        long end = railSegment.endPos().asLong();
        return nodePos.asLong() + ":" + Math.min(start, end) + ":" + Math.max(start, end);
    }

    private static void drawPath(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, RailSegment railSegment, double startDistanceAlong, double endDistanceAlong, double componentHeight, double lineHalfWidth, float alpha) {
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
            drawLineSprite(vertexConsumer, pose, cameraPosition, firstPoint, secondPoint, lineHalfWidth, alpha);
        }
    }

    private static void drawLineSprite(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, Vec3 firstPoint, Vec3 secondPoint, double lineHalfWidth, float alpha) {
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
        drawTexturedQuad(vertexConsumer, pose, firstLeft, secondLeft, secondRight, firstRight, 8.0f / 320.0f, 170.0f / 320.0f, 10.0f / 320.0f, 171.0f / 320.0f, alpha);
    }

    private static void drawCircle(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, Vec3 center, double componentHeight, double size, float alpha) {
        Vec3 localCenter = center.add(0.0, componentHeight + 0.03, 0.0).subtract(cameraPosition);
        Vec3 topLeft = new Vec3(localCenter.x - size, localCenter.y, localCenter.z - size);
        Vec3 topRight = new Vec3(localCenter.x + size, localCenter.y, localCenter.z - size);
        Vec3 bottomRight = new Vec3(localCenter.x + size, localCenter.y, localCenter.z + size);
        Vec3 bottomLeft = new Vec3(localCenter.x - size, localCenter.y, localCenter.z + size);
        drawTexturedQuad(vertexConsumer, pose, topLeft, topRight, bottomRight, bottomLeft, 0.0f / 320.0f, 152.0f / 320.0f, 18.0f / 320.0f, 170.0f / 320.0f, alpha);
    }

    private static double railSegmentComponentHeight(Level level, RailSegment railSegment) {
        ResourceLocation modelId = RailNodeBlockEntity.getSegmentModelId(level, railSegment);
        RailModelRegistry.RailModel railModel = RailModelRegistry.get(modelId);
        if (railModel == null) {
            return 0.0;
        }

        return railModel.componentHeight();
    }

    private static double platformMarkerHeight(Level level, PlatformMarker platformMarker) {
        double markerHeight = 0.0;
        for (PathSection pathSection : platformMarker.pathSections()) {
            markerHeight = Math.max(markerHeight, railSegmentComponentHeight(level, pathSection.railSegment()));
        }

        return markerHeight;
    }

    private static Vec3 segmentPointPosition(SegmentPoint segmentPoint) {
        RailTrace railTrace = RailTrace.build(segmentPoint.railSegment(), RailTrace.sampleCount(segmentPoint.railSegment()));
        double clampedDistance = Math.clamp(segmentPoint.distanceAlong(), 0.0, railTrace.length());
        return railTrace.sampleAtDistance(clampedDistance).position();
    }

    private static void drawTexturedQuad(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, float u0, float v0, float u1, float v1, float alpha) {
        Matrix4f matrix = pose.pose();
        vertexConsumer.addVertex(matrix, (float) p1.x, (float) p1.y, (float) p1.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u0, v0).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p2.x, (float) p2.y, (float) p2.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u1, v0).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p3.x, (float) p3.y, (float) p3.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u1, v1).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p4.x, (float) p4.y, (float) p4.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u0, v1).setOverlay(0).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
    }

    public static void applySyncedMarkers(List<PlatformMarker> markers) {
        platformMarkers.clear();
        platformMarkers.addAll(markers);
        hoveredPlatformMarker = null;
    }

    public static void addSyncedMarker(PlatformMarker marker) {
        platformMarkers.add(marker);
    }

    public static void updateSyncedMarkerName(int markerId, String displayName) {
        for (int markerIndex = 0; markerIndex < platformMarkers.size(); markerIndex++) {
            PlatformMarker marker = platformMarkers.get(markerIndex);
            if (marker.markerId() != markerId) {
                continue;
            }

            platformMarkers.set(markerIndex, new PlatformMarker(marker.markerId(), displayName, marker.pathSections(), marker.startPoint(), marker.endPoint()));
            if (hoveredPlatformMarker != null && hoveredPlatformMarker.markerId() == markerId) {
                hoveredPlatformMarker = platformMarkers.get(markerIndex);
            }

            return;
        }
    }

    public static void removeSyncedMarker(int markerId) {
        for (int markerIndex = 0; markerIndex < platformMarkers.size(); markerIndex++) {
            if (platformMarkers.get(markerIndex).markerId() != markerId) {
                continue;
            }

            platformMarkers.remove(markerIndex);
            if (hoveredPlatformMarker != null && hoveredPlatformMarker.markerId() == markerId) {
                hoveredPlatformMarker = null;
            }

            return;
        }
    }

    public static String markerName(int markerId) {
        for (PlatformMarker platformMarker : platformMarkers) {
            if (platformMarker.markerId() == markerId) {
                return platformMarker.displayName();
            }
        }

        return "";
    }

    public static List<PlatformOption> platformOptions() {
        List<PlatformOption> platformOptions = new ArrayList<>();
        for (PlatformMarker platformMarker : platformMarkers) {
            platformOptions.add(new PlatformOption(platformMarker.markerId(), platformMarker.displayName()));
        }

        return platformOptions;
    }

    private record PathCandidate(BlockPos nodePos, RailSegment previousSegment, List<PathSection> sections, double cost) {}
    public record PlatformOption(int markerId, String displayName) {}
}
