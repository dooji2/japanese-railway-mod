package com.dooji.jrm.network;

import com.dooji.jrm.platform.Services;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public final class ScenarioMapPushManager {
    private static final Map<UUID, Subscription> subscriptionsByPlayer = new HashMap<>();

    private ScenarioMapPushManager() {
    }

    public static void updateSubscription(ServerPlayer player, ScenarioMapSubscriptionPayload payload) {
        if (!payload.active()) {
            subscriptionsByPlayer.remove(player.getUUID());
            return;
        }

        subscriptionsByPlayer.put(player.getUUID(), new Subscription(
                player.serverLevel().dimension(),
                payload.minX(),
                payload.maxX(),
                payload.minY(),
                payload.maxY(),
                payload.minZ(),
                payload.maxZ(),
                false,
                true
        ));
    }

    public static void markDirty(Level level) {
        mark(level, false);
    }

    public static void markStaticDirty(Level level) {
        mark(level, true);
    }

    private static void mark(Level level, boolean staticDirty) {
        if (level == null || level.isClientSide || subscriptionsByPlayer.isEmpty()) {
            return;
        }

        ResourceKey<Level> dimension = level.dimension();
        for (Map.Entry<UUID, Subscription> entry : subscriptionsByPlayer.entrySet()) {
            Subscription subscription = entry.getValue();
            if (!subscription.dimension().equals(dimension)) {
                continue;
            }

            entry.setValue(staticDirty ? subscription.withStaticDirty(true) : subscription.withDirty(true));
        }
    }

    public static void flush(MinecraftServer server) {
        if (subscriptionsByPlayer.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<UUID, Subscription>> iterator = subscriptionsByPlayer.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Subscription> entry = iterator.next();
            Subscription subscription = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null || !player.serverLevel().dimension().equals(subscription.dimension())) {
                iterator.remove();
                continue;
            }

            ScenarioMapRequestPayload request = new ScenarioMapRequestPayload(
                    subscription.minX(),
                    subscription.maxX(),
                    subscription.minY(),
                    subscription.maxY(),
                    subscription.minZ(),
                    subscription.maxZ()
            );
            if (subscription.staticDirty()) {
                Services.PLATFORM.sendToPlayer(player, ScenarioMapSync.build(player.serverLevel(), request));
                subscription = subscription.withStaticDirty(false);
                entry.setValue(subscription);
            }

            if (!subscription.dirty()) {
                continue;
            }

            Services.PLATFORM.sendToPlayer(player, ScenarioMapSync.buildDynamic(player.serverLevel(), request));
            entry.setValue(subscription.withDirty(false));
        }
    }

    private record Subscription(ResourceKey<Level> dimension, int minX, int maxX, int minY, int maxY, int minZ, int maxZ, boolean staticDirty, boolean dirty) {
        private Subscription withStaticDirty(boolean staticDirty) {
            return new Subscription(dimension, minX, maxX, minY, maxY, minZ, maxZ, staticDirty, dirty);
        }

        private Subscription withDirty(boolean dirty) {
            return new Subscription(dimension, minX, maxX, minY, maxY, minZ, maxZ, staticDirty, dirty);
        }
    }
}
