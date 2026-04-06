package com.dooji.jrm.scenario;

import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioLinkMarkerRegistry.LinkMarker;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;
import net.minecraft.core.BlockPos;

import java.util.List;

public record ScenarioMarkerData(MarkerType markerType, int markerId, String displayName, int dwellSeconds, String platformNumber, List<PathSection> pathSections, List<PathSection> leftStopAreaSections, List<PathSection> rightStopAreaSections, SegmentPoint startPoint, SegmentPoint endPoint, BlockPos linkedBlockPos) {
    public static ScenarioMarkerData platform(PlatformMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.PLATFORM,
                marker.markerId(),
                marker.displayName(),
                marker.dwellSeconds(),
                marker.platformNumber(),
                marker.pathSections(),
                marker.leftStopAreaSections(),
                marker.rightStopAreaSections(),
                marker.startPoint(),
                marker.endPoint(),
                null
        );
    }

    public static ScenarioMarkerData siding(SidingMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.SIDING,
                marker.markerId(),
                marker.displayName(),
                0,
                "",
                marker.pathSections(),
                List.of(),
                List.of(),
                marker.startPoint(),
                marker.endPoint(),
                null
        );
    }

    public static ScenarioMarkerData link(LinkMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.LINK,
                marker.markerId(),
                marker.displayName(),
                0,
                "",
                List.of(),
                List.of(),
                List.of(),
                marker.point(),
                marker.point(),
                marker.linkedBlockPos()
        );
    }

    public PlatformMarker platformMarker() {
        return new PlatformMarker(markerId, displayName, dwellSeconds, platformNumber, pathSections, leftStopAreaSections, rightStopAreaSections, startPoint, endPoint);
    }

    public SidingMarker sidingMarker() {
        return new SidingMarker(markerId, displayName, pathSections, startPoint, endPoint);
    }

    public LinkMarker linkMarker() {
        return new LinkMarker(markerId, displayName, linkedBlockPos, startPoint);
    }
}
