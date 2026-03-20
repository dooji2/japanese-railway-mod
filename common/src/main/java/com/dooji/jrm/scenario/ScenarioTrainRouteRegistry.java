package com.dooji.jrm.scenario;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ScenarioTrainRouteRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_train_routes";
    private static final Map<ResourceKey<Level>, ScenarioTrainRouteRegistry> clientRegistryByDimension = new HashMap<>();

    private final Map<UUID, List<RouteStop>> routesByConsist = new HashMap<>();

    public static ScenarioTrainRouteRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioTrainRouteRegistry::new, ScenarioTrainRouteRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioTrainRouteRegistry());
    }

    public List<RouteStop> route(UUID consistId) {
        List<RouteStop> routeStops = routesByConsist.get(consistId);
        if (routeStops == null) {
            return List.of();
        }

        return List.copyOf(routeStops);
    }

    public void setRoute(UUID consistId, List<RouteStop> routeStops) {
        if (routeStops.isEmpty()) {
            routesByConsist.remove(consistId);
        } else {
            routesByConsist.put(consistId, List.copyOf(routeStops));
        }

        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag routeList = new ListTag();
        for (Map.Entry<UUID, List<RouteStop>> entry : routesByConsist.entrySet()) {
            CompoundTag routeTag = new CompoundTag();
            routeTag.putUUID("ConsistId", entry.getKey());

            ListTag stopList = new ListTag();
            for (RouteStop routeStop : entry.getValue()) {
                CompoundTag stopTag = new CompoundTag();
                stopTag.putInt("PlatformMarkerId", routeStop.platformMarkerId());
                stopTag.putBoolean("Enabled", routeStop.enabled());
                stopList.add(stopTag);
            }

            routeTag.put("Stops", stopList);
            routeList.add(routeTag);
        }

        tag.put("Routes", routeList);
        return tag;
    }

    private static ScenarioTrainRouteRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioTrainRouteRegistry registry = new ScenarioTrainRouteRegistry();
        ListTag routeList = tag.getList("Routes", Tag.TAG_COMPOUND);
        for (int routeIndex = 0; routeIndex < routeList.size(); routeIndex++) {
            CompoundTag routeTag = routeList.getCompound(routeIndex);
            UUID consistId = routeTag.getUUID("ConsistId");

            List<RouteStop> routeStops = new ArrayList<>();
            ListTag stopList = routeTag.getList("Stops", Tag.TAG_COMPOUND);
            for (int stopIndex = 0; stopIndex < stopList.size(); stopIndex++) {
                CompoundTag stopTag = stopList.getCompound(stopIndex);
                routeStops.add(new RouteStop(stopTag.getInt("PlatformMarkerId"), stopTag.getBoolean("Enabled")));
            }

            if (!routeStops.isEmpty()) {
                registry.routesByConsist.put(consistId, List.copyOf(routeStops));
            }
        }

        return registry;
    }

    public record RouteStop(int platformMarkerId, boolean enabled) {}
}
