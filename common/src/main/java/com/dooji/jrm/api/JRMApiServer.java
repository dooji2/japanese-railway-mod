package com.dooji.jrm.api;

import com.dooji.jrm.Constants;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.scenario.ScenarioPidsArrivalsService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.UUID;

public final class JRMApiServer {
    private JRMApiServer() {
    }

    public static void registerCompatibleModule(String modId, String name, String description, String iconPath) {
        String normalizedModId = modId.trim();
        if (normalizedModId.isEmpty() || Constants.MOD_ID.equals(normalizedModId)) {
            return;
        }

        JRMApi.addServerCompatibleModule(new CompatibleModule(normalizedModId, name.trim(), description.trim(), iconPath.trim()));
    }

    public static Snapshot snapshot(Level level) {
        return new Snapshot(
                JRMApi.serverRails(level),
                JRMApi.serverTrains(level),
                JRMApi.stations(level),
                JRMApi.routes(level),
                JRMApi.platforms(level),
                JRMApi.sidings(level),
                JRMApi.services(level)
        );
    }

    public static List<Rail> rails(Level level) {
        return JRMApi.serverRails(level);
    }

    public static List<Train> trains(Level level) {
        return JRMApi.serverTrains(level);
    }

    public static Train train(TrainEntity train) {
        return JRMApi.train(train);
    }

    public static Train train(Level level, UUID trainId) {
        return JRMApi.serverTrain(level, trainId);
    }

    public static String railKey(BlockPos startPos, BlockPos endPos) {
        return JRMApi.railKey(startPos, endPos);
    }

    public static List<Station> stations(Level level) {
        return JRMApi.stations(level);
    }

    public static List<Route> routes(Level level) {
        return JRMApi.routes(level);
    }

    public static List<Platform> platforms(Level level) {
        return JRMApi.platforms(level);
    }

    public static List<Siding> sidings(Level level) {
        return JRMApi.sidings(level);
    }

    public static List<Service> services(Level level) {
        return JRMApi.services(level);
    }

    public static List<Arrival> platformArrivals(ServerLevel level, int platformId) {
        if (platformId <= 0) {
            return List.of();
        }

        return JRMApi.arrivals(ScenarioPidsArrivalsService.getPlatformArrivals(level, platformId));
    }

    public static List<Arrival> stationArrivals(ServerLevel level, UUID stationId) {
        if (stationId == null) {
            return List.of();
        }

        return JRMApi.arrivals(ScenarioPidsArrivalsService.getStationArrivals(level, stationId));
    }
}
