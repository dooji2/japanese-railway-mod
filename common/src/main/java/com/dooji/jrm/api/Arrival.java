package com.dooji.jrm.api;

import java.util.UUID;

public record Arrival(
        UUID consistId,
        UUID trainId,
        UUID routeId,
        String routeName,
        int platformId,
        String platformName,
        String platformNumber,
        String stationName,
        String destinationName,
        long estimatedArrivalTicks,
        boolean live,
        boolean boarding,
        int stopsAway,
        double currentSpeedMetersPerSecond,
        double cruiseSpeedMetersPerSecond,
        double remainingDistanceMeters,
        long dwellTicksRemaining,
        long scheduledArrivalTimeMillis,
        String serviceType,
        String serviceName,
        int backgroundColor,
        int textColor
) {
}
