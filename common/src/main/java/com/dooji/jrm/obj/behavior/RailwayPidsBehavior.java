package com.dooji.jrm.obj.behavior;

import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.obj.ObjModelBlockEntity.RailwayPidsArrivalData;
import com.dooji.jrm.obj.ObjModelBlockEntity.RailwayPidsLineData;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.LineDefinition;
import com.dooji.jrm.scenario.ScenarioPidsArrivalsService;
import com.dooji.jrm.scenario.ScenarioPidsArrivalsService.ArrivalsSnapshot;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;

import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

public final class RailwayPidsBehavior implements ObjBlockBehavior {
    @Override
    public void tickServer(ObjModelBlockEntity blockEntity) {
        ServerLevel level = (ServerLevel) blockEntity.getLevel();
        long gameTime = level.getGameTime();
        if (Math.floorMod(gameTime + blockEntity.getBlockPos().asLong(), ScenarioPidsArrivalsService.snapshotIntervalTicks) != 0L) {
            return;
        }

        List<Integer> watchedPlatformIds = blockEntity.railwayPidsWatchedPlatformIds();
        if (watchedPlatformIds.isEmpty()) {
            blockEntity.setRailwayPidsDisplay(RailwayPidsArrivalData.empty(), RailwayPidsArrivalData.empty(), RailwayPidsLineData.empty());
            return;
        }

        ArrivalsSnapshot snapshot = ScenarioPidsArrivalsService.arrivalsSnapshot(level);
        List<ScenarioPidsArrivalsService.PlatformArrival> arrivals = watchedArrivals(snapshot, watchedPlatformIds);
        RailwayPidsArrivalData firstArrival = arrivals.isEmpty() ? RailwayPidsArrivalData.empty() : arrivalData(arrivals.get(0));
        RailwayPidsArrivalData secondArrival = arrivals.size() < 2 ? RailwayPidsArrivalData.empty() : arrivalData(arrivals.get(1));
        blockEntity.setRailwayPidsDisplay(firstArrival, secondArrival, lineData(snapshot, watchedPlatformIds));
    }

    private static RailwayPidsLineData lineData(ArrivalsSnapshot snapshot, List<Integer> watchedPlatformIds) {
        PlatformMarker firstMarker = snapshot.markersById().get(watchedPlatformIds.getFirst());
        String platformNumber = firstMarker != null ? firstMarker.platformNumber() : "";
        if (!snapshot.markersById().keySet().containsAll(watchedPlatformIds)) {
            return new RailwayPidsLineData(platformNumber, "", "", 0, List.of());
        }

        LineDefinition line = snapshot.resolvePlatformLine(watchedPlatformIds);
        List<String> directionStations = snapshot.resolveDirectionStationNames(watchedPlatformIds, line);
        if (line == null) {
            return new RailwayPidsLineData(platformNumber, "", "", 0, directionStations);
        }

        return new RailwayPidsLineData(platformNumber, line.displayName(), line.code(), line.color(), directionStations);
    }

    private static RailwayPidsArrivalData arrivalData(ScenarioPidsArrivalsService.PlatformArrival arrival) {
        long arrivalTicks = quantizedArrivalTicks(arrival.getEstimatedArrivalTicks());
        return new RailwayPidsArrivalData(
                arrival.getDestinationStationName(),
                arrival.getDestinationLineCode(),
                arrival.getDestinationStationNumber(),
                arrival.getDestinationLineColor(),
                arrival.getRouteName(),
                "",
                "",
                "",
                "",
                arrival.getPlatformNumber(),
                arrival.getServiceType(),
                arrival.getServiceName(),
                arrival.getServiceBackgroundColor(),
                arrival.getServiceTextColor(),
                arrivalTicks,
                arrival.getScheduledArrivalTimeMillis(),
                arrival.getScheduledDepartureTimeMillis()
        );
    }

    private static List<ScenarioPidsArrivalsService.PlatformArrival> watchedArrivals(ArrivalsSnapshot snapshot, List<Integer> watchedPlatformIds) {
        List<ScenarioPidsArrivalsService.PlatformArrival> arrivals = new ArrayList<>();
        for (Integer watchedPlatformId : watchedPlatformIds) {
            if (watchedPlatformId == null || watchedPlatformId <= 0) {
                continue;
            }

            arrivals.addAll(snapshot.platformArrivals(watchedPlatformId));
        }

        arrivals.sort(java.util.Comparator
                .comparing((ScenarioPidsArrivalsService.PlatformArrival arrival) -> !arrival.isBoarding())
                .thenComparingLong(arrival -> arrival.getEstimatedArrivalTicks() >= 0L ? arrival.getEstimatedArrivalTicks() : Long.MAX_VALUE)
                .thenComparingInt(ScenarioPidsArrivalsService.PlatformArrival::getPlatformMarkerId)
                .thenComparing(ScenarioPidsArrivalsService.PlatformArrival::getDestinationStationName));
        return List.copyOf(arrivals);
    }

    private static long quantizedArrivalTicks(long estimatedArrivalTicks) {
        if (estimatedArrivalTicks <= 0L) {
            return estimatedArrivalTicks;
        }

        long minuteTicks = 20L * 60L;
        return ((estimatedArrivalTicks + minuteTicks - 1L) / minuteTicks) * minuteTicks;
    }

}
