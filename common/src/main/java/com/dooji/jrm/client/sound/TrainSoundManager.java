package com.dooji.jrm.client.sound;

import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

public class TrainSoundManager {
    private static final Map<Integer, TrainSoundController> controllersByTrainId = new HashMap<>();

    public static void onClientTick(Minecraft client) {
        Level level = client.level;
        if (level == null || client.player == null) {
            stopAll();
            return;
        }

        for (TrainEntity train : level.getEntitiesOfClass(TrainEntity.class, client.player.getBoundingBox().inflate(256))) {
            TrainSoundProfile profile = TrainSoundRegistry.get(train.getTrainType());
            if (profile == null) {
                continue;
            }

            TrainSoundController controller = controllerFor(train, profile);
            controller.tick(client);
        }

        Iterator<Map.Entry<Integer, TrainSoundController>> controllerIterator = controllersByTrainId.entrySet().iterator();
        while (controllerIterator.hasNext()) {
            Map.Entry<Integer, TrainSoundController> entry = controllerIterator.next();
            if (level.getEntity(entry.getKey()) == null) {
                entry.getValue().stop();
                controllerIterator.remove();
            }
        }
    }

    public static void playHorn(Level level, int trainId) {
        if (level == null) {
            return;
        }

        if (!(level.getEntity(trainId) instanceof TrainEntity train)) {
            return;
        }

        TrainSoundProfile profile = TrainSoundRegistry.get(train.getTrainType());
        if (profile == null) {
            return;
        }

        TrainSoundController controller = controllerFor(train, profile);
        controller.playHorn(Minecraft.getInstance());
    }

    private static TrainSoundController controllerFor(TrainEntity train, TrainSoundProfile profile) {
        TrainSoundController existing = controllersByTrainId.get(train.getId());
        if (existing != null && existing.usesProfile(profile)) {
            return existing;
        }

        if (existing != null) {
            existing.stop();
        }

        TrainSoundController controller = new TrainSoundController(train, profile);
        controllersByTrainId.put(train.getId(), controller);
        return controller;
    }

    public static void stopAll() {
        for (TrainSoundController controller : controllersByTrainId.values()) {
            controller.stop();
        }
        
        controllersByTrainId.clear();
    }
}
