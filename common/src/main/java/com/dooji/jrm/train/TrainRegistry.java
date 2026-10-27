package com.dooji.jrm.train;

import com.dooji.jrm.Constants;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

public final class TrainRegistry {
    public static final ResourceLocation defaultTrainId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "jnr_101_car");
    private static final ResourceLocation defaultMotorTrainId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "jnr_101_motor_car");
    private static final Map<ResourceLocation, TrainDefinition> trains = new LinkedHashMap<>();

    private TrainRegistry() {
    }

    public static void bootstrap() {
        ensureDefault();
    }

    public static void clear() {
        trains.clear();
    }

    public static boolean isEmpty() {
        return trains.isEmpty();
    }

    public static boolean isBuiltIn(ResourceLocation trainId) {
        return defaultTrainId.equals(trainId) || defaultMotorTrainId.equals(trainId);
    }

    public static void ensureDefault() {
        if (!trains.isEmpty()) {
            return;
        }

        register(defaultTrainId, TrainDefaultDefinition.create(defaultTrainId, false));
        register(defaultMotorTrainId, TrainDefaultDefinition.create(defaultMotorTrainId, true));
    }

    public static void register(ResourceLocation trainId, TrainDefinition def) {
        trains.put(trainId, def);
    }

    public static TrainDefinition get(ResourceLocation trainId) {
        bootstrap();
        TrainDefinition def = trains.get(trainId);
        if (def != null) {
            return def;
        }

        return trains.get(defaultTrainId);
    }

    public static TrainDefinition getDefault() {
        bootstrap();
        return trains.get(defaultTrainId);
    }
}
