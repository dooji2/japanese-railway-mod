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

public final class RailSegmentsPushManager {
    private static final Map<UUID, Subscription> subscriptionsByPlayer = new HashMap<>();

    private RailSegmentsPushManager() {
    }

    public static void updateSubscription(ServerPlayer player, RailSegmentsSubscriptionPayload payload) {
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
                true
        ));
    }

    public static void markDirty(Level level) {
        if (level == null || level.isClientSide || subscriptionsByPlayer.isEmpty()) {
            return;
        }

        ResourceKey<Level> dimension = level.dimension();
        for (Map.Entry<UUID, Subscription> entry : subscriptionsByPlayer.entrySet()) {
            Subscription subscription = entry.getValue();
            if (!subscription.dimension().equals(dimension)) {
                continue;
            }

            entry.setValue(subscription.withDirty(true));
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

            if (!subscription.dirty()) {
                continue;
            }

            RailSegmentsSubscriptionPayload request = new RailSegmentsSubscriptionPayload(
                    subscription.minX(),
                    subscription.maxX(),
                    subscription.minY(),
                    subscription.maxY(),
                    subscription.minZ(),
                    subscription.maxZ(),
                    true
            );
            Services.PLATFORM.sendToPlayer(player, RailSegmentsSync.build(player.serverLevel(), request));
            entry.setValue(subscription.withDirty(false));
        }
    }

    private record Subscription(ResourceKey<Level> dimension, int minX, int maxX, int minY, int maxY, int minZ, int maxZ, boolean dirty) {
        private Subscription withDirty(boolean dirty) {
            return new Subscription(dimension, minX, maxX, minY, maxY, minZ, maxZ, dirty);
        }
    }
}
