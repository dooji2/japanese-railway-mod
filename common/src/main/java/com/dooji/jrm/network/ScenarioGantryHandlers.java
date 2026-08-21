package com.dooji.jrm.network;

import com.dooji.jrm.platform.Services;
import com.dooji.jrm.registry.JRMItems;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryConnection;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryMarker;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.WireType;
import com.dooji.jrm.scenario.ScenarioMarkerData;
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

    public static void toggleConnection(ServerPlayer player, int markerId, GantryConnection connection) {
        boolean holdingScenarioEditor = player.getMainHandItem().is(JRMItems.scenarioEditor) || player.getOffhandItem().is(JRMItems.scenarioEditor);
        boolean holdingWire = connection.type() == WireType.CATENARY
                ? player.getMainHandItem().is(JRMItems.catenaryWire) || player.getOffhandItem().is(JRMItems.catenaryWire)
                : player.getMainHandItem().is(JRMItems.auxiliaryWire) || player.getOffhandItem().is(JRMItems.auxiliaryWire);
        if (!holdingScenarioEditor && !holdingWire) {
            return;
        }

        ScenarioGantryMarkerRegistry registry = ScenarioGantryMarkerRegistry.get(player.serverLevel());
        GantryMarker marker = registry.marker(markerId);
        GantryMarker otherMarker = registry.marker(connection.otherMarkerId());
        if (marker == null || otherMarker == null || marker.markerId() == otherMarker.markerId() || marker.position().distanceToSqr(otherMarker.position()) > ScenarioGantryMarkerRegistry.maxConnectionDistanceSquared) {
            return;
        }

        if (connection.firstPart().isBlank() || connection.otherFirstPart().isBlank()) {
            return;
        }

        if (connection.type() == WireType.CATENARY && (connection.secondPart().isBlank() || connection.otherSecondPart().isBlank()
                || connection.firstPart().equals(connection.secondPart()) || connection.otherFirstPart().equals(connection.otherSecondPart()))) {
            return;
        }

        GantryMarker updatedMarker = registry.toggleConnection(marker.markerId(), connection);
        ScenarioMarkerUpdatePayload updatePayload = new ScenarioMarkerUpdatePayload(ScenarioMarkerData.gantry(updatedMarker));
        for (ServerPlayer target : player.serverLevel().players()) {
            Services.PLATFORM.sendToPlayer(target, updatePayload);
        }
    }
}
