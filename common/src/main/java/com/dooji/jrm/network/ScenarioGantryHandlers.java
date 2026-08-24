package com.dooji.jrm.network;

import com.dooji.jrm.platform.Services;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryConnectionSelection;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryMarker;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.WireType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioRailPathing;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

public final class ScenarioGantryHandlers {
    private ScenarioGantryHandlers() {
    }

    public static void addMarkers(ServerLevel level, List<ScenarioMarkerData> markers) {
        for (GantryMarker marker : ScenarioGantryMarkerRegistry.get(level).markers()) {
            markers.add(ScenarioMarkerData.gantry(marker));
        }
    }

    public static ScenarioMarkerData addMarker(ServerPlayer player, ScenarioMarkerData marker) {
        GantryMarker gantryMarker = marker.gantryMarker();
        if (!ScenarioGantryMarkerRegistry.isValidMarker(player.serverLevel(), gantryMarker)) {
            return null;
        }

        GantryMarker createdMarker = new GantryMarker(0, gantryMarker.modelId(), gantryMarker.position(), gantryMarker.yaw(), gantryMarker.trackPoints(), List.of());
        return ScenarioMarkerData.gantry(ScenarioGantryMarkerRegistry.get(player.serverLevel()).addAndReturn(createdMarker));
    }

    public static void toggleConnection(ServerPlayer player, int markerId, GantryConnectionSelection selection, int trackIndex, int otherTrackIndex) {
        boolean holdingScenarioEditor = player.getMainHandItem().is(JRMItems.scenarioEditor) || player.getOffhandItem().is(JRMItems.scenarioEditor);
        boolean holdingWire = selection.type() == WireType.CATENARY
                ? player.getMainHandItem().is(JRMItems.catenaryWire) || player.getOffhandItem().is(JRMItems.catenaryWire)
                : player.getMainHandItem().is(JRMItems.auxiliaryWire) || player.getOffhandItem().is(JRMItems.auxiliaryWire);
        if (!holdingScenarioEditor && !holdingWire) {
            return;
        }

        ScenarioGantryMarkerRegistry registry = ScenarioGantryMarkerRegistry.get(player.serverLevel());
        GantryMarker marker = registry.marker(markerId);
        GantryMarker otherMarker = registry.marker(selection.otherMarkerId());
        if (marker == null || otherMarker == null || marker.markerId() == otherMarker.markerId() || marker.position().distanceToSqr(otherMarker.position()) > ScenarioGantryMarkerRegistry.maxConnectionDistanceSquared) {
            return;
        }

        GantryMarker updatedMarker = registry.removeConnection(markerId, selection);
        if (updatedMarker == null) {
            if (selection.firstPart().isBlank() || selection.otherFirstPart().isBlank()) {
                return;
            }

            if (selection.type() == WireType.CATENARY && (selection.secondPart().isBlank() || selection.otherSecondPart().isBlank()
                    || selection.firstPart().equals(selection.secondPart()) || selection.otherFirstPart().equals(selection.otherSecondPart()))) {
                return;
            }

            List<PathSection> pathSections = List.of();
            if (selection.type() == WireType.CATENARY) {
                if (trackIndex < 0 || trackIndex >= marker.trackPoints().size() || otherTrackIndex < 0 || otherTrackIndex >= otherMarker.trackPoints().size()) {
                    return;
                }

                SegmentPoint trackPoint = marker.trackPoints().get(trackIndex);
                SegmentPoint otherTrackPoint = otherMarker.trackPoints().get(otherTrackIndex);

                pathSections = ScenarioRailPathing.buildPathSections(player.serverLevel(), trackPoint.railSegment(), trackPoint.distanceAlong(), otherTrackPoint.railSegment(), otherTrackPoint.distanceAlong());
                if (pathSections.isEmpty()) {
                    return;
                }
            }

            updatedMarker = registry.addConnection(markerId, selection, pathSections);
        }

        ScenarioMarkerUpdatePayload updatePayload = new ScenarioMarkerUpdatePayload(ScenarioMarkerData.gantry(updatedMarker));
        for (ServerPlayer target : player.serverLevel().players()) {
            Services.PLATFORM.sendToPlayer(target, updatePayload);
        }
    }
}
