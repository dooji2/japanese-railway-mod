package com.dooji.jrm.api;

import java.util.List;
import java.util.UUID;

public record Target(
        String type,
        int taskIndex,
        boolean scheduledStart,
        int scheduledMinutes,
        UUID routeId,
        String routeName,
        int markerId,
        String markerName,
        List<Path> path,
        RailPoint start,
        RailPoint end,
        int dwellSeconds,
        double stopOffsetMeters
) {
}
