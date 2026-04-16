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

    private final Map<UUID, List<UUID>> routesByConsist = new HashMap<>();

    public static ScenarioTrainRouteRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioTrainRouteRegistry::new, ScenarioTrainRouteRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioTrainRouteRegistry());
    }

    public List<UUID> route(UUID consistId) {
        List<UUID> routeIds = routesByConsist.get(consistId);
        if (routeIds != null) {
            return List.copyOf(routeIds);
        }

        return List.of();
    }

    public List<UUID> consistIds() {
        return List.copyOf(routesByConsist.keySet());
    }

    public void setRoutes(Map<UUID, List<UUID>> nextRoutesByConsist) {
        routesByConsist.clear();
        for (Map.Entry<UUID, List<UUID>> entry : nextRoutesByConsist.entrySet()) {
            List<UUID> routeIds = entry.getValue() == null ? List.of() : List.copyOf(entry.getValue());
            if (!routeIds.isEmpty()) {
                routesByConsist.put(entry.getKey(), routeIds);
            }
        }

        setDirty();
    }

    public void setRoute(UUID consistId, List<UUID> routeIds) {
        List<UUID> savedRouteIds = routeIds == null ? List.of() : List.copyOf(routeIds);
        if (savedRouteIds.isEmpty()) {
            routesByConsist.remove(consistId);
        } else {
            routesByConsist.put(consistId, savedRouteIds);
        }

        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag routeList = new ListTag();
        for (Map.Entry<UUID, List<UUID>> entry : routesByConsist.entrySet()) {
            CompoundTag routeTag = new CompoundTag();
            routeTag.putUUID("ConsistId", entry.getKey());

            ListTag routeIdsTag = new ListTag();
            for (UUID routeId : entry.getValue()) {
                CompoundTag routeIdTag = new CompoundTag();
                routeIdTag.putUUID("RouteId", routeId);
                routeIdsTag.add(routeIdTag);
            }

            routeTag.put("RouteIds", routeIdsTag);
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

            List<UUID> routeIds = new ArrayList<>();
            ListTag routeIdsTag = routeTag.getList("RouteIds", Tag.TAG_COMPOUND);
            for (int routeIdIndex = 0; routeIdIndex < routeIdsTag.size(); routeIdIndex++) {
                routeIds.add(routeIdsTag.getCompound(routeIdIndex).getUUID("RouteId"));
            }

            if (!routeIds.isEmpty()) {
                registry.routesByConsist.put(consistId, List.copyOf(routeIds));
            }
        }

        return registry;
    }
}
