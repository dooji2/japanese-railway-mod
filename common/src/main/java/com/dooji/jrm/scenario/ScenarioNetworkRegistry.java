package com.dooji.jrm.scenario;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ScenarioNetworkRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_network";
    private static final Map<ResourceKey<Level>, ScenarioNetworkRegistry> clientRegistryByDimension = new HashMap<>();

    private final List<StationDefinition> stations = new ArrayList<>();
    private final List<RouteDefinition> routes = new ArrayList<>();
    
    public static ScenarioNetworkRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioNetworkRegistry::new, ScenarioNetworkRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioNetworkRegistry());
    }

    public List<StationDefinition> stations() {
        return List.copyOf(stations);
    }

    public List<RouteDefinition> routes() {
        return List.copyOf(routes);
    }

    public void setData(List<StationDefinition> nextStations, List<RouteDefinition> nextRoutes) {
        stations.clear();
        routes.clear();

        for (StationDefinition station : nextStations) {
            StationDefinition normalized = normalizeStation(station);
            stations.add(normalized);
        }

        for (RouteDefinition route : nextRoutes) {
            RouteDefinition normalized = normalizeRoute(route);
            routes.add(normalized);
        }

        setDirty();
    }

    public StationDefinition upsertStation(StationDefinition station) {
        StationDefinition normalized = normalizeStation(station);
        for (int stationIndex = 0; stationIndex < stations.size(); stationIndex++) {
            StationDefinition existing = stations.get(stationIndex);
            if (!existing.stationId().equals(normalized.stationId())) {
                continue;
            }

            if (normalized.teleportPosition() == null && existing.teleportPosition() != null) {
                normalized = new StationDefinition(normalized.stationId(), normalized.displayName(), normalized.platformMarkerIds(), existing.teleportPosition());
            }

            stations.set(stationIndex, normalized);
            setDirty();
            return normalized;
        }

        stations.add(normalized);
        setDirty();
        return normalized;
    }

    public boolean removeStation(UUID stationId) {
        for (int stationIndex = 0; stationIndex < stations.size(); stationIndex++) {
            if (!stations.get(stationIndex).stationId().equals(stationId)) {
                continue;
            }

            stations.remove(stationIndex);
            setDirty();
            return true;
        }

        return false;
    }

    public RouteDefinition upsertRoute(RouteDefinition route) {
        RouteDefinition normalized = normalizeRoute(route);
        for (int routeIndex = 0; routeIndex < routes.size(); routeIndex++) {
            if (!routes.get(routeIndex).routeId().equals(normalized.routeId())) {
                continue;
            }

            routes.set(routeIndex, normalized);
            setDirty();
            return normalized;
        }

        routes.add(normalized);
        setDirty();
        return normalized;
    }

    public boolean removeRoute(UUID routeId) {
        for (int routeIndex = 0; routeIndex < routes.size(); routeIndex++) {
            if (!routes.get(routeIndex).routeId().equals(routeId)) {
                continue;
            }

            routes.remove(routeIndex);
            setDirty();
            return true;
        }

        return false;
    }

    public void removePlatformMarkerReferences(List<Integer> removedMarkerIds) {
        if (removedMarkerIds == null || removedMarkerIds.isEmpty()) {
            return;
        }

        boolean changed = false;
        Set<Integer> removedMarkerIdSet = Set.copyOf(removedMarkerIds);
        for (int stationIndex = 0; stationIndex < stations.size(); stationIndex++) {
            StationDefinition station = stations.get(stationIndex);
            List<Integer> filteredMarkerIds = filterPlatformMarkerIds(station.platformMarkerIds(), removedMarkerIdSet);
            if (filteredMarkerIds.equals(station.platformMarkerIds())) {
                continue;
            }

            stations.set(stationIndex, new StationDefinition(station.stationId(), station.displayName(), filteredMarkerIds, station.teleportPosition()));
            changed = true;
        }

        for (int routeIndex = 0; routeIndex < routes.size(); routeIndex++) {
            RouteDefinition route = routes.get(routeIndex);
            List<Integer> filteredMarkerIds = filterPlatformMarkerIds(route.platformMarkerIds(), removedMarkerIdSet);
            if (filteredMarkerIds.equals(route.platformMarkerIds())) {
                continue;
            }

            routes.set(routeIndex, new RouteDefinition(route.routeId(), route.displayName(), filteredMarkerIds));
            changed = true;
        }

        if (changed) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag stationList = new ListTag();
        for (StationDefinition station : stations) {
            CompoundTag stationTag = new CompoundTag();
            stationTag.putUUID("StationId", station.stationId());
            stationTag.putString("DisplayName", station.displayName());
            stationTag.putIntArray("PlatformMarkerIds", station.platformMarkerIds());
            if (station.teleportPosition() != null) {
                stationTag.put("TeleportPosition", saveVec3(station.teleportPosition()));
            }

            stationList.add(stationTag);
        }

        ListTag routeList = new ListTag();
        for (RouteDefinition route : routes) {
            CompoundTag routeTag = new CompoundTag();
            routeTag.putUUID("RouteId", route.routeId());
            routeTag.putString("DisplayName", route.displayName());
            routeTag.putIntArray("PlatformMarkerIds", route.platformMarkerIds());
            routeList.add(routeTag);
        }

        tag.put("Stations", stationList);
        tag.put("Routes", routeList);
        return tag;
    }

    private static ScenarioNetworkRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioNetworkRegistry registry = new ScenarioNetworkRegistry();

        ListTag stationList = tag.getList("Stations", Tag.TAG_COMPOUND);
        for (int stationIndex = 0; stationIndex < stationList.size(); stationIndex++) {
            CompoundTag stationTag = stationList.getCompound(stationIndex);
            StationDefinition normalized = registry.normalizeStation(new StationDefinition(stationTag.getUUID("StationId"), stationTag.getString("DisplayName"), intsToList(stationTag.getIntArray("PlatformMarkerIds")), loadVec3(stationTag.getCompound("TeleportPosition"))));
            registry.stations.add(normalized);
        }

        ListTag routeList = tag.getList("Routes", Tag.TAG_COMPOUND);
        for (int routeIndex = 0; routeIndex < routeList.size(); routeIndex++) {
            CompoundTag routeTag = routeList.getCompound(routeIndex);
            RouteDefinition normalized = registry.normalizeRoute(new RouteDefinition(routeTag.getUUID("RouteId"), routeTag.getString("DisplayName"), intsToList(routeTag.getIntArray("PlatformMarkerIds"))));
            registry.routes.add(normalized);
        }

        return registry;
    }

    private StationDefinition normalizeStation(StationDefinition station) {
        UUID stationId = station.stationId() != null ? station.stationId() : UUID.randomUUID();
        String displayName = normalizeName(station.displayName(), "Station", stationId);
        List<Integer> platformMarkerIds = dedupePositiveIds(station.platformMarkerIds());
        return new StationDefinition(stationId, displayName, platformMarkerIds, station.teleportPosition());
    }

    private RouteDefinition normalizeRoute(RouteDefinition route) {
        UUID routeId = route.routeId() != null ? route.routeId() : UUID.randomUUID();
        String displayName = normalizeName(route.displayName(), "Route", routeId);
        List<Integer> platformMarkerIds = keepPositiveIds(route.platformMarkerIds());
        return new RouteDefinition(routeId, displayName, platformMarkerIds);
    }

    private static String normalizeName(String displayName, String prefix, UUID id) {
        String trimmedName = displayName == null ? "" : displayName.trim();
        return trimmedName.isEmpty() ? prefix + "-" + id.toString().substring(0, 8) : trimmedName;
    }

    private static List<Integer> dedupePositiveIds(List<Integer> ids) {
        LinkedHashSet<Integer> uniqueIds = new LinkedHashSet<>();
        if (ids != null) {
            for (Integer id : ids) {
                if (id != null && id > 0) {
                    uniqueIds.add(id);
                }
            }
        }

        return List.copyOf(uniqueIds);
    }

    private static List<Integer> keepPositiveIds(List<Integer> ids) {
        List<Integer> filteredIds = new ArrayList<>();
        if (ids != null) {
            for (Integer id : ids) {
                if (id != null && id > 0) {
                    filteredIds.add(id);
                }
            }
        }

        return List.copyOf(filteredIds);
    }

    private static List<Integer> filterPlatformMarkerIds(List<Integer> ids, Set<Integer> removedMarkerIds) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }

        List<Integer> filteredIds = new ArrayList<>(ids.size());
        for (Integer id : ids) {
            if (id != null && id > 0 && !removedMarkerIds.contains(id)) {
                filteredIds.add(id);
            }
        }

        return List.copyOf(filteredIds);
    }

    private static CompoundTag saveVec3(Vec3 pos) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("X", pos.x);
        tag.putDouble("Y", pos.y);
        tag.putDouble("Z", pos.z);
        return tag;
    }

    private static Vec3 loadVec3(CompoundTag tag) {
        if (tag.isEmpty()) {
            return null;
        }

        return new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
    }

    private static List<Integer> intsToList(int[] values) {
        List<Integer> result = new ArrayList<>(values.length);
        for (int value : values) {
            result.add(value);
        }

        return result;
    }

    public record StationDefinition(UUID stationId, String displayName, List<Integer> platformMarkerIds, Vec3 teleportPosition) {}
    public record RouteDefinition(UUID routeId, String displayName, List<Integer> platformMarkerIds) {}
}
