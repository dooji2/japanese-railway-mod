package com.dooji.jrm.api;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.script.ScriptClientSync;
import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.UUID;

public final class JRMApiClient {
    private JRMApiClient() {
    }

    public static void registerCompatibleModule(String modId, String name, String description, String iconPath) {
        String normalizedModId = modId.trim();
        if (normalizedModId.isEmpty() || Constants.MOD_ID.equals(normalizedModId)) {
            return;
        }

        JRMApi.addClientCompatibleModule(new CompatibleModule(normalizedModId, name.trim(), description.trim(), iconPath.trim()));
    }

    public static List<CompatibleModule> compatibleModules() {
        return JRMApi.compatibleModules();
    }

    public static Snapshot snapshot(Level level) {
        ScriptClientSync.ensureSynced(level);
        return new Snapshot(
                JRMApi.clientRails(level),
                JRMApi.clientTrains(level),
                JRMApi.stations(level),
                JRMApi.routes(level),
                JRMApi.platforms(level),
                JRMApi.sidings(level),
                JRMApi.services(level)
        );
    }

    public static List<Rail> rails(Level level) {
        ScriptClientSync.ensureSynced(level);
        return JRMApi.clientRails(level);
    }

    public static List<Train> trains(Level level) {
        ScriptClientSync.ensureSynced(level);
        return JRMApi.clientTrains(level);
    }

    public static Train train(TrainEntity train) {
        return JRMApi.train(train);
    }

    public static Train train(Level level, UUID trainId) {
        ScriptClientSync.ensureSynced(level);
        return JRMApi.clientTrain(level, trainId);
    }

    public static String railKey(BlockPos startPos, BlockPos endPos) {
        return JRMApi.railKey(startPos, endPos);
    }

    public static List<Station> stations(Level level) {
        ScriptClientSync.ensureSynced(level);
        return JRMApi.stations(level);
    }

    public static List<Route> routes(Level level) {
        ScriptClientSync.ensureSynced(level);
        return JRMApi.routes(level);
    }

    public static List<Platform> platforms(Level level) {
        ScriptClientSync.ensureSynced(level);
        return JRMApi.platforms(level);
    }

    public static List<Siding> sidings(Level level) {
        ScriptClientSync.ensureSynced(level);
        return JRMApi.sidings(level);
    }

    public static List<Service> services(Level level) {
        ScriptClientSync.ensureSynced(level);
        return JRMApi.services(level);
    }
}
