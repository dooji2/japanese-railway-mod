package com.dooji.jrm.scenario;

import com.dooji.jrm.scenario.ScenarioMarkerPaths.PathSection;
import com.dooji.jrm.scenario.ScenarioMarkerPaths.SegmentPoint;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import com.dooji.jrm.scenario.ScenarioSidingMarkerRegistry.SidingMarker;

import java.util.List;

public record ScenarioMarkerData(MarkerType markerType, int markerId, String displayName, int dwellSeconds, List<PathSection> pathSections, List<PathSection> leftStopAreaSections, List<PathSection> rightStopAreaSections, SegmentPoint startPoint, SegmentPoint endPoint) {
    public static ScenarioMarkerData platform(PlatformMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.PLATFORM,
                marker.markerId(),
                marker.displayName(),
                marker.dwellSeconds(),
                marker.pathSections(),
                marker.leftStopAreaSections(),
                marker.rightStopAreaSections(),
                marker.startPoint(),
                marker.endPoint()
        );
    }

    public static ScenarioMarkerData siding(SidingMarker marker) {
        return new ScenarioMarkerData(
                MarkerType.SIDING,
                marker.markerId(),
                marker.displayName(),
                0,
                marker.pathSections(),
                List.of(),
                List.of(),
                marker.startPoint(),
                marker.endPoint()
        );
    }

    public PlatformMarker platformMarker() {
        return new PlatformMarker(markerId, displayName, dwellSeconds, pathSections, leftStopAreaSections, rightStopAreaSections, startPoint, endPoint);
    }

    public SidingMarker sidingMarker() {
        return new SidingMarker(markerId, displayName, pathSections, startPoint, endPoint);
    }
}
