package com.dooji.jrm.api;

import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.UUID;

public final class JRMApiClient {
    private JRMApiClient() {
    }

    public static void registerCompatibleModule(String modId, String name, String description, String iconPath) {
        JRMApi.registerCompatibleModule(modId, name, description, iconPath);
    }

    public static Snapshot snapshot(Level level) {
        return new Snapshot(
                rails(level),
                trains(level),
                stations(level),
                routes(level),
                platforms(level),
                sidings(level),
                services(level)
        );
    }

    public static List<Rail> rails(Level level) {
        return JRMApi.clientRails(level);
    }

    public static List<Train> trains(Level level) {
        return JRMApi.trains(level);
    }

    public static Train train(TrainEntity train) {
        return JRMApi.train(train);
    }

    public static Train train(Level level, UUID trainId) {
        return JRMApi.train(level, trainId);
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
}
