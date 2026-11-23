package com.dooji.jrm.client.scenario;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient.LineSprite;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient.MarkerRenderData;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient.PlatformDoorPreview;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient.PlatformDoorRenderData;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient.PlatformDoorSample;
import com.dooji.jrm.rail.RailNodeBlockEntity;
import com.dooji.jrm.rail.RailSegment;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.StopAreaSide;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

public final class ScenarioMarkerRenderer {
    private static final RenderType markerRenderType = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/panel_test.png"));

    private ScenarioMarkerRenderer() {
    }

    static void render(PoseStack poseStack, Vec3 cameraPosition, MultiBufferSource bufferSource) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || !ScenarioEditorClient.isHoldingScenarioEditor(client.player)) {
            return;
        }

        Vec3 playerPosition = client.player.getEyePosition();
        PoseStack.Pose pose = poseStack.last();
        RenderType translucentRenderType = RenderType.entityTranslucent(ResourceLocation.withDefaultNamespace("textures/misc/white.png"));
        double previewHeight = 0.0;
        if (!ScenarioMarkerClient.previewPathSections.isEmpty()) {
            for (PathSection pathSection : ScenarioMarkerClient.previewPathSections) {
                previewHeight = Math.max(previewHeight, railSegmentComponentHeight(client.level, pathSection.railSegment()));
            }
        }

        if (ScenarioMarkerClient.startRailSegment != null) {
            previewHeight = Math.max(previewHeight, railSegmentComponentHeight(client.level, ScenarioMarkerClient.startRailSegment));
        }

        if (ScenarioMarkerClient.currentRailHit != null) {
            previewHeight = Math.max(previewHeight, railSegmentComponentHeight(client.level, ScenarioMarkerClient.currentRailHit.railSegment()));
        }

        if (ScenarioEditorClient.isMarkerMode() && ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM_DOOR) {
            for (ScenarioMarkerData platformMarker : nearbyPlatformMarkers(playerPosition)) {
                previewHeight = Math.max(previewHeight, markerRenderData(client.level, platformMarker).markerHeight());
            }
        }

        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() == MarkerType.GANTRY) {
                continue;
            }

            if (!markerInRange(marker, playerPosition, ScenarioMarkerClient.markerRenderRange)) {
                continue;
            }

            if (ScenarioEditorClient.isMarkerManageMode()
                    && ScenarioMarkerClient.hoveredMarker != null
                    && marker.markerType() == ScenarioMarkerClient.hoveredMarker.markerType()
                    && marker.markerId() == ScenarioMarkerClient.hoveredMarker.markerId()) {
                continue;
            }

            if (marker.markerType() == MarkerType.SOUND) {
                renderSoundPreview(
                        bufferSource,
                        translucentRenderType,
                        pose,
                        cameraPosition,
                        marker.soundPosition(),
                        marker.soundHorizontalRadius(),
                        marker.soundVerticalTop(),
                        marker.soundVerticalBottom(),
                        0.0f
                );
                continue;
            }

            VertexConsumer markerVertexConsumer = bufferSource.getBuffer(markerRenderType);
            MarkerRenderData renderData = markerRenderData(client.level, marker);
            drawCachedPath(markerVertexConsumer, pose, cameraPosition, marker.markerType(), renderData.pathLines(), 0.06, 1.0f);
            drawCircle(markerVertexConsumer, pose, cameraPosition, marker.markerType(), renderData.startPoint(), renderData.markerHeight(), 0.36, 1.0f);

            if (renderData.endPoint() != null) {
                drawCircle(markerVertexConsumer, pose, cameraPosition, marker.markerType(), renderData.endPoint(), renderData.markerHeight(), 0.36, 1.0f);
            }
        }

        if (ScenarioEditorClient.isMarkerManageMode() && ScenarioMarkerClient.hoveredMarker != null && ScenarioMarkerClient.hoveredMarker.markerType() != MarkerType.GANTRY) {
            if (ScenarioMarkerClient.hoveredMarker.markerType() == MarkerType.SOUND) {
                float pulse = (float) ((Math.sin(client.player.tickCount * 0.25) + 1.0) * 0.5);
                renderSoundPreview(
                        bufferSource,
                        translucentRenderType,
                        pose,
                        cameraPosition,
                        ScenarioMarkerClient.hoveredMarker.soundPosition(),
                        ScenarioMarkerClient.hoveredMarker.soundHorizontalRadius(),
                        ScenarioMarkerClient.hoveredMarker.soundVerticalTop(),
                        ScenarioMarkerClient.hoveredMarker.soundVerticalBottom(),
                        pulse
                );
            } else {
                MarkerRenderData renderData = markerRenderData(client.level, ScenarioMarkerClient.hoveredMarker);
                float pulse = (float) ((Math.sin(client.player.tickCount * 0.25) + 1.0) * 0.5);
                VertexConsumer markerVertexConsumer = bufferSource.getBuffer(markerRenderType);
                drawCachedPath(markerVertexConsumer, pose, cameraPosition, ScenarioMarkerClient.hoveredMarker.markerType(), renderData.pathLines(), 0.06 + 0.04 * pulse, 1.0f);
                drawCircle(markerVertexConsumer, pose, cameraPosition, ScenarioMarkerClient.hoveredMarker.markerType(), renderData.startPoint(), renderData.markerHeight(), 0.36 + 0.08 * pulse, 1.0f);
                if (renderData.endPoint() != null) {
                    drawCircle(markerVertexConsumer, pose, cameraPosition, ScenarioMarkerClient.hoveredMarker.markerType(), renderData.endPoint(), renderData.markerHeight(), 0.36 + 0.08 * pulse, 1.0f);
                }
            }
        }

        if (ScenarioEditorClient.isMarkerMode()) {
            if (ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM_DOOR) {
                renderPlatformDoorPreview(client.level, bufferSource.getBuffer(markerRenderType), pose, cameraPosition, previewHeight);
            } else if (ScenarioEditorClient.activeMarkerType() == MarkerType.SOUND) {
                if (ScenarioMarkerClient.currentBlockPoint != null) {
                    renderSoundPreview(bufferSource, translucentRenderType, pose, cameraPosition, ScenarioMarkerClient.currentBlockPoint, 10.0, 10.0, 0.0, 0.25f);
                }
            } else if (ScenarioEditorClient.activeMarkerType() == MarkerType.LINK) {
                if (ScenarioMarkerClient.pendingLinkBlockPos != null && ScenarioMarkerClient.currentRailPoint != null) {
                    VertexConsumer markerVertexConsumer = bufferSource.getBuffer(markerRenderType);
                    drawCircle(markerVertexConsumer, pose, cameraPosition, MarkerType.LINK, ScenarioMarkerClient.currentRailPoint, previewHeight, 0.36, 1.0f);
                }
            } else if (ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM || ScenarioEditorClient.activeMarkerType() == MarkerType.SIDING) {
                VertexConsumer markerVertexConsumer = bufferSource.getBuffer(markerRenderType);
                if (ScenarioMarkerClient.startRailSegment != null) {
                    RailTrace startTrace = RailTrace.build(ScenarioMarkerClient.startRailSegment, RailTrace.sampleCount(ScenarioMarkerClient.startRailSegment));
                    double startClampedDistance = Math.clamp(ScenarioMarkerClient.startDistanceAlong, 0.0, startTrace.length());
                    Vec3 startPoint = startTrace.sampleAtDistance(startClampedDistance).position();
                    drawCircle(markerVertexConsumer, pose, cameraPosition, ScenarioEditorClient.activeMarkerType(), startPoint, previewHeight, 0.36, 1.0f);
                }

                if (ScenarioMarkerClient.currentRailPoint != null) {
                    drawCircle(markerVertexConsumer, pose, cameraPosition, ScenarioEditorClient.activeMarkerType(), ScenarioMarkerClient.currentRailPoint, previewHeight, 0.36, 1.0f);
                }

                if (ScenarioMarkerClient.startRailSegment != null && !ScenarioMarkerClient.previewPathSections.isEmpty()) {
                    for (PathSection pathSection : ScenarioMarkerClient.previewPathSections) {
                        drawPath(markerVertexConsumer, pose, cameraPosition, ScenarioEditorClient.activeMarkerType(), pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), previewHeight, 0.06, 1.0f);
                    }
                }
            }
        }

        renderMarkerNames(poseStack, bufferSource);
    }

    public static void renderPath(PoseStack poseStack, MultiBufferSource buffers, MarkerType markerType, List<PathSection> pathSections, double componentHeight) {
        if (pathSections.isEmpty()) {
            return;
        }

        VertexConsumer consumer = buffers.getBuffer(markerRenderType);
        PoseStack.Pose pose = poseStack.last();
        for (PathSection pathSection : pathSections) {
            drawPath(consumer, pose, Vec3.ZERO, markerType, pathSection.railSegment(), pathSection.startDistanceAlong(), pathSection.endDistanceAlong(), componentHeight, 0.06, 1.0f);
        }

        PathSection first = pathSections.getFirst();
        PathSection last = pathSections.getLast();
        Vec3 start = RailTrace.cached(first.railSegment()).pointAtDistance(first.startDistanceAlong());
        Vec3 end = RailTrace.cached(last.railSegment()).pointAtDistance(last.endDistanceAlong());
        drawCircle(consumer, pose, Vec3.ZERO, markerType, start, componentHeight, 0.36, 1.0f);
        drawCircle(consumer, pose, Vec3.ZERO, markerType, end, componentHeight, 0.36, 1.0f);
    }

    static PlatformDoorPreview findPlatformDoorPreview(Level level, Vec3 rayOrigin, Vec3 rayDirection) {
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
                bestPreview = new PlatformDoorPreview(sample.platformMarkerId(), sample.side(), sample.point(), sample.position());
            }
        }

        return bestPreview;
    }

    static double distanceSquaredToViewRay(Vec3 point, Vec3 rayOrigin, Vec3 rayDirection) {
        Vec3 toPoint = point.subtract(rayOrigin);
        double along = Math.clamp(toPoint.dot(rayDirection), 0.0, ScenarioMarkerClient.raycastRange);
        Vec3 closestPoint = rayOrigin.add(rayDirection.scale(along));
        return point.distanceToSqr(closestPoint);
    }

    static Vec3 segmentPointPosition(ScenarioMarkerData marker, SegmentPoint segmentPoint) {
        return segmentPointPositionUncached(marker, segmentPoint);
    }

    static boolean shouldDrawEndPoint(ScenarioMarkerData marker) {
        return marker.startPoint() != null && marker.endPoint() != null && !samePoint(marker.startPoint(), marker.endPoint());
    }

    private static void renderMarkerNames(PoseStack poseStack, MultiBufferSource bufferSource) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }

        Vec3 playerPosition = client.player.getEyePosition();
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() == MarkerType.GANTRY) {
                continue;
            }

            if (marker.displayName().isEmpty()) {
                continue;
            }

            if (!markerInRange(marker, playerPosition, ScenarioMarkerClient.markerRenderRange)) {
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

    private static void renderPlatformDoorPreview(Level level, VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, double previewHeight) {
        if (level == null) {
            return;
        }

        for (ScenarioMarkerData platformMarker : nearbyPlatformMarkers(cameraPosition)) {
            PlatformDoorRenderData renderData = platformDoorRenderData(level, platformMarker);
            boolean highlightLeft = ScenarioMarkerClient.currentPlatformDoorPreview != null && ScenarioMarkerClient.currentPlatformDoorPreview.platformMarkerId() == platformMarker.markerId() && ScenarioMarkerClient.currentPlatformDoorPreview.side() == StopAreaSide.LEFT;
            boolean highlightRight = ScenarioMarkerClient.currentPlatformDoorPreview != null && ScenarioMarkerClient.currentPlatformDoorPreview.platformMarkerId() == platformMarker.markerId() && ScenarioMarkerClient.currentPlatformDoorPreview.side() == StopAreaSide.RIGHT;
            drawCachedPath(vertexConsumer, pose, cameraPosition, MarkerType.PLATFORM_DOOR, renderData.leftLines(), highlightLeft ? 0.09 : 0.04, highlightLeft ? 1.0f : 0.55f);
            drawCachedPath(vertexConsumer, pose, cameraPosition, MarkerType.PLATFORM_DOOR, renderData.rightLines(), highlightRight ? 0.09 : 0.04, highlightRight ? 1.0f : 0.55f);
        }

        if (ScenarioMarkerClient.currentPlatformDoorPreview != null) {
            drawCircle(vertexConsumer, pose, cameraPosition, MarkerType.PLATFORM_DOOR, ScenarioMarkerClient.currentPlatformDoorPreview.position(), previewHeight, 0.36, 1.0f);
        }
    }

    private static void renderSoundPreview(MultiBufferSource bufferSource, RenderType translucentRenderType, PoseStack.Pose pose, Vec3 cameraPosition, Vec3 position, double horizontalRadius, double verticalTop, double verticalBottom, float pulse) {
        if (position == null) {
            return;
        }

        double lineHalfWidth = 0.06 + 0.04 * pulse;
        double circleSize = 0.36 + 0.08 * pulse;
        VertexConsumer markerVertexConsumer = bufferSource.getBuffer(markerRenderType);
        drawCircle(markerVertexConsumer, pose, cameraPosition, MarkerType.SOUND, position, 0.0, circleSize, 1.0f);

        VertexConsumer translucentVertexConsumer = bufferSource.getBuffer(translucentRenderType);
        Vec3 topPoint = new Vec3(position.x, position.y + verticalTop, position.z);
        drawRibbon(translucentVertexConsumer, pose, cameraPosition, position, topPoint, lineHalfWidth, 1.0f);

        if (horizontalRadius <= 0.0) {
            return;
        }

        int segmentCount = 28;
        Vec3 previousPoint = null;
        for (int segmentIndex = 0; segmentIndex <= segmentCount; segmentIndex++) {
            double angle = Math.PI * 2.0 * segmentIndex / segmentCount;
            Vec3 currentPoint = new Vec3(position.x + Math.cos(angle) * horizontalRadius, position.y, position.z + Math.sin(angle) * horizontalRadius);
            if (previousPoint != null) {
                drawRibbon(translucentVertexConsumer, pose, cameraPosition, previousPoint, currentPoint, lineHalfWidth, 1.0f);
            }

            previousPoint = currentPoint;
        }

        int ringCount = 4;
        if (verticalTop > 0.0) {
            for (int ringIndex = 1; ringIndex < ringCount; ringIndex++) {
                double progress = (double) ringIndex / ringCount;
                double radius = horizontalRadius * Math.sqrt(Math.max(0.0, 1.0 - progress * progress));
                double y = position.y + verticalTop * progress;
                previousPoint = null;
                for (int segmentIndex = 0; segmentIndex <= segmentCount; segmentIndex++) {
                    double angle = Math.PI * 2.0 * segmentIndex / segmentCount;
                    Vec3 currentPoint = new Vec3(position.x + Math.cos(angle) * radius, y, position.z + Math.sin(angle) * radius);
                    if (previousPoint != null) {
                        drawRibbon(translucentVertexConsumer, pose, cameraPosition, previousPoint, currentPoint, lineHalfWidth, 1.0f);
                    }

                    previousPoint = currentPoint;
                }
            }
        }

        if (verticalBottom > 0.0) {
            for (int ringIndex = 1; ringIndex < ringCount; ringIndex++) {
                double progress = (double) ringIndex / ringCount;
                double radius = horizontalRadius * Math.sqrt(Math.max(0.0, 1.0 - progress * progress));
                double y = position.y - verticalBottom * progress;
                previousPoint = null;
                for (int segmentIndex = 0; segmentIndex <= segmentCount; segmentIndex++) {
                    double angle = Math.PI * 2.0 * segmentIndex / segmentCount;
                    Vec3 currentPoint = new Vec3(position.x + Math.cos(angle) * radius, y, position.z + Math.sin(angle) * radius);
                    if (previousPoint != null) {
                        drawRibbon(translucentVertexConsumer, pose, cameraPosition, previousPoint, currentPoint, lineHalfWidth, 1.0f);
                    }

                    previousPoint = currentPoint;
                }
            }
        }

        int sideCount = 4;
        if (verticalTop > 0.0) {
            for (int sideIndex = 0; sideIndex < sideCount; sideIndex++) {
                double angle = Math.PI * 2.0 * sideIndex / sideCount;
                Vec3 currentPoint = new Vec3(position.x + Math.cos(angle) * horizontalRadius, position.y, position.z + Math.sin(angle) * horizontalRadius);
                for (int ringIndex = 1; ringIndex <= ringCount; ringIndex++) {
                    double progress = (double) ringIndex / ringCount;
                    double radius = horizontalRadius * Math.sqrt(Math.max(0.0, 1.0 - progress * progress));
                    Vec3 nextPoint = new Vec3(position.x + Math.cos(angle) * radius, position.y + verticalTop * progress, position.z + Math.sin(angle) * radius);
                    drawRibbon(translucentVertexConsumer, pose, cameraPosition, currentPoint, nextPoint, lineHalfWidth, 1.0f);
                    currentPoint = nextPoint;
                }
            }
        }

        if (verticalBottom > 0.0) {
            for (int sideIndex = 0; sideIndex < sideCount; sideIndex++) {
                double angle = Math.PI * 2.0 * sideIndex / sideCount;
                Vec3 currentPoint = new Vec3(position.x + Math.cos(angle) * horizontalRadius, position.y, position.z + Math.sin(angle) * horizontalRadius);
                for (int ringIndex = 1; ringIndex <= ringCount; ringIndex++) {
                    double progress = (double) ringIndex / ringCount;
                    double radius = horizontalRadius * Math.sqrt(Math.max(0.0, 1.0 - progress * progress));
                    Vec3 nextPoint = new Vec3(position.x + Math.cos(angle) * radius, position.y - verticalBottom * progress, position.z + Math.sin(angle) * radius);
                    drawRibbon(translucentVertexConsumer, pose, cameraPosition, currentPoint, nextPoint, lineHalfWidth, 1.0f);
                    currentPoint = nextPoint;
                }
            }
        }
    }

    private static void drawRibbon(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, Vec3 firstPoint, Vec3 secondPoint, double lineHalfWidth, float alpha) {
        Vec3 localFirstPoint = firstPoint.subtract(cameraPosition);
        Vec3 localSecondPoint = secondPoint.subtract(cameraPosition);
        Vec3 direction = localSecondPoint.subtract(localFirstPoint);
        if (direction.lengthSqr() < 1.0e-6) {
            return;
        }

        Vec3 midpoint = localFirstPoint.add(localSecondPoint).scale(0.5);
        Vec3 toCamera = midpoint.scale(-1.0);
        if (toCamera.lengthSqr() < 1.0e-6) {
            toCamera = new Vec3(0.0, 1.0, 0.0);
        }

        Vec3 sideOffset = direction.cross(toCamera);
        if (sideOffset.lengthSqr() < 1.0e-6) {
            sideOffset = direction.cross(new Vec3(0.0, 1.0, 0.0));
        }

        if (sideOffset.lengthSqr() < 1.0e-6) {
            sideOffset = direction.cross(new Vec3(1.0, 0.0, 0.0));
        }

        sideOffset = sideOffset.normalize().scale(lineHalfWidth);
        Vec3 firstLeft = localFirstPoint.add(sideOffset);
        Vec3 firstRight = localFirstPoint.subtract(sideOffset);
        Vec3 secondLeft = localSecondPoint.add(sideOffset);
        Vec3 secondRight = localSecondPoint.subtract(sideOffset);
        drawTexturedQuad(vertexConsumer, pose, firstLeft, secondLeft, secondRight, firstRight, 0.0f, 0.0f, 1.0f, 1.0f, 132.0f / 255.0f, 116.0f / 255.0f, 1.0f, alpha);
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

    private static List<ScenarioMarkerData> nearbyPlatformMarkers(Vec3 origin) {
        if (origin == null) {
            return List.of();
        }

        double maxDistanceSquared = ScenarioMarkerClient.raycastRange * ScenarioMarkerClient.raycastRange;
        List<ScenarioMarkerData> resolved = new ArrayList<>();
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() != MarkerType.PLATFORM) {
                continue;
            }

            if (markerInRange(marker, origin, ScenarioMarkerClient.raycastRange) && centerPoint(marker).distanceToSqr(origin) <= maxDistanceSquared) {
                resolved.add(marker);
            }
        }

        return resolved;
    }

    private static boolean markerInRange(ScenarioMarkerData marker, Vec3 origin, double range) {
        if (marker.markerType() == MarkerType.SOUND && marker.soundPosition() != null) {
            double extent = Math.max(marker.soundHorizontalRadius(), Math.max(marker.soundVerticalTop(), marker.soundVerticalBottom())) + range;
            return origin.distanceToSqr(marker.soundPosition()) <= extent * extent;
        }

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
        RailTrace railTrace = RailTrace.cached(railSegment);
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
        drawTexturedQuad(vertexConsumer, pose, firstLeft, secondLeft, secondRight, firstRight, uv[0], uv[1], uv[2], uv[3], 1.0f, 1.0f, 1.0f, alpha);
    }

    private static void drawCircle(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 cameraPosition, MarkerType markerType, Vec3 center, double componentHeight, double size, float alpha) {
        Vec3 localCenter = center.add(0.0, componentHeight + 0.03, 0.0).subtract(cameraPosition);
        Vec3 topLeft = new Vec3(localCenter.x - size, localCenter.y, localCenter.z - size);
        Vec3 topRight = new Vec3(localCenter.x + size, localCenter.y, localCenter.z - size);
        Vec3 bottomRight = new Vec3(localCenter.x + size, localCenter.y, localCenter.z + size);
        Vec3 bottomLeft = new Vec3(localCenter.x - size, localCenter.y, localCenter.z + size);
        float[] uv = markerCircleUv(markerType);
        drawTexturedQuad(vertexConsumer, pose, topLeft, topRight, bottomRight, bottomLeft, uv[0], uv[1], uv[2], uv[3], 1.0f, 1.0f, 1.0f, alpha);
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
        MarkerRenderData renderData = ScenarioMarkerClient.cachedMarkerRenderData.get(marker);
        if (renderData == null) {
            renderData = buildMarkerRenderData(level, marker);
            ScenarioMarkerClient.cachedMarkerRenderData.put(marker, renderData);
        }

        return renderData;
    }

    private static PlatformDoorRenderData platformDoorRenderData(Level level, ScenarioMarkerData marker) {
        PlatformDoorRenderData renderData = ScenarioMarkerClient.cachedPlatformDoorRenderData.get(marker);
        if (renderData == null) {
            renderData = buildPlatformDoorRenderData(level, marker);
            ScenarioMarkerClient.cachedPlatformDoorRenderData.put(marker, renderData);
        }

        return renderData;
    }

    private static MarkerRenderData buildMarkerRenderData(Level level, ScenarioMarkerData marker) {
        if (marker.markerType() == MarkerType.SOUND && marker.soundPosition() != null) {
            Vec3 centerPoint = marker.soundPosition();
            Vec3 endPoint = new Vec3(centerPoint.x, centerPoint.y + marker.soundVerticalTop(), centerPoint.z);
            return new MarkerRenderData(List.of(), centerPoint, endPoint, centerPoint, Math.max(marker.soundVerticalTop(), marker.soundVerticalBottom()));
        }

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
        if (marker.markerType() == MarkerType.SOUND) {
            return Math.max(marker.soundVerticalTop(), marker.soundVerticalBottom());
        }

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

    private static void drawTexturedQuad(VertexConsumer vertexConsumer, PoseStack.Pose pose, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, float u0, float v0, float u1, float v1, float red, float green, float blue, float alpha) {
        Matrix4f matrix = pose.pose();
        vertexConsumer.addVertex(matrix, (float) p1.x, (float) p1.y, (float) p1.z).setColor(red, green, blue, alpha).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0x00F000F0).setNormal(pose, 0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p2.x, (float) p2.y, (float) p2.z).setColor(red, green, blue, alpha).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0x00F000F0).setNormal(pose, 0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p3.x, (float) p3.y, (float) p3.z).setColor(red, green, blue, alpha).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0x00F000F0).setNormal(pose, 0.0f, 1.0f, 0.0f);
        vertexConsumer.addVertex(matrix, (float) p4.x, (float) p4.y, (float) p4.z).setColor(red, green, blue, alpha).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0x00F000F0).setNormal(pose, 0.0f, 1.0f, 0.0f);
    }

    private static float[] markerLineUv(MarkerType markerType) {
        return switch (markerType) {
            case PLATFORM -> new float[]{8.0f / 320.0f, 170.0f / 320.0f, 10.0f / 320.0f, 171.0f / 320.0f};
            case PLATFORM_DOOR -> new float[]{8.0f / 320.0f, 170.0f / 320.0f, 10.0f / 320.0f, 171.0f / 320.0f};
            case SIDING -> new float[]{44.0f / 320.0f, 170.0f / 320.0f, 46.0f / 320.0f, 171.0f / 320.0f};
            case LINK -> new float[]{44.0f / 320.0f, 170.0f / 320.0f, 46.0f / 320.0f, 171.0f / 320.0f};
            case SOUND -> new float[]{44.0f / 320.0f, 170.0f / 320.0f, 46.0f / 320.0f, 171.0f / 320.0f};
            case GANTRY -> new float[]{44.0f / 320.0f, 170.0f / 320.0f, 46.0f / 320.0f, 171.0f / 320.0f};
        };
    }

    private static float[] markerCircleUv(MarkerType markerType) {
        return switch (markerType) {
            case PLATFORM -> new float[]{0.0f / 320.0f, 152.0f / 320.0f, 18.0f / 320.0f, 170.0f / 320.0f};
            case PLATFORM_DOOR -> new float[]{18.0f / 320.0f, 152.0f / 320.0f, 36.0f / 320.0f, 170.0f / 320.0f};
            case SIDING -> new float[]{36.0f / 320.0f, 152.0f / 320.0f, 54.0f / 320.0f, 170.0f / 320.0f};
            case LINK -> new float[]{54.0f / 320.0f, 152.0f / 320.0f, 72.0f / 320.0f, 170.0f / 320.0f};
            case SOUND -> new float[]{72.0f / 320.0f, 152.0f / 320.0f, 90.0f / 320.0f, 170.0f / 320.0f};
            case GANTRY -> new float[]{54.0f / 320.0f, 152.0f / 320.0f, 72.0f / 320.0f, 170.0f / 320.0f};
        };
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
}
