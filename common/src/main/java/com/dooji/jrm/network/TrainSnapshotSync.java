package com.dooji.jrm.network;

import com.dooji.jrm.platform.Services;
import com.dooji.jrm.train.TrainSnapshotRegistry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class TrainSnapshotSync {
    private TrainSnapshotSync() {
    }

    public static TrainSnapshotSyncPayload build(ServerLevel level) {
        return new TrainSnapshotSyncPayload(TrainSnapshotRegistry.get(level).trains());
    }

    public static void send(ServerPlayer player) {
        Services.PLATFORM.sendToPlayer(player, build(player.serverLevel()));
    }

    public static void flush(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            TrainSnapshotRegistry registry = TrainSnapshotRegistry.get(level);
            if (!registry.syncDirty() || level.players().isEmpty()) {
                continue;
            }

            TrainSnapshotSyncPayload payload = build(level);
            for (ServerPlayer player : level.players()) {
                Services.PLATFORM.sendToPlayer(player, payload);
            }

            registry.clearSyncDirty();
        }
    }
}
