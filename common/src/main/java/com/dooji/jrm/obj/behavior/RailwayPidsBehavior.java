package com.dooji.jrm.obj.behavior;

import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.dooji.jrm.scenario.ScenarioPidsArrivalsService;

import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

public final class RailwayPidsBehavior implements ObjBlockBehavior {
    @Override
    public void tickServer(ObjModelBlockEntity blockEntity) {
        if (blockEntity == null || !blockEntity.isRailwayPids() || !(blockEntity.getLevel() instanceof ServerLevel level)) {
            return;
        }

        long gameTime = level.getGameTime();
        if (Math.floorMod(gameTime + blockEntity.getBlockPos().asLong(), ScenarioPidsArrivalsService.snapshotIntervalTicks) != 0L) {
            return;
        }

        List<Integer> watchedPlatformIds = blockEntity.railwayPidsWatchedPlatformIds();
        List<ScenarioPidsArrivalsService.PlatformArrival> arrivals = watchedArrivals(level, watchedPlatformIds);
        ObjModelBlockEntity.RailwayPidsRowDisplay firstRow = arrivals.isEmpty() ? ObjModelBlockEntity.RailwayPidsRowDisplay.empty() : rowDisplay(arrivals.get(0));
        ObjModelBlockEntity.RailwayPidsRowDisplay secondRow = arrivals.size() < 2 ? ObjModelBlockEntity.RailwayPidsRowDisplay.empty() : rowDisplay(arrivals.get(1));
        blockEntity.setRailwayPidsRows(firstRow, secondRow);
    }

    private static ObjModelBlockEntity.RailwayPidsRowDisplay rowDisplay(ScenarioPidsArrivalsService.PlatformArrival arrival) {
        long arrivalTicks = quantizedArrivalTicks(arrival.getEstimatedArrivalTicks());
        return new ObjModelBlockEntity.RailwayPidsRowDisplay(
                arrival.getDestinationStationName(),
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
                arrival.getScheduledArrivalTimeMillis()
        );
    }

    private static List<ScenarioPidsArrivalsService.PlatformArrival> watchedArrivals(ServerLevel level, List<Integer> watchedPlatformIds) {
        if (watchedPlatformIds.isEmpty()) {
            return List.of();
        }

        List<ScenarioPidsArrivalsService.PlatformArrival> arrivals = new ArrayList<>();
        for (Integer watchedPlatformId : watchedPlatformIds) {
            if (watchedPlatformId == null || watchedPlatformId <= 0) {
                continue;
            }

            arrivals.addAll(ScenarioPidsArrivalsService.getPlatformArrivals(level, watchedPlatformId));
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
            return 0L;
        }

        long minuteTicks = 20L * 60L;
        return ((estimatedArrivalTicks + minuteTicks - 1L) / minuteTicks) * minuteTicks;
    }

}
