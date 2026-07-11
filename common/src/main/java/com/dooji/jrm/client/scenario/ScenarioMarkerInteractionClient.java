package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioMarkerNameScreen;
import com.dooji.jrm.network.ScenarioMarkerCreatePayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailQuery;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class ScenarioMarkerInteractionClient {
    private ScenarioMarkerInteractionClient() {
    }

    static void updateInteractionState(Minecraft client) {
        Vec3 rayOrigin = client.player.getEyePosition();
        Vec3 rayDirection = client.player.getViewVector(1.0F);
        ScenarioMarkerClient.currentRailHit = RailQuery.raycast(client.level, rayOrigin, rayDirection, ScenarioMarkerClient.raycastRange, 0.65);
        ScenarioMarkerClient.currentRailPoint = ScenarioMarkerClient.currentRailHit == null ? null : RailGeometry.sampleAtProgress(ScenarioMarkerClient.currentRailHit.railSegment(), ScenarioMarkerClient.currentRailHit.bestProgress());
        ScenarioMarkerClient.currentBlockHit = client.hitResult instanceof BlockHitResult blockHitResult && client.hitResult.getType() == HitResult.Type.BLOCK ? blockHitResult : null;
        ScenarioMarkerClient.currentBlockPoint = ScenarioMarkerClient.currentBlockHit == null ? null : ScenarioMarkerClient.currentBlockHit.getLocation();

        if (ScenarioEditorClient.isMarkerMode() && ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM_DOOR) {
            ScenarioMarkerClient.currentPlatformDoorPreview = ScenarioMarkerRenderer.findPlatformDoorPreview(client.level, rayOrigin, rayDirection);
            ScenarioMarkerClient.previewPathSections = List.of();
        } else {
            ScenarioMarkerClient.currentPlatformDoorPreview = null;
        }

        if (ScenarioEditorClient.isMarkerMode()
                && (ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM || ScenarioEditorClient.activeMarkerType() == MarkerType.SIDING)
                && ScenarioMarkerClient.startRailSegment != null
                && ScenarioMarkerClient.currentRailHit != null) {
            ScenarioMarkerClient.previewPathSections = ScenarioRailPathing.buildPathSections(
                    client.level,
                    ScenarioMarkerClient.startRailSegment,
                    ScenarioMarkerClient.startDistanceAlong,
                    ScenarioMarkerClient.currentRailHit.railSegment(),
                    ScenarioMarkerClient.currentRailHit.bestDistanceAlong()
            );
        } else {
            ScenarioMarkerClient.previewPathSections = List.of();
        }

        if (ScenarioEditorClient.isMarkerManageMode()) {
            ScenarioMarkerClient.hoveredMarker = findHoveredDoorMarker(rayOrigin, rayDirection);
            if (ScenarioMarkerClient.hoveredMarker == null) {
                ScenarioMarkerClient.hoveredMarker = findHoveredSoundMarker(rayOrigin, rayDirection);
            }

            if (ScenarioMarkerClient.hoveredMarker == null && ScenarioMarkerClient.currentRailHit != null) {
                ScenarioMarkerClient.hoveredMarker = findHoveredMarker(ScenarioMarkerClient.currentRailHit);
            }
        } else {
            ScenarioMarkerClient.hoveredMarker = null;
        }
    }

    static boolean onUse() {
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

        if (ScenarioMarkerClient.useHandled) {
            return true;
        }

        ScenarioMarkerClient.useHandled = true;
        updateInteractionState(client);

        if (ScenarioEditorClient.isMarkerMode()) {
            if (ScenarioEditorClient.activeMarkerType() == MarkerType.LINK) {
                handleLinkMarkerClick(client.level, ScenarioMarkerClient.currentRailHit);
            } else if (ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM_DOOR) {
                handlePlatformDoorMarkerClick();
            } else if (ScenarioEditorClient.activeMarkerType() == MarkerType.SOUND) {
                handleSoundMarkerClick();
            } else if (ScenarioMarkerClient.currentRailHit != null) {
                handleRightClick(client.level, ScenarioMarkerClient.currentRailHit);
            }
        }

        if (ScenarioEditorClient.isMarkerManageMode() && ScenarioMarkerClient.hoveredMarker != null) {
            client.setScreen(new ScenarioMarkerNameScreen(ScenarioMarkerClient.hoveredMarker));
        }

        return true;
    }

    static Component selectionHint() {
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

        if (ScenarioEditorClient.activeMarkerType() == MarkerType.LINK && ScenarioMarkerClient.pendingLinkBlockPos != null) {
            return Component.translatable("message.jrm.scenario.marker.link_target_selected");
        }

        if ((ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM || ScenarioEditorClient.activeMarkerType() == MarkerType.SIDING) && ScenarioMarkerClient.startRailSegment != null) {
            return Component.translatable(ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM ? "message.jrm.scenario.marker.platform_start_selected" : "message.jrm.scenario.marker.siding_start_selected");
        }

        return switch (ScenarioEditorClient.activeMarkerType()) {
            case PLATFORM -> Component.translatable("message.jrm.scenario.mode.platform");
            case PLATFORM_DOOR -> Component.translatable("message.jrm.scenario.mode.platform_door");
            case SIDING -> Component.translatable("message.jrm.scenario.mode.siding");
            case LINK -> Component.translatable("message.jrm.scenario.mode.link");
            case SOUND -> Component.translatable("message.jrm.scenario.mode.sound");
        };
    }

    static void clearPreview() {
        ScenarioMarkerClient.currentRailHit = null;
        ScenarioMarkerClient.currentRailPoint = null;
        ScenarioMarkerClient.currentBlockHit = null;
        ScenarioMarkerClient.currentBlockPoint = null;
        ScenarioMarkerClient.startRailSegment = null;
        ScenarioMarkerClient.startDistanceAlong = 0.0;
        ScenarioMarkerClient.pendingLinkBlockPos = null;
        ScenarioMarkerClient.currentPlatformDoorPreview = null;
        ScenarioMarkerClient.previewPathSections = List.of();
    }

    private static ScenarioMarkerData findHoveredMarker(RailHit railHit) {
        Vec3 hoveredRailPoint = RailGeometry.sampleAtProgress(railHit.railSegment(), railHit.bestProgress());
        ScenarioMarkerData bestMarker = null;
        double bestDistanceSquared = 0.49;
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            Vec3 startPoint = ScenarioMarkerRenderer.segmentPointPosition(marker, marker.startPoint());
            double startDistanceSquared = hoveredRailPoint.distanceToSqr(startPoint);
            if (bestHoveredMarker(marker, bestMarker, startDistanceSquared, bestDistanceSquared)) {
                bestDistanceSquared = startDistanceSquared;
                bestMarker = marker;
            }

            if (ScenarioMarkerRenderer.shouldDrawEndPoint(marker)) {
                Vec3 endPoint = ScenarioMarkerRenderer.segmentPointPosition(marker, marker.endPoint());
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
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() != MarkerType.PLATFORM_DOOR) {
                continue;
            }

            Vec3 position = ScenarioMarkerRenderer.segmentPointPosition(marker, marker.startPoint());
            double distanceSquared = ScenarioMarkerRenderer.distanceSquaredToViewRay(position, rayOrigin, direction);
            if (distanceSquared < bestDistanceSquared) {
                bestDistanceSquared = distanceSquared;
                bestMarker = marker;
            }
        }

        return bestMarker;
    }

    private static ScenarioMarkerData findHoveredSoundMarker(Vec3 rayOrigin, Vec3 rayDirection) {
        if (rayOrigin == null || rayDirection == null) {
            return null;
        }

        Vec3 direction = rayDirection.normalize();
        ScenarioMarkerData bestMarker = null;
        double bestDistanceSquared = 1.0;
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() != MarkerType.SOUND || marker.soundPosition() == null) {
                continue;
            }

            double distanceSquared = ScenarioMarkerRenderer.distanceSquaredToViewRay(marker.soundPosition(), rayOrigin, direction);
            double threshold = Math.max(1.0, Math.pow(Math.max(0.6, marker.soundHorizontalRadius() * 0.2), 2));
            if (distanceSquared > threshold || distanceSquared >= bestDistanceSquared) {
                continue;
            }

            bestDistanceSquared = distanceSquared;
            bestMarker = marker;
        }

        return bestMarker;
    }

    private static void handleRightClick(Level level, RailHit railHit) {
        Minecraft client = Minecraft.getInstance();
        if (ScenarioMarkerClient.startRailSegment == null) {
            ScenarioMarkerClient.startRailSegment = railHit.railSegment();
            ScenarioMarkerClient.startDistanceAlong = railHit.bestDistanceAlong();
            return;
        }

        RailTrace startTrace = RailTrace.build(ScenarioMarkerClient.startRailSegment, RailTrace.sampleCount(ScenarioMarkerClient.startRailSegment));
        RailTrace endTrace = RailTrace.build(railHit.railSegment(), RailTrace.sampleCount(railHit.railSegment()));
        double startClampedDistance = Math.clamp(ScenarioMarkerClient.startDistanceAlong, 0.0, startTrace.length());
        double endClampedDistance = Math.clamp(railHit.bestDistanceAlong(), 0.0, endTrace.length());
        Vec3 startPoint = startTrace.sampleAtDistance(startClampedDistance).position();
        Vec3 endPoint = endTrace.sampleAtDistance(endClampedDistance).position();
        if (startPoint.distanceToSqr(endPoint) <= 0.09) {
            clearPreview();
            client.player.displayClientMessage(Component.translatable("message.jrm.scenario.marker.canceled"), true);
            return;
        }

        List<PathSection> pathSections = ScenarioRailPathing.buildPathSections(level, ScenarioMarkerClient.startRailSegment, ScenarioMarkerClient.startDistanceAlong, railHit.railSegment(), railHit.bestDistanceAlong());
        if (!pathSections.isEmpty()) {
            ScenarioMarkerData marker = new ScenarioMarkerData(
                    ScenarioEditorClient.activeMarkerType(),
                    0,
                    "",
                    ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM ? ScenarioPlatformMarkerRegistry.defaultDwellSeconds() : 0,
                    ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM ? ScenarioPlatformMarkerRegistry.defaultMinDwellSeconds() : 0,
                    "",
                    ScenarioPlatformMarkerRegistry.defaultStopOffsetMeters(),
                    List.copyOf(pathSections),
                    List.of(),
                    List.of(),
                    new SegmentPoint(ScenarioMarkerClient.startRailSegment, ScenarioMarkerClient.startDistanceAlong),
                    new SegmentPoint(railHit.railSegment(), railHit.bestDistanceAlong()),
                    null,
                    0,
                    "",
                    null,
                    null,
                    0.0,
                    0.0,
                    0.0,
                    "",
                    0.0
            );
            Services.PLATFORM.sendToServer(new ScenarioMarkerCreatePayload(marker));
        } else {
            client.player.displayClientMessage(Component.translatable("message.jrm.scenario.marker.invalid_path"), true);
        }

        clearPreview();
    }

    private static void handlePlatformDoorMarkerClick() {
        if (ScenarioMarkerClient.currentPlatformDoorPreview == null) {
            return;
        }

        ScenarioMarkerData marker = new ScenarioMarkerData(
                MarkerType.PLATFORM_DOOR,
                0,
                "",
                0,
                0,
                "",
                0.0,
                List.of(),
                List.of(),
                List.of(),
                ScenarioMarkerClient.currentPlatformDoorPreview.point(),
                ScenarioMarkerClient.currentPlatformDoorPreview.point(),
                null,
                ScenarioMarkerClient.currentPlatformDoorPreview.platformMarkerId(),
                ScenarioMarkerClient.currentPlatformDoorPreview.side().name(),
                null,
                null,
                0.0,
                0.0,
                0.0,
                "",
                0.0
        );
        Services.PLATFORM.sendToServer(new ScenarioMarkerCreatePayload(marker));
    }

    private static void handleSoundMarkerClick() {
        if (ScenarioMarkerClient.currentBlockHit == null || ScenarioMarkerClient.currentBlockPoint == null) {
            return;
        }

        ScenarioMarkerData marker = new ScenarioMarkerData(
                MarkerType.SOUND,
                0,
                "",
                0,
                0,
                "",
                0.0,
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null,
                0,
                "",
                ScenarioMarkerClient.currentBlockHit.getBlockPos(),
                ScenarioMarkerClient.currentBlockPoint,
                10.0,
                10.0,
                0.0,
                "",
                0.0
        );
        Services.PLATFORM.sendToServer(new ScenarioMarkerCreatePayload(marker));
    }

    private static void handleLinkMarkerClick(Level level, RailHit railHit) {
        Minecraft client = Minecraft.getInstance();
        if (ScenarioMarkerClient.pendingLinkBlockPos == null) {
            ScenarioMarkerClient.pendingLinkBlockPos = lookedLinkTargetPos(client);
            if (ScenarioMarkerClient.pendingLinkBlockPos == null) {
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
                0,
                "",
                0.0,
                List.of(),
                List.of(),
                List.of(),
                point,
                point,
                ScenarioMarkerClient.pendingLinkBlockPos,
                0,
                "",
                null,
                null,
                0.0,
                0.0,
                0.0,
                "",
                0.0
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
}
