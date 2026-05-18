package com.dooji.jrm.scenario;

import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry.LinkMarker;
import com.dooji.jrm.scenario.ScenarioPlatformDoorMarkerRegistry.PlatformDoorMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;
import net.minecraft.core.BlockPos;

import java.util.List;

public record ScenarioMarkerData(MarkerType markerType, int markerId, String displayName, int dwellSeconds, String platformNumber, double stopOffsetMeters, List<PathSection> pathSections, List<PathSection> leftStopAreaSections, List<PathSection> rightStopAreaSections, SegmentPoint startPoint, SegmentPoint endPoint, BlockPos linkedBlockPos, int platformMarkerId, String stopAreaSide) {
    public static ScenarioMarkerData platform(PlatformMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.PLATFORM,
                marker.markerId(),
                marker.displayName(),
                marker.dwellSeconds(),
                marker.platformNumber(),
                marker.stopOffsetMeters(),
                marker.pathSections(),
                marker.leftStopAreaSections(),
                marker.rightStopAreaSections(),
                marker.startPoint(),
                marker.endPoint(),
                null,
                0,
                ""
        );
    }

    public static ScenarioMarkerData platformDoor(PlatformDoorMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.PLATFORM_DOOR,
                marker.markerId(),
                marker.displayName(),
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
                marker.side().name()
        );
    }

    public static ScenarioMarkerData siding(SidingMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.SIDING,
                marker.markerId(),
                marker.displayName(),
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
                ""
        );
    }

    public static ScenarioMarkerData link(LinkMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.LINK,
                marker.markerId(),
                marker.displayName(),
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
                ""
        );
    }

    public PlatformMarker platformMarker() {
        return new PlatformMarker(markerId, displayName, dwellSeconds, platformNumber, stopOffsetMeters, pathSections, leftStopAreaSections, rightStopAreaSections, startPoint, endPoint);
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
}
