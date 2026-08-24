package com.dooji.jrm.client.scenario;

import com.dooji.jrm.client.gui.ScenarioMarkerNameScreen;
import com.dooji.jrm.client.hud.SelectionHintHud;
import com.dooji.jrm.client.model.GantryModelRegistry;
import com.dooji.jrm.client.model.GantryModelRegistry.ConnectionPoint;
import com.dooji.jrm.client.model.GantryModelRegistry.GantryModel;
import com.dooji.jrm.client.obj.ObjModel.RaycastHit;
import com.dooji.jrm.network.ScenarioGantryConnectionPayload;
import com.dooji.jrm.network.ScenarioMarkerCreatePayload;
import com.dooji.jrm.network.ScenarioMarkerDeletePayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.rail.RailGeometry;
import com.dooji.jrm.rail.RailHit;
import com.dooji.jrm.rail.RailQuery;
import com.dooji.jrm.rail.RailTrace;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.MarkerType;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryConnectionSelection;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryMarker;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.WireType;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class ScenarioMarkerInteractionClient {
    private static final List<GantryPoint> selectedGantryPoints = new ArrayList<>();
    private static ResourceKey<Level> selectedGantryDimension;
    private static WireType selectedWireType;
    private static int lastGantryMarkerId;
    private static GantryMarker pendingGantryMarker;
    private static ResourceKey<Level> gantryPlacementDimension;

    private ScenarioMarkerInteractionClient() {
    }

    static void updateInteractionState(Minecraft client) {
        Vec3 rayOrigin = client.player.getEyePosition();
        Vec3 rayDirection = client.player.getViewVector(1.0F);
        if (ScenarioEditorClient.isMarkerMode() && ScenarioEditorClient.activeMarkerType() == MarkerType.GANTRY) {
            GantryModel gantryModel = GantryModelRegistry.get(ScenarioEditorClient.activeGantryModelId());
            ScenarioMarkerClient.currentRailGroupHit = gantryModel == null ? null : RailQuery.raycastGroup(client.level, rayOrigin, rayDirection, ScenarioMarkerClient.raycastRange, 0.65, gantryModel.tracks());
            ScenarioMarkerClient.currentRailHit = null;
            ScenarioMarkerClient.currentRailPoint = null;
        } else {
            ScenarioMarkerClient.currentRailGroupHit = null;
            ScenarioMarkerClient.currentRailHit = RailQuery.raycast(client.level, rayOrigin, rayDirection, ScenarioMarkerClient.raycastRange, 0.65);
            ScenarioMarkerClient.currentRailPoint = ScenarioMarkerClient.currentRailHit == null ? null : RailGeometry.sampleAtProgress(ScenarioMarkerClient.currentRailHit.railSegment(), ScenarioMarkerClient.currentRailHit.bestProgress());
        }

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
            ScenarioMarkerClient.hoveredMarker = findHoveredGantryMarker(rayOrigin, rayDirection);
            if (ScenarioMarkerClient.hoveredMarker == null) {
                ScenarioMarkerClient.hoveredMarker = findHoveredDoorMarker(rayOrigin, rayDirection);
            }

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

        WireType wireType = wireType(client.player);
        if (wireType == null && (!ScenarioEditorClient.isHoldingScenarioEditor(client.player) || !ScenarioEditorClient.isMarkerMode() && !ScenarioEditorClient.isMarkerManageMode())) {
            return false;
        }

        if (ScenarioMarkerClient.useHandled) {
            return true;
        }

        ScenarioMarkerClient.useHandled = true;
        if (wireType != null) {
            handleWireClick(client, wireType);
            return true;
        }

        updateInteractionState(client);

        if (ScenarioEditorClient.isMarkerMode()) {
            if (ScenarioEditorClient.activeMarkerType() == MarkerType.LINK) {
                handleLinkMarkerClick(client.level, ScenarioMarkerClient.currentRailHit);
            } else if (ScenarioEditorClient.activeMarkerType() == MarkerType.PLATFORM_DOOR) {
                handlePlatformDoorMarkerClick();
            } else if (ScenarioEditorClient.activeMarkerType() == MarkerType.SOUND) {
                handleSoundMarkerClick();
            } else if (ScenarioEditorClient.activeMarkerType() == MarkerType.GANTRY) {
                handleGantryMarkerClick(client);
            } else if (ScenarioMarkerClient.currentRailHit != null) {
                handleRightClick(client.level, ScenarioMarkerClient.currentRailHit);
            }
        }

        if (ScenarioEditorClient.isMarkerManageMode() && ScenarioMarkerClient.hoveredMarker != null) {
            ScenarioMarkerData hoveredMarker = ScenarioMarkerClient.hoveredMarker;
            if (hoveredMarker.markerType() == MarkerType.GANTRY) {
                client.setScreen(new ConfirmScreen(
                        confirmed -> {
                            if (confirmed) {
                                Services.PLATFORM.sendToServer(new ScenarioMarkerDeletePayload(hoveredMarker.markerType(), hoveredMarker.markerId()));
                            }

                            client.setScreen(null);
                        },
                        Component.translatable("screen.jrm.scenario_gantry_marker.delete.title"),
                        Component.empty(),
                        Component.translatable("screen.jrm.scenario_platform_marker_name.delete"),
                        CommonComponents.GUI_CANCEL
                ));
            } else {
                client.setScreen(new ScenarioMarkerNameScreen(hoveredMarker));
            }
        }

        return true;
    }

    static Component selectionHint() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return null;
        }

        WireType wireType = wireType(client.player);
        if (wireType == WireType.AUXILIARY) {
            return Component.translatable(selectedGantryPoints.isEmpty() ? "message.jrm.auxiliary_wire.hint.select_start" : "message.jrm.auxiliary_wire.hint.select_end");
        }

        if (wireType == WireType.CATENARY) {
            return Component.translatable(switch (selectedGantryPoints.size()) {
                case 0 -> "message.jrm.catenary_wire.hint.select_first_point";
                case 1 -> "message.jrm.catenary_wire.hint.select_second_point";
                case 2 -> "message.jrm.catenary_wire.hint.select_other_gantry_first";
                default -> "message.jrm.catenary_wire.hint.select_other_gantry_second";
            });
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
            case GANTRY -> Component.translatable("message.jrm.scenario.mode.gantry");
        };
    }

    static void clearPreview() {
        ScenarioMarkerClient.currentRailHit = null;
        ScenarioMarkerClient.currentRailGroupHit = null;
        ScenarioMarkerClient.currentRailPoint = null;
        ScenarioMarkerClient.currentBlockHit = null;
        ScenarioMarkerClient.currentBlockPoint = null;
        ScenarioMarkerClient.startRailSegment = null;
        ScenarioMarkerClient.startDistanceAlong = 0.0;
        ScenarioMarkerClient.pendingLinkBlockPos = null;
        ScenarioMarkerClient.currentPlatformDoorPreview = null;
        ScenarioMarkerClient.previewPathSections = List.of();
    }

    static void onClientTick(Minecraft client) {
        WireType wireType = wireType(client.player);
        if (!selectedGantryPoints.isEmpty() && (client.level == null || wireType != selectedWireType || !selectedGantryDimension.equals(client.level.dimension()))) {
            clearWireSelection();
        }

        if (!ScenarioEditorClient.isMarkerMode() || ScenarioEditorClient.activeMarkerType() != MarkerType.GANTRY || client.level == null || gantryPlacementDimension != null && !gantryPlacementDimension.equals(client.level.dimension())) {
            lastGantryMarkerId = 0;
            pendingGantryMarker = null;
            gantryPlacementDimension = null;
        }
    }

    static void onGantryMarkerCreated(ScenarioMarkerData marker) {
        if (marker.markerType() != MarkerType.GANTRY || pendingGantryMarker == null) {
            return;
        }

        if (!pendingGantryMarker.modelId().equals(marker.gantryMarker().modelId())
                || pendingGantryMarker.position().distanceToSqr(marker.gantryMarker().position()) > 1.0e-6
                || Math.abs(pendingGantryMarker.yaw() - marker.gantryMarker().yaw()) > 1.0e-4f) {
            return;
        }

        ScenarioMarkerData previousMarker = ScenarioMarkerClient.findMarker(MarkerType.GANTRY, lastGantryMarkerId);
        if (previousMarker != null) {
            connectAutomatically(previousMarker, marker);
        }

        lastGantryMarkerId = marker.markerId();
        pendingGantryMarker = null;
    }

    private static ScenarioMarkerData findHoveredMarker(RailHit railHit) {
        Vec3 hoveredRailPoint = RailGeometry.sampleAtProgress(railHit.railSegment(), railHit.bestProgress());
        ScenarioMarkerData bestMarker = null;
        double bestDistanceSquared = 0.49;
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() == MarkerType.GANTRY) {
                continue;
            }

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

    private static ScenarioMarkerData findHoveredGantryMarker(Vec3 rayOrigin, Vec3 rayDirection) {
        Vec3 rayEnd = rayOrigin.add(rayDirection.scale(ScenarioMarkerClient.raycastRange));
        ScenarioMarkerData bestMarker = null;
        double bestDistanceSquared = Double.MAX_VALUE;
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() != MarkerType.GANTRY) {
                continue;
            }

            GantryModel gantryModel = GantryModelRegistry.get(marker.gantryMarker().modelId());
            RaycastHit hit = gantryModel == null ? null : gantryModel.model().raycast(ScenarioGantryRenderer.modelMatrix(gantryModel, marker.gantryMarker().position(), marker.gantryMarker().yaw()), rayOrigin, rayEnd, null);
            if (hit != null && hit.distanceSq() < bestDistanceSquared) {
                bestDistanceSquared = hit.distanceSq();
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

    private static void handleWireClick(Minecraft client, WireType wireType) {
        if (selectedWireType != null && selectedWireType != wireType) {
            clearWireSelection();
        }

        Vec3 rayOrigin = client.player.getEyePosition();
        Vec3 rayDirection = client.player.getViewVector(1.0f);
        GantryPoint selectedPoint = null;
        double bestDistanceSquared = Double.MAX_VALUE;
        double bestRayDistance = ScenarioMarkerClient.raycastRange + 1.0;
        for (ScenarioMarkerData marker : ScenarioMarkerClient.markers) {
            if (marker.markerType() != MarkerType.GANTRY) {
                continue;
            }

            for (GantryPoint gantryPoint : gantryPoints(marker)) {
                Vec3 position = gantryPoint.position();
                double rayDistance = position.subtract(rayOrigin).dot(rayDirection);
                double distanceSquared = ScenarioMarkerRenderer.distanceSquaredToViewRay(position, rayOrigin, rayDirection);
                if (rayDistance < 0.0 || rayDistance > ScenarioMarkerClient.raycastRange || distanceSquared > 0.16) {
                    continue;
                }

                if (rayDistance > bestRayDistance + 1.0e-9 || Math.abs(rayDistance - bestRayDistance) <= 1.0e-9 && distanceSquared >= bestDistanceSquared) {
                    continue;
                }

                bestRayDistance = rayDistance;
                bestDistanceSquared = distanceSquared;
                selectedPoint = gantryPoint;
            }
        }

        if (selectedPoint == null) {
            client.player.displayClientMessage(Component.translatable("message.jrm.catenary_wire.connection_missing"), true);
            return;
        }

        if (selectedGantryPoints.isEmpty()) {
            selectedGantryDimension = client.level.dimension();
            selectedWireType = wireType;
            selectedGantryPoints.add(selectedPoint);
            if (wireType == WireType.CATENARY) {
                SelectionHintHud.flash();
            }

            return;
        }

        int pointsPerGantry = wireType == WireType.CATENARY ? 2 : 1;
        GantryPoint firstPoint = selectedGantryPoints.get(0);
        if (selectedGantryPoints.size() < pointsPerGantry) {
            if (selectedPoint.markerId() != firstPoint.markerId() || selectedPoint.partName().equals(firstPoint.partName())) {
                client.player.displayClientMessage(Component.translatable("message.jrm.catenary_wire.select_second_point"), true);
                return;
            }

            selectedGantryPoints.add(selectedPoint);
            SelectionHintHud.flash();
            return;
        }

        if (selectedGantryPoints.size() == pointsPerGantry) {
            if (selectedPoint.markerId() == firstPoint.markerId()) {
                client.player.displayClientMessage(Component.translatable("message.jrm.catenary_wire.select_other_gantry"), true);
                return;
            }

            ScenarioMarkerData firstMarker = ScenarioMarkerClient.findMarker(MarkerType.GANTRY, firstPoint.markerId());
            ScenarioMarkerData secondMarker = ScenarioMarkerClient.findMarker(MarkerType.GANTRY, selectedPoint.markerId());
            if (firstMarker == null || secondMarker == null
                    || firstMarker.gantryMarker().position().distanceToSqr(secondMarker.gantryMarker().position()) > ScenarioGantryMarkerRegistry.maxConnectionDistanceSquared) {
                clearWireSelection();
                if (wireType == WireType.CATENARY) {
                    SelectionHintHud.flash();
                }

                client.player.displayClientMessage(Component.translatable("message.jrm.catenary_wire.too_far"), true);
                return;
            }

            if (pointsPerGantry > 1) {
                selectedGantryPoints.add(selectedPoint);
                SelectionHintHud.flash();
                return;
            }
        } else {
            GantryPoint otherFirstPoint = selectedGantryPoints.get(pointsPerGantry);
            if (selectedPoint.markerId() != otherFirstPoint.markerId() || selectedPoint.partName().equals(otherFirstPoint.partName())) {
                client.player.displayClientMessage(Component.translatable("message.jrm.catenary_wire.select_other_gantry_second"), true);
                return;
            }
        }

        if (wireType == WireType.CATENARY) {
            GantryPoint secondPoint = selectedGantryPoints.get(1);
            GantryPoint otherFirstPoint = selectedGantryPoints.get(2);
            GantryPoint firstContact = firstPoint.position().y <= secondPoint.position().y ? firstPoint : secondPoint;
            GantryPoint firstMessenger = firstPoint.position().y <= secondPoint.position().y ? secondPoint : firstPoint;
            GantryPoint otherContact = otherFirstPoint.position().y <= selectedPoint.position().y ? otherFirstPoint : selectedPoint;
            GantryPoint otherMessenger = otherFirstPoint.position().y <= selectedPoint.position().y ? selectedPoint : otherFirstPoint;
            sendCatenaryConnection(firstContact, firstMessenger, otherContact, otherMessenger);
            SelectionHintHud.flash();
        } else {
            sendAuxiliaryConnection(firstPoint, selectedPoint);
        }

        clearWireSelection();
        boolean mainHand = wireType == WireType.CATENARY
                ? client.player.getMainHandItem().is(JRMItems.catenaryWire)
                : client.player.getMainHandItem().is(JRMItems.auxiliaryWire);
        client.player.swing(mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
    }

    private static void connectAutomatically(ScenarioMarkerData firstMarker, ScenarioMarkerData secondMarker) {
        List<GantryPoint> firstPoints = gantryPoints(firstMarker);
        List<GantryPoint> secondPoints = gantryPoints(secondMarker);
        List<GantryPoint> firstCatenaryPoints = automaticPoints(firstPoints, "wire_1");
        List<GantryPoint> secondCatenaryPoints = automaticPoints(secondPoints, "wire_1");
        if (firstCatenaryPoints.size() == 2 && secondCatenaryPoints.size() == 2) {
            firstCatenaryPoints.sort(Comparator.comparingDouble(point -> point.position().y));
            secondCatenaryPoints.sort(Comparator.comparingDouble(point -> point.position().y));
            sendCatenaryConnection(firstCatenaryPoints.get(0), firstCatenaryPoints.get(1), secondCatenaryPoints.get(0), secondCatenaryPoints.get(1));
        }

        List<GantryPoint> firstAuxiliaryPoints = automaticPoints(firstPoints, "wire_2");
        List<GantryPoint> secondAuxiliaryPoints = automaticPoints(secondPoints, "wire_2");
        if (firstAuxiliaryPoints.size() == 1 && secondAuxiliaryPoints.size() == 1) {
            sendAuxiliaryConnection(firstAuxiliaryPoints.get(0), secondAuxiliaryPoints.get(0));
        }
    }

    private static void sendCatenaryConnection(GantryPoint firstContact, GantryPoint firstMessenger, GantryPoint otherContact, GantryPoint otherMessenger) {
        Services.PLATFORM.sendToServer(new ScenarioGantryConnectionPayload(firstContact.markerId(), new GantryConnectionSelection(
                WireType.CATENARY,
                otherContact.markerId(),
                firstContact.partName(),
                firstMessenger.partName(),
                otherContact.partName(),
                otherMessenger.partName()
        ), firstContact.trackIndex(), otherContact.trackIndex()));
    }

    private static void sendAuxiliaryConnection(GantryPoint firstPoint, GantryPoint secondPoint) {
        Services.PLATFORM.sendToServer(new ScenarioGantryConnectionPayload(firstPoint.markerId(), new GantryConnectionSelection(
                WireType.AUXILIARY,
                secondPoint.markerId(),
                firstPoint.partName(),
                "",
                secondPoint.partName(),
                ""
        ), 0, 0));
    }

    private static int nearestTrackIndex(GantryMarker marker, Vec3 position) {
        int closestIndex = 0;
        double closestDistanceSquared = Double.MAX_VALUE;
        for (int trackPointIndex = 0; trackPointIndex < marker.trackPoints().size(); trackPointIndex++) {
            SegmentPoint trackPoint = marker.trackPoints().get(trackPointIndex);
            Vec3 trackPosition = ScenarioMarkerRenderer.segmentPointPosition(null, trackPoint);
            double distanceSquared = trackPosition.subtract(position).horizontalDistanceSqr();
            if (distanceSquared < closestDistanceSquared) {
                closestDistanceSquared = distanceSquared;
                closestIndex = trackPointIndex;
            }
        }

        return closestIndex;
    }

    private static List<GantryPoint> automaticPoints(List<GantryPoint> gantryPoints, String autoWire) {
        List<GantryPoint> points = new ArrayList<>();
        for (GantryPoint gantryPoint : gantryPoints) {
            if (autoWire.equals(gantryPoint.autoWire())) {
                points.add(gantryPoint);
            }
        }

        return points;
    }

    private static List<GantryPoint> gantryPoints(ScenarioMarkerData marker) {
        GantryModel gantryModel = GantryModelRegistry.get(marker.gantryMarker().modelId());
        if (gantryModel == null) {
            return List.of();
        }

        List<GantryPoint> points = new ArrayList<>();
        for (ConnectionPoint connectionPoint : gantryModel.connections().values()) {
            Vec3 position = ScenarioGantryRenderer.connectionPoint(marker, connectionPoint.partName());
            points.add(new GantryPoint(marker.markerId(), connectionPoint.partName(), connectionPoint.autoWire(), position, nearestTrackIndex(marker.gantryMarker(), position)));
        }

        return points;
    }

    private static WireType wireType(Player player) {
        if (player == null) {
            return null;
        }

        if (player.getMainHandItem().is(JRMItems.catenaryWire) || player.getOffhandItem().is(JRMItems.catenaryWire)) {
            return WireType.CATENARY;
        }

        if (player.getMainHandItem().is(JRMItems.auxiliaryWire) || player.getOffhandItem().is(JRMItems.auxiliaryWire)) {
            return WireType.AUXILIARY;
        }

        return null;
    }

    static void clearWireSelection() {
        selectedGantryPoints.clear();
        selectedGantryDimension = null;
        selectedWireType = null;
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
                    0.0,
                    null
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
                0.0,
                null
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
                0.0,
                null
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
                0.0,
                null
        );
        Services.PLATFORM.sendToServer(new ScenarioMarkerCreatePayload(marker));
        clearPreview();
    }

    private static void handleGantryMarkerClick(Minecraft client) {
        ResourceLocation modelId = ScenarioEditorClient.activeGantryModelId();
        GantryModel gantryModel = modelId == null ? null : GantryModelRegistry.get(modelId);
        if (ScenarioMarkerClient.currentRailGroupHit == null || gantryModel == null || pendingGantryMarker != null) {
            return;
        }

        float yaw = ScenarioGantryRenderer.gantryYaw(ScenarioMarkerClient.currentRailGroupHit, gantryModel.tracks(), client.player.getEyePosition(), client.player.getViewVector(1.0f));
        List<SegmentPoint> trackPoints = new ArrayList<>();
        for (RailHit railHit : ScenarioMarkerClient.currentRailGroupHit.railHits()) {
            trackPoints.add(new SegmentPoint(railHit.railSegment(), railHit.bestDistanceAlong()));
        }

        ScenarioMarkerData marker = ScenarioMarkerData.gantry(new GantryMarker(
                0,
                modelId,
                ScenarioMarkerClient.currentRailGroupHit.position(),
                yaw,
                trackPoints,
                List.of()
        ));

        pendingGantryMarker = marker.gantryMarker();
        gantryPlacementDimension = client.level.dimension();
        Services.PLATFORM.sendToServer(new ScenarioMarkerCreatePayload(marker));
    }

    private static BlockPos lookedLinkTargetPos(Minecraft client) {
        if (!(client.hitResult instanceof BlockHitResult blockHitResult) || client.hitResult.getType() != HitResult.Type.BLOCK) {
            return null;
        }

        BlockPos blockPos = blockHitResult.getBlockPos();
        return ScenarioLinkMarkerRegistry.isLinkableBlock(client.level, blockPos) ? blockPos : null;
    }

    private record GantryPoint(int markerId, String partName, String autoWire, Vec3 position, int trackIndex) {}
}
