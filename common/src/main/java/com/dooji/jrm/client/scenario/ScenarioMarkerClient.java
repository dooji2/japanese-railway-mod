package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioMarkerNameScreen;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.network.ScenarioMarkerCreatePayload;
import com.dooji.jrm.network.ScenarioMarkersRequestPayload;
import com.dooji.jrm.client.scenario.render.RailwayPidsScreen;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailQuery;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.StopAreaSide;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class ScenarioMarkerClient {
    private static final int raycastRange = 48;
    private static final double markerRenderRange = 96.0;
    private static final List<ScenarioMarkerData> markers = new ArrayList<>();
    private static final Map<ScenarioMarkerData, MarkerRenderData> cachedMarkerRenderData = new IdentityHashMap<>();
    private static final Map<ScenarioMarkerData, PlatformDoorRenderData> cachedPlatformDoorRenderData = new IdentityHashMap<>();
    private static RailHit currentRailHit;
    private static Vec3 currentRailPoint;
    private static RailSegment startRailSegment;
    private static double startDistanceAlong;
    private static BlockPos pendingLinkBlockPos;
    private static PlatformDoorPreview currentPlatformDoorPreview;
    private static List<PathSection> previewPathSections = List.of();
    private static ScenarioMarkerData hoveredMarker;
    private static ResourceKey<Level> markerSyncDimension;
    private static boolean useHandled;

    private ScenarioMarkerClient() {
    }

    public static void onClientTick(Minecraft client) {
        if (client.player == null || !client.options.keyUse.isDown()) {
            useHandled = false;
        }

        if (client.level != null && canKeepSyncedMarkers(client)) {
            if (markerSyncDimension == null || !markerSyncDimension.equals(client.level.dimension())) {
                markerSyncDimension = client.level.dimension();
                markers.clear();
                cachedMarkerRenderData.clear();
                cachedPlatformDoorRenderData.clear();
                Services.PLATFORM.sendToServer(new ScenarioMarkersRequestPayload());
            }
        } else {
            markerSyncDimension = null;
            markers.clear();
            cachedMarkerRenderData.clear();
            cachedPlatformDoorRenderData.clear();
        }

        if ((!ScenarioEditorClient.isMarkerMode() && !ScenarioEditorClient.isMarkerManageMode()) || client.level == null || client.player == null) {
            clearPreview();
            hoveredMarker = null;
            return;
        }

        updateInteractionState(client);
    }

    private static void updateInteractionState(Minecraft client) {
        Vec3 rayOrigin = client.player.getEyePosition();
        Vec3 rayDirection = client.player.getViewVector(1.0F);
        currentRailHit = RailQuery.raycast(client.level, rayOrigin, rayDirection, raycastRange, 0.65);
        currentRailPoint = currentRailHit == null ? null : RailGeometry.sampleAtProgress(currentRailHit.railSegment(), currentRailHit.bestProgress());

        if (ScenarioEditorClient.isMarkerMode() && ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM_DOOR) {
            currentPlatformDoorPreview = findPlatformDoorPreview(client.level, rayOrigin, rayDirection);
            previewPathSections = List.of();
        } else {
            currentPlatformDoorPreview = null;
        }

        if (ScenarioEditorClient.isMarkerMode() && ScenarioEditorClient.activeMarkerType() != MarkerType.PLATFORM_DOOR && startRailSegment != null && currentRailHit != null) {
            previewPathSections = ScenarioRailPathing.buildPathSections(client.level, startRailSegment, startDistanceAlong, currentRailHit.railSegment(), currentRailHit.bestDistanceAlong());
        } else {
            previewPathSections = List.of();
        }

        if (ScenarioEditorClient.isMarkerManageMode()) {
            hoveredMarker = findHoveredDoorMarker(rayOrigin, rayDirection);
            if (hoveredMarker == null && currentRailHit != null) {
                hoveredMarker = findHoveredMarker(currentRailHit);
            }
        } else {
            hoveredMarker = null;
        }

    }

    public static boolean onUse() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.screen != null || client.isPaused()) {
            return false;
        }

        if (!ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return false;
        }

        if (!ScenarioEditorClient.isMarkerMode() && !ScenarioEditorClient.isMarkerManageMode()) {
            return false;
        }

        if (useHandled) {
            return true;
        }

        useHandled = true;
        updateInteractionState(client);

        if (ScenarioEditorClient.isMarkerMode()) {
            if (ScenarioEditorClient.activeMarkerType() == MarkerType.LINK) {
                handleLinkMarkerClick(client.level, currentRailHit);
            } else if (ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM_DOOR) {
                handlePlatformDoorMarkerClick();
            } else if (currentRailHit != null) {
                handleRightClick(client.level, currentRailHit);
            }
        }

        if (ScenarioEditorClient.isMarkerManageMode() && hoveredMarker != null) {
            client.setScreen(new ScenarioMarkerNameScreen(hoveredMarker));
        }

        return true;
    }

    public static void render(PoseStack poseStack, Vec3 cameraPosition, VertexConsumer vertexConsumer, MultiBufferSource bufferSource) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return;
        }

        Vec3 playerPosition = client.player.getEyePosition();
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

        if (ScenarioEditorClient.isMarkerMode() && ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM_DOOR) {
            for (ScenarioMarkerData platformMarker : nearbyPlatformMarkers(playerPosition)) {
                previewHeight = Math.max(previewHeight, markerRenderData(client.level, platformMarker).markerHeight());
            }
        }

        for (ScenarioMarkerData marker : markers) {
            if (!markerInRange(marker, playerPosition, markerRenderRange)) {
                continue;
            }

            if (ScenarioEditorClient.isMarkerManageMode() && hoveredMarker != null && marker.markerType() == hoveredMarker.markerType() && marker.markerId() == hoveredMarker.markerId()) {
                continue;
            }

            MarkerRenderData renderData = markerRenderData(client.level, marker);
            drawCachedPath(vertexConsumer, pose, cameraPosition, marker.markerType(), renderData.pathLines(), 0.06, 1.0f);
            drawCircle(vertexConsumer, pose, cameraPosition, marker.markerType(), renderData.startPoint(), renderData.markerHeight(), 0.36, 1.0f);

            if (renderData.endPoint() != null) {
                drawCircle(vertexConsumer, pose, cameraPosition, marker.markerType(), renderData.endPoint(), renderData.markerHeight(), 0.36, 1.0f);
            }
        }

        if (ScenarioEditorClient.isMarkerManageMode() && hoveredMarker != null) {
            MarkerRenderData renderData = markerRenderData(client.level, hoveredMarker);

            float pulse = (float) ((Math.sin(client.player.tickCount * 0.25) + 1.0) * 0.5);
            drawCachedPath(vertexConsumer, pose, cameraPosition, hoveredMarker.markerType(), renderData.pathLines(), 0.06 + 0.04 * pulse, 1.0f);
            drawCircle(vertexConsumer, pose, cameraPosition, hoveredMarker.markerType(), renderData.startPoint(), renderData.markerHeight(), 0.36 + 0.08 * pulse, 1.0f);

            if (renderData.endPoint() != null) {
                drawCircle(vertexConsumer, pose, cameraPosition, hoveredMarker.markerType(), renderData.endPoint(), renderData.markerHeight(), 0.36 + 0.08 * pulse, 1.0f);
            }
        }

        if (ScenarioEditorClient.isMarkerMode()) {
            if (ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM_DOOR) {
                renderPlatformDoorPreview(client.level, vertexConsumer, pose, cameraPosition, previewHeight);
            } else {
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
        }

        renderMarkerNames(poseStack, bufferSource);
    }

    public static Component selectionHint() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return null;
        }

        if (ScenarioEditorClient.isMarkerManageMode()) {
            return Component.translatable("message.jrm.scenario.mode.manage");
        }

        if (!ScenarioEditorClient.isMarkerMode()) {
            return null;
        }

        if (ScenarioEditorClient.activeMarkerType() == MarkerType.LINK && pendingLinkBlockPos != null) {
            return Component.translatable("message.jrm.scenario.marker.link_target_selected");
        }

        if (ScenarioEditorClient.activeMarkerType() != MarkerType.PLATFORM_DOOR && startRailSegment != null) {
            return Component.translatable("message.jrm.scenario.marker.first_point");
        }

        return switch (ScenarioEditorClient.activeMarkerType()) {
            case PLATFORM -> Component.translatable("message.jrm.scenario.mode.platform");
            case PLATFORM_DOOR -> Component.translatable("message.jrm.scenario.mode.platform_door");
            case SIDING -> Component.translatable("message.jrm.scenario.mode.siding");
            case LINK -> Component.translatable("message.jrm.scenario.mode.link");
        };
    }

    private static void renderMarkerNames(PoseStack poseStack, MultiBufferSource bufferSource) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }

        Vec3 playerPosition = client.player.getEyePosition();
        for (ScenarioMarkerData marker : markers) {
            if (marker.displayName().isEmpty()) {
                continue;
            }

            if (!markerInRange(marker, playerPosition, markerRenderRange)) {
                continue;
            }

            MarkerRenderData renderData = markerRenderData(client.level, marker);
            Vec3 centerPoint = renderData.centerPoint();
            DebugRenderer.renderFloatingText(poseStack, bufferSource, marker.displayName(), centerPoint.x, centerPoint.y + renderData.markerHeight() + 0.9, centerPoint.z, 0xFFFFFF);
        }
    }

    private static Vec3 centerPoint(ScenarioMarkerData marker) {
        return markerRenderData(Minecraft.getInstance().level, marker).centerPoint();
    }

    private static ScenarioMarkerData findHoveredMarker(RailHit railHit) {
        Vec3 hoveredRailPoint = RailGeometry.sampleAtProgress(railHit.railSegment(), railHit.bestProgress());
        ScenarioMarkerData bestMarker = null;
        double bestDistanceSquared = 0.49;
        for (ScenarioMarkerData marker : markers) {
            Vec3 startPoint = segmentPointPosition(marker, marker.startPoint());
            double startDistanceSquared = hoveredRailPoint.distanceToSqr(startPoint);
            if (bestHoveredMarker(marker, bestMarker, startDistanceSquared, bestDistanceSquared)) {
                bestDistanceSquared = startDistanceSquared;
                bestMarker = marker;
            }

            if (shouldDrawEndPoint(marker)) {
                Vec3 endPoint = segmentPointPosition(marker, marker.endPoint());
                double endDistanceSquared = hoveredRailPoint.distanceToSqr(endPoint);
                if (bestHoveredMarker(marker, bestMarker, endDistanceSquared, bestDistanceSquared)) {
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

                if (bestHoveredMarker(marker, bestMarker, pathHit.bestDistanceSquared(), bestDistanceSquared)) {
                    bestDistanceSquared = pathHit.bestDistanceSquared();
                    bestMarker = marker;
                }
            }
        }

        return bestMarker;
    }

    private static boolean bestHoveredMarker(ScenarioMarkerData candidate, ScenarioMarkerData current, double candidateDistSq, double currentDistSq) {
        boolean candidateLinkHit = candidate.markerType() == MarkerType.LINK && candidateDistSq <= 0.16;
        boolean currentLinkHit = current != null && current.markerType() == MarkerType.LINK && currentDistSq <= 0.16;

        if (currentLinkHit && candidate.markerType() != MarkerType.LINK) {
            return false;
        }

        if (candidateLinkHit && (current == null || current.markerType() != MarkerType.LINK)) {
            return true;
        }

        if (candidateDistSq < currentDistSq) {
            return true;
        }

        return false;
    }

    private static ScenarioMarkerData findHoveredDoorMarker(Vec3 rayOrigin, Vec3 rayDirection) {
        if (rayOrigin == null || rayDirection == null) {
            return null;
        }

        Vec3 direction = rayDirection.normalize();
        ScenarioMarkerData bestMarker = null;
        double bestDistanceSquared = 0.64;
        for (ScenarioMarkerData marker : markers) {
            if (marker.markerType() != MarkerType.PLATFORM_DOOR) {
                continue;
            }

            Vec3 position = segmentPointPosition(marker, marker.startPoint());
            double distanceSquared = distanceSquaredToViewRay(position, rayOrigin, direction);
            if (distanceSquared < bestDistanceSquared) {
                bestDistanceSquared = distanceSquared;
                bestMarker = marker;
            }
        }

        return bestMarker;
    }

    private static void handleRightClick(Level level, RailHit railHit) {
        Minecraft client = Minecraft.getInstance();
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
            client.player.displayClientMessage(Component.translatable("message.jrm.scenario.marker.canceled"), true);
            return;
        }

        List<PathSection> pathSections = ScenarioRailPathing.buildPathSections(level, startRailSegment, startDistanceAlong, railHit.railSegment(), railHit.bestDistanceAlong());
        if (!pathSections.isEmpty()) {
            ScenarioMarkerData marker = new ScenarioMarkerData(
                    ScenarioEditorClient.activeMarkerType(),
                    0,
                    "",
                    ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM ? ScenarioPlatformMarkerRegistry.defaultDwellSeconds() : 0,
                    "",
                    ScenarioPlatformMarkerRegistry.defaultStopOffsetMeters(),
                    List.copyOf(pathSections),
                    List.of(),
                    List.of(),
                    new SegmentPoint(startRailSegment, startDistanceAlong),
                    new SegmentPoint(railHit.railSegment(), railHit.bestDistanceAlong()),
                    null,
                    0,
                    ""
            );
            Services.PLATFORM.sendToServer(new ScenarioMarkerCreatePayload(marker));
        } else {
            client.player.displayClientMessage(Component.translatable("message.jrm.scenario.marker.invalid_path"), true);
        }

        clearPreview();
    }

    private static void handlePlatformDoorMarkerClick() {
        if (currentPlatformDoorPreview == null) {
            return;
        }

        ScenarioMarkerData marker = new ScenarioMarkerData(
                MarkerType.PLATFORM_DOOR,
                0,
                "",
                0,
                "",
                0.0,
                List.of(),
                List.of(),
                List.of(),
                currentPlatformDoorPreview.point(),
                currentPlatformDoorPreview.point(),
                null,
                currentPlatformDoorPreview.platformMarkerId(),
                currentPlatformDoorPreview.side().name()
        );
        Services.PLATFORM.sendToServer(new ScenarioMarkerCreatePayload(marker));
    }

    private static void handleLinkMarkerClick(Level level, RailHit railHit) {
        Minecraft client = Minecraft.getInstance();
        if (pendingLinkBlockPos == null) {
            pendingLinkBlockPos = lookedLinkTargetPos(client);
            if (pendingLinkBlockPos == null) {
                client.player.displayClientMessage(Component.translatable("message.jrm.scenario.marker.link_target_missing"), true);
            }
            return;
        }

        if (railHit == null) {
            client.player.displayClientMessage(Component.translatable("message.jrm.scenario.marker.link_rail_missing"), true);
            return;
        }

        SegmentPoint point = new SegmentPoint(railHit.railSegment(), railHit.bestDistanceAlong());
        ScenarioMarkerData marker = new ScenarioMarkerData(
                MarkerType.LINK,
                0,
                "",
                0,
                "",
                0.0,
                List.of(),
                List.of(),
                List.of(),
                point,
                point,
                pendingLinkBlockPos,
                0,
                ""
        );
        Services.PLATFORM.sendToServer(new ScenarioMarkerCreatePayload(marker));
        clearPreview();
    }

    private static BlockPos lookedLinkTargetPos(Minecraft client) {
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
        currentPlatformDoorPreview = null;
        previewPathSections = List.of();
    }

    private static void renderPlatformDoorPreview(Level level, VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, double previewHeight) {
        if (level == null) {
            return;
        }

        for (ScenarioMarkerData platformMarker : nearbyPlatformMarkers(cameraPosition)) {
            PlatformDoorRenderData renderData = platformDoorRenderData(level, platformMarker);
            boolean highlightLeft = currentPlatformDoorPreview != null && currentPlatformDoorPreview.platformMarkerId() == platformMarker.markerId() && currentPlatformDoorPreview.side() == StopAreaSide.LEFT;
            boolean highlightRight = currentPlatformDoorPreview != null && currentPlatformDoorPreview.platformMarkerId() == platformMarker.markerId() && currentPlatformDoorPreview.side() == StopAreaSide.RIGHT;
            drawCachedPath(vertexConsumer, pose, cameraPosition, MarkerType.PLATFORM_DOOR, renderData.leftLines(), highlightLeft ? 0.09 : 0.04, highlightLeft ? 1.0f : 0.55f);
            drawCachedPath(vertexConsumer, pose, cameraPosition, MarkerType.PLATFORM_DOOR, renderData.rightLines(), highlightRight ? 0.09 : 0.04, highlightRight ? 1.0f : 0.55f);
        }

        if (currentPlatformDoorPreview != null) {
            drawCircle(vertexConsumer, pose, cameraPosition, MarkerType.PLATFORM_DOOR, currentPlatformDoorPreview.position(), previewHeight, 0.36, 1.0f);
        }
    }

    private static void addStopAreaPath(List<LineSprite> lineSprites, PathSection pathSection, StopAreaSide stopAreaSide, double componentHeight) {
        double startDistance = pathSection.startDistanceAlong();
        double endDistance = pathSection.endDistanceAlong();
        double delta = endDistance - startDistance;
        int sampleCount = Math.max(2, (int) Math.ceil(Math.abs(delta) / 0.4));
        for (int sampleIndex = 0; sampleIndex < sampleCount; sampleIndex++) {
            double sampleStartProgress = (double) sampleIndex / sampleCount;
            double sampleEndProgress = (double) (sampleIndex + 1) / sampleCount;
            double firstDistance = startDistance + delta * sampleStartProgress;
            double secondDistance = startDistance + delta * sampleEndProgress;
            Vec3 firstPoint = ScenarioPlatformMarkerRegistry.stopAreaPosition(pathSection, firstDistance, stopAreaSide).add(0.0, componentHeight + 0.02, 0.0);
            Vec3 secondPoint = ScenarioPlatformMarkerRegistry.stopAreaPosition(pathSection, secondDistance, stopAreaSide).add(0.0, componentHeight + 0.02, 0.0);
            lineSprites.add(new LineSprite(firstPoint, secondPoint));
        }
    }

    private static PlatformDoorPreview findPlatformDoorPreview(Level level, Vec3 rayOrigin, Vec3 rayDirection) {
        if (level == null || rayOrigin == null || rayDirection == null) {
            return null;
        }

        Vec3 direction = rayDirection.normalize();
        PlatformDoorPreview bestPreview = null;
        double bestDistanceSquared = 0.64;
        for (ScenarioMarkerData platformMarker : nearbyPlatformMarkers(rayOrigin)) {
            PlatformDoorRenderData renderData = platformDoorRenderData(level, platformMarker);
            for (PlatformDoorSample sample : renderData.samples()) {
                double distanceSquared = distanceSquaredToViewRay(sample.position(), rayOrigin, direction);
                if (distanceSquared > bestDistanceSquared) {
                    continue;
                }

                bestDistanceSquared = distanceSquared;
                bestPreview = new PlatformDoorPreview(sample.platformMarkerId(), sample.side(), sample.point(), sample.position(), distanceSquared);
            }
        }

        return bestPreview;
    }

    private static double distanceSquaredToViewRay(Vec3 point, Vec3 rayOrigin, Vec3 rayDirection) {
        Vec3 toPoint = point.subtract(rayOrigin);
        double along = Math.clamp(toPoint.dot(rayDirection), 0.0, raycastRange);
        Vec3 closestPoint = rayOrigin.add(rayDirection.scale(along));
        return point.distanceToSqr(closestPoint);
    }

    private static List<ScenarioMarkerData> nearbyPlatformMarkers(Vec3 origin) {
        if (origin == null) {
            return List.of();
        }

        double maxDistanceSquared = raycastRange * raycastRange;
        List<ScenarioMarkerData> resolved = new ArrayList<>();
        for (ScenarioMarkerData marker : markers) {
            if (marker.markerType() != MarkerType.PLATFORM) {
                continue;
            }

            if (markerInRange(marker, origin, raycastRange) && centerPoint(marker).distanceToSqr(origin) <= maxDistanceSquared) {
                resolved.add(marker);
            }
        }

        return resolved;
    }

    private static boolean markerInRange(ScenarioMarkerData marker, Vec3 origin, double range) {
        if (marker.pathSections().isEmpty()) {
            return segmentPointInRange(marker.startPoint(), origin, range) || segmentPointInRange(marker.endPoint(), origin, range);
        }

        for (PathSection pathSection : marker.pathSections()) {
            if (railSegmentInRange(pathSection.railSegment(), origin, range)) {
                return true;
            }
        }

        return false;
    }

    private static boolean segmentPointInRange(SegmentPoint segmentPoint, Vec3 origin, double range) {
        return segmentPoint != null && railSegmentInRange(segmentPoint.railSegment(), origin, range);
    }

    private static boolean railSegmentInRange(RailSegment railSegment, Vec3 origin, double range) {
        double minX = Math.min(railSegment.startPos().getX(), railSegment.endPos().getX()) - range;
        double maxX = Math.max(railSegment.startPos().getX(), railSegment.endPos().getX()) + range;
        double minY = Math.min(railSegment.startPos().getY(), railSegment.endPos().getY()) - range;
        double maxY = Math.max(railSegment.startPos().getY(), railSegment.endPos().getY()) + range;
        double minZ = Math.min(railSegment.startPos().getZ(), railSegment.endPos().getZ()) - range;
        double maxZ = Math.max(railSegment.startPos().getZ(), railSegment.endPos().getZ()) + range;
        return origin.x >= minX && origin.x <= maxX && origin.y >= minY && origin.y <= maxY && origin.z >= minZ && origin.z <= maxZ;
    }

    private static StopAreaSide stopAreaSide(String raw) {
        return "RIGHT".equalsIgnoreCase(raw) ? StopAreaSide.RIGHT : StopAreaSide.LEFT;
    }

    private static void drawPath(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, MarkerType markerType, RailSegment railSegment, double startDistanceAlong, double endDistanceAlong, double componentHeight, double lineHalfWidth, float alpha) {
        List<LineSprite> lineSprites = new ArrayList<>();
        addPath(lineSprites, railSegment, startDistanceAlong, endDistanceAlong, componentHeight);
        drawCachedPath(vertexConsumer, pose, cameraPosition, markerType, lineSprites, lineHalfWidth, alpha);
    }

    private static void addPath(List<LineSprite> lineSprites, RailSegment railSegment, double startDistanceAlong, double endDistanceAlong, double componentHeight) {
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
            lineSprites.add(new LineSprite(firstPoint, secondPoint));
        }
    }

    private static void drawCachedPath(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, MarkerType markerType, List<LineSprite> lineSprites, double lineHalfWidth, float alpha) {
        for (LineSprite lineSprite : lineSprites) {
            drawLineSprite(vertexConsumer, pose, cameraPosition, markerType, lineSprite.firstPoint(), lineSprite.secondPoint(), lineHalfWidth, alpha);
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

    private static MarkerRenderData markerRenderData(Level level, ScenarioMarkerData marker) {
        MarkerRenderData renderData = cachedMarkerRenderData.get(marker);
        if (renderData == null) {
            renderData = buildMarkerRenderData(level, marker);
            cachedMarkerRenderData.put(marker, renderData);
        }

        return renderData;
    }

    private static PlatformDoorRenderData platformDoorRenderData(Level level, ScenarioMarkerData marker) {
        PlatformDoorRenderData renderData = cachedPlatformDoorRenderData.get(marker);
        if (renderData == null) {
            renderData = buildPlatformDoorRenderData(level, marker);
            cachedPlatformDoorRenderData.put(marker, renderData);
        }

        return renderData;
    }

    private static MarkerRenderData buildMarkerRenderData(Level level, ScenarioMarkerData marker) {
        double markerHeight = markerHeightUncached(level, marker);
        List<LineSprite> pathLines = new ArrayList<>();
        for (PathSection pathSection : marker.pathSections()) {
            addPath(pathLines, pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), markerHeight);
        }

        Vec3 startPoint = segmentPointPositionUncached(marker, marker.startPoint());
        Vec3 endPoint = shouldDrawEndPoint(marker) ? segmentPointPositionUncached(marker, marker.endPoint()) : null;
        Vec3 centerPoint;
        if (marker.pathSections().isEmpty()) {
            centerPoint = endPoint == null ? startPoint : startPoint.add(endPoint).scale(0.5);
        } else {
            centerPoint = segmentPointPositionUncached(ScenarioRailPathing.midpoint(marker.pathSections()));
        }

        return new MarkerRenderData(pathLines, startPoint, endPoint, centerPoint, markerHeight);
    }

    private static PlatformDoorRenderData buildPlatformDoorRenderData(Level level, ScenarioMarkerData marker) {
        double markerHeight = markerRenderData(level, marker).markerHeight();
        List<LineSprite> leftLines = new ArrayList<>();
        List<LineSprite> rightLines = new ArrayList<>();
        List<PlatformDoorSample> samples = new ArrayList<>();
        for (PathSection pathSection : marker.pathSections()) {
            addStopAreaPath(leftLines, pathSection, StopAreaSide.LEFT, markerHeight);
            addStopAreaPath(rightLines, pathSection, StopAreaSide.RIGHT, markerHeight);
            addPlatformDoorSamples(samples, marker.markerId(), pathSection, StopAreaSide.LEFT);
            addPlatformDoorSamples(samples, marker.markerId(), pathSection, StopAreaSide.RIGHT);
        }

        return new PlatformDoorRenderData(leftLines, rightLines, samples);
    }

    private static void addPlatformDoorSamples(List<PlatformDoorSample> samples, int platformMarkerId, PathSection pathSection, StopAreaSide stopAreaSide) {
        double startDistance = pathSection.startDistanceAlong();
        double endDistance = pathSection.endDistanceAlong();
        double delta = endDistance - startDistance;
        int sampleCount = Math.max(2, (int) Math.ceil(Math.abs(delta) / 0.35));
        for (int sampleIndex = 0; sampleIndex <= sampleCount; sampleIndex++) {
            double alpha = (double) sampleIndex / sampleCount;
            double distanceAlong = startDistance + delta * alpha;
            Vec3 samplePosition = ScenarioPlatformMarkerRegistry.stopAreaPosition(pathSection, distanceAlong, stopAreaSide);
            samples.add(new PlatformDoorSample(platformMarkerId, stopAreaSide, new SegmentPoint(pathSection.railSegment(), distanceAlong), samplePosition));
        }
    }

    private static double markerHeightUncached(Level level, ScenarioMarkerData marker) {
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

    private static Vec3 segmentPointPosition(ScenarioMarkerData marker, SegmentPoint segmentPoint) {
        return segmentPointPositionUncached(marker, segmentPoint);
    }

    private static Vec3 segmentPointPositionUncached(ScenarioMarkerData marker, SegmentPoint segmentPoint) {
        if (segmentPoint == null) {
            return Vec3.ZERO;
        }

        if (marker != null && marker.markerType() == MarkerType.PLATFORM_DOOR) {
            StopAreaSide stopAreaSide = stopAreaSide(marker.stopAreaSide());
            Vec3 stopAreaPosition = ScenarioPlatformMarkerRegistry.stopAreaPosition(segmentPoint, stopAreaSide);
            if (stopAreaPosition != null) {
                return stopAreaPosition;
            }
        }

        return segmentPointPositionUncached(segmentPoint);
    }

    private static Vec3 segmentPointPositionUncached(SegmentPoint segmentPoint) {
        RailTrace railTrace = RailTrace.build(segmentPoint.railSegment(), RailTrace.sampleCount(segmentPoint.railSegment()));
        double clampedDistance = Math.clamp(segmentPoint.distanceAlong(), 0.0, railTrace.length());
        return railTrace.sampleAtDistance(clampedDistance).position();
    }

    private static void drawTexturedQuad(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, float u0, float v0, float u1, float v1, float alpha) {
        Matrix4f matrix = pose.pose();
        vertexConsumer.addVertex(matrix, (float) p1.x, (float) p1.y, (float) p1.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p2.x, (float) p2.y, (float) p2.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p3.x, (float) p3.y, (float) p3.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p4.x, (float) p4.y, (float) p4.z).setColor(1.0f, 1.0f, 1.0f, alpha).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0x00F000F0).setNormal(0.0f, 1.0f, 0.0f);
    }

    private static float[] markerLineUv(MarkerType markerType) {
        return switch (markerType) {
            case PLATFORM -> new float[]{8.0f / 320.0f, 170.0f / 320.0f, 10.0f / 320.0f, 171.0f / 320.0f};
            case PLATFORM_DOOR -> new float[]{8.0f / 320.0f, 170.0f / 320.0f, 10.0f / 320.0f, 171.0f / 320.0f};
            case SIDING -> new float[]{44.0f / 320.0f, 170.0f / 320.0f, 46.0f / 320.0f, 171.0f / 320.0f};
            case LINK -> new float[]{44.0f / 320.0f, 170.0f / 320.0f, 46.0f / 320.0f, 171.0f / 320.0f};
        };
    }

    private static float[] markerCircleUv(MarkerType markerType) {
        return switch (markerType) {
            case PLATFORM -> new float[]{0.0f / 320.0f, 152.0f / 320.0f, 18.0f / 320.0f, 170.0f / 320.0f};
            case PLATFORM_DOOR -> new float[]{18.0f / 320.0f, 152.0f / 320.0f, 35.0f / 320.0f, 169.0f / 320.0f};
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
        cachedMarkerRenderData.clear();
        cachedPlatformDoorRenderData.clear();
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
            cachedMarkerRenderData.remove(marker);
            cachedPlatformDoorRenderData.remove(marker);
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
            cachedMarkerRenderData.remove(marker);
            cachedPlatformDoorRenderData.remove(marker);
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

            options.add(new MarkerOption(marker.markerId(), marker.displayName(), marker.platformNumber()));
        }

        return options;
    }

    private static boolean canKeepSyncedMarkers(Minecraft client) {
        return client.player != null && (ScenarioEditorClient.isHoldingScenarioEditor(client.player) || client.screen instanceof RailwayPidsScreen);
    }

    private record MarkerRenderData(List<LineSprite> pathLines, Vec3 startPoint, Vec3 endPoint, Vec3 centerPoint, double markerHeight) {}
    private record PlatformDoorRenderData(List<LineSprite> leftLines, List<LineSprite> rightLines, List<PlatformDoorSample> samples) {}
    private record PlatformDoorSample(int platformMarkerId, StopAreaSide side, SegmentPoint point, Vec3 position) {}
    private record LineSprite(Vec3 firstPoint, Vec3 secondPoint) {}
    public record MarkerOption(int markerId, String displayName, String platformNumber) {}
    private record PlatformDoorPreview(int platformMarkerId, StopAreaSide side, SegmentPoint point, Vec3 position, double distanceSquared) {}
}
