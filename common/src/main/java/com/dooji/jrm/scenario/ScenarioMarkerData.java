package com.dooji.jrm.scenario;

import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryMarker;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry.LinkMarker;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformDoorMarkerRegistry.PlatformDoorMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioSoundMarkerRegistry.SoundMarker;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public record ScenarioMarkerData(MarkerType markerType, int markerId, String displayName, int dwellSeconds, int minDwellSeconds, String platformNumber, double stopOffsetMeters, List<PathSection> pathSections, List<PathSection> leftStopAreaSections, List<PathSection> rightStopAreaSections, SegmentPoint startPoint, SegmentPoint endPoint, BlockPos linkedBlockPos, int platformMarkerId, String stopAreaSide, BlockPos soundSupportBlockPos, Vec3 soundPosition, double soundHorizontalRadius, double soundVerticalTop, double soundVerticalBottom, String soundId, double soundIntervalSeconds, GantryMarker gantryMarker) {
    public static ScenarioMarkerData platform(PlatformMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.PLATFORM,
                marker.markerId(),
                marker.displayName(),
                marker.dwellSeconds(),
                marker.minDwellSeconds(),
                marker.platformNumber(),
                marker.stopOffsetMeters(),
                marker.pathSections(),
                marker.leftStopAreaSections(),
                marker.rightStopAreaSections(),
                marker.startPoint(),
                marker.endPoint(),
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
    }

    public static ScenarioMarkerData platformDoor(PlatformDoorMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.PLATFORM_DOOR,
                marker.markerId(),
                marker.displayName(),
                0,
                0,
                "",
                0.0,
                List.of(),
                List.of(),
                List.of(),
                marker.point(),
                marker.point(),
                null,
                marker.platformMarkerId(),
                marker.side().name(),
                null,
                null,
                0.0,
                0.0,
                0.0,
                "",
                0.0,
                null
        );
    }

    public static ScenarioMarkerData siding(SidingMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.SIDING,
                marker.markerId(),
                marker.displayName(),
                0,
                0,
                "",
                0.0,
                marker.pathSections(),
                List.of(),
                List.of(),
                marker.startPoint(),
                marker.endPoint(),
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
    }

    public static ScenarioMarkerData link(LinkMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.LINK,
                marker.markerId(),
                marker.displayName(),
                0,
                0,
                "",
                0.0,
                List.of(),
                List.of(),
                List.of(),
                marker.point(),
                marker.point(),
                marker.linkedBlockPos(),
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
    }

    public static ScenarioMarkerData sound(SoundMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.SOUND,
                marker.markerId(),
                marker.displayName(),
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
                marker.supportBlockPos(),
                marker.position(),
                marker.horizontalRadius(),
                marker.verticalTop(),
                marker.verticalBottom(),
                marker.soundId(),
                marker.intervalSeconds(),
                null
        );
    }

    public static ScenarioMarkerData gantry(GantryMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.GANTRY,
                marker.markerId(),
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
                null,
                null,
                0.0,
                0.0,
                0.0,
                "",
                0.0,
                marker
        );
    }

    public PlatformMarker platformMarker() {
        return new PlatformMarker(markerId, displayName, dwellSeconds, minDwellSeconds, platformNumber, stopOffsetMeters, pathSections, leftStopAreaSections, rightStopAreaSections, startPoint, endPoint);
    }

    public PlatformDoorMarker platformDoorMarker() {
        ScenarioPlatformMarkerRegistry.StopAreaSide side = "RIGHT".equalsIgnoreCase(stopAreaSide) ? ScenarioPlatformMarkerRegistry.StopAreaSide.RIGHT : ScenarioPlatformMarkerRegistry.StopAreaSide.LEFT;
        return new PlatformDoorMarker(markerId, displayName, platformMarkerId, side, startPoint);
    }

    public SidingMarker sidingMarker() {
        return new SidingMarker(markerId, displayName, pathSections, startPoint, endPoint);
    }

    public LinkMarker linkMarker() {
        return new LinkMarker(markerId, displayName, linkedBlockPos, startPoint);
    }

    public SoundMarker soundMarker() {
        return new SoundMarker(markerId, displayName, soundSupportBlockPos, soundPosition, soundHorizontalRadius, soundVerticalTop, soundVerticalBottom, soundId, soundIntervalSeconds);
    }
}
