package com.dooji.jrm.scenario;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
    private final Map<UUID, LineDefinition> linesById = new LinkedHashMap<>();
    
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

    public List<LineDefinition> lines() {
        return List.copyOf(linesById.values());
    }

    public LineDefinition line(UUID lineId) {
        return linesById.get(lineId);
    }

    public Map<Integer, StationDefinition> stationsByPlatformMarkerId() {
        Map<Integer, StationDefinition> stationsByPlatformMarkerId = new HashMap<>();
        for (StationDefinition station : stations) {
            for (Integer platformMarkerId : station.platformMarkerIds()) {
                stationsByPlatformMarkerId.put(platformMarkerId, station);
            }
        }

        return stationsByPlatformMarkerId;
    }

    public void setData(List<StationDefinition> nextStations, List<RouteDefinition> nextRoutes, List<LineDefinition> nextLines) {
        stations.clear();
        routes.clear();
        linesById.clear();

        for (StationDefinition station : nextStations) {
            StationDefinition normalized = normalizeStation(station);
            stations.add(normalized);
        }

        for (RouteDefinition route : nextRoutes) {
            RouteDefinition normalized = normalizeRoute(route);
            routes.add(normalized);
        }

        for (LineDefinition line : nextLines) {
            LineDefinition normalized = normalizeLine(line);
            linesById.put(normalized.lineId(), normalized);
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
                normalized = new StationDefinition(normalized.stationId(), normalized.displayName(), normalized.platformMarkerIds(), existing.teleportPosition(), normalized.major());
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
            for (Map.Entry<UUID, LineDefinition> entry : linesById.entrySet()) {
                LineDefinition line = entry.getValue();
                if (!line.stationNumbers().containsKey(stationId)) {
                    continue;
                }

                Map<UUID, String> stationNumbers = new HashMap<>(line.stationNumbers());
                stationNumbers.remove(stationId);
                entry.setValue(new LineDefinition(line.lineId(), line.displayName(), line.code(), line.color(), line.platformMarkerIds(), Map.copyOf(stationNumbers)));
            }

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

    public void upsertLine(LineDefinition line) {
        LineDefinition normalized = normalizeLine(line);
        linesById.put(normalized.lineId(), normalized);
        setDirty();
    }

    public boolean removeLine(UUID lineId) {
        if (linesById.remove(lineId) == null) {
            return false;
        }

        setDirty();
        return true;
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

            stations.set(stationIndex, new StationDefinition(station.stationId(), station.displayName(), filteredMarkerIds, station.teleportPosition(), station.major()));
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

        for (Map.Entry<UUID, LineDefinition> entry : linesById.entrySet()) {
            LineDefinition line = entry.getValue();
            List<Integer> filteredMarkerIds = filterPlatformMarkerIds(line.platformMarkerIds(), removedMarkerIdSet);
            if (filteredMarkerIds.equals(line.platformMarkerIds())) {
                continue;
            }

            entry.setValue(new LineDefinition(line.lineId(), line.displayName(), line.code(), line.color(), filteredMarkerIds, line.stationNumbers()));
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
            stationTag.putBoolean("Major", station.major());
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

        ListTag lineList = new ListTag();
        for (LineDefinition line : linesById.values()) {
            CompoundTag lineTag = new CompoundTag();
            lineTag.putUUID("LineId", line.lineId());
            lineTag.putString("DisplayName", line.displayName());
            lineTag.putString("Code", line.code());
            lineTag.putInt("Color", line.color());
            lineTag.putIntArray("PlatformMarkerIds", line.platformMarkerIds());
            ListTag stationNumberList = new ListTag();
            for (Map.Entry<UUID, String> entry : line.stationNumbers().entrySet()) {
                CompoundTag stationNumberTag = new CompoundTag();
                stationNumberTag.putUUID("StationId", entry.getKey());
                stationNumberTag.putString("Number", entry.getValue());
                stationNumberList.add(stationNumberTag);
            }

            lineTag.put("StationNumbers", stationNumberList);
            lineList.add(lineTag);
        }

        tag.put("Stations", stationList);
        tag.put("Routes", routeList);
        tag.put("Lines", lineList);
        return tag;
    }

    private static ScenarioNetworkRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioNetworkRegistry registry = new ScenarioNetworkRegistry();

        ListTag stationList = tag.getList("Stations", Tag.TAG_COMPOUND);
        for (int stationIndex = 0; stationIndex < stationList.size(); stationIndex++) {
            CompoundTag stationTag = stationList.getCompound(stationIndex);
            StationDefinition normalized = registry.normalizeStation(new StationDefinition(stationTag.getUUID("StationId"), stationTag.getString("DisplayName"), intsToList(stationTag.getIntArray("PlatformMarkerIds")), loadVec3(stationTag.getCompound("TeleportPosition")), stationTag.getBoolean("Major")));
            registry.stations.add(normalized);
        }

        ListTag routeList = tag.getList("Routes", Tag.TAG_COMPOUND);
        for (int routeIndex = 0; routeIndex < routeList.size(); routeIndex++) {
            CompoundTag routeTag = routeList.getCompound(routeIndex);
            RouteDefinition normalized = registry.normalizeRoute(new RouteDefinition(routeTag.getUUID("RouteId"), routeTag.getString("DisplayName"), intsToList(routeTag.getIntArray("PlatformMarkerIds"))));
            registry.routes.add(normalized);
        }

        ListTag lineList = tag.getList("Lines", Tag.TAG_COMPOUND);
        for (int lineIndex = 0; lineIndex < lineList.size(); lineIndex++) {
            CompoundTag lineTag = lineList.getCompound(lineIndex);
            Map<UUID, String> stationNumbers = new HashMap<>();
            ListTag stationNumberList = lineTag.getList("StationNumbers", Tag.TAG_COMPOUND);
            for (int stationNumberIndex = 0; stationNumberIndex < stationNumberList.size(); stationNumberIndex++) {
                CompoundTag stationNumberTag = stationNumberList.getCompound(stationNumberIndex);
                stationNumbers.put(stationNumberTag.getUUID("StationId"), stationNumberTag.getString("Number"));
            }

            LineDefinition normalized = registry.normalizeLine(new LineDefinition(lineTag.getUUID("LineId"), lineTag.getString("DisplayName"), lineTag.getString("Code"), lineTag.getInt("Color"), intsToList(lineTag.getIntArray("PlatformMarkerIds")), stationNumbers));
            registry.linesById.put(normalized.lineId(), normalized);
        }

        return registry;
    }

    private StationDefinition normalizeStation(StationDefinition station) {
        UUID stationId = station.stationId() != null ? station.stationId() : UUID.randomUUID();
        String displayName = normalizeName(station.displayName(), "Station", stationId);
        List<Integer> platformMarkerIds = dedupePositiveIds(station.platformMarkerIds());
        return new StationDefinition(stationId, displayName, platformMarkerIds, station.teleportPosition(), station.major());
    }

    private RouteDefinition normalizeRoute(RouteDefinition route) {
        UUID routeId = route.routeId() != null ? route.routeId() : UUID.randomUUID();
        String displayName = normalizeName(route.displayName(), "Route", routeId);
        List<Integer> platformMarkerIds = keepPositiveIds(route.platformMarkerIds());
        return new RouteDefinition(routeId, displayName, platformMarkerIds);
    }

    private LineDefinition normalizeLine(LineDefinition line) {
        UUID lineId = line.lineId();
        String displayName = normalizeName(line.displayName(), "Line", lineId);
        String code = StringUtil.truncateStringIfNecessary(line.code().trim(), 64, false);
        List<Integer> platformMarkerIds = dedupePositiveIds(line.platformMarkerIds());
        Map<UUID, String> stationNumbers = new HashMap<>();
        for (Map.Entry<UUID, String> entry : line.stationNumbers().entrySet()) {
            String number = StringUtil.truncateStringIfNecessary(entry.getValue().trim(), 16, false);
            if (!number.isEmpty()) {
                stationNumbers.put(entry.getKey(), number);
            }
        }

        return new LineDefinition(lineId, displayName, code, line.color() & 0xFFFFFF, platformMarkerIds, Map.copyOf(stationNumbers));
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

    public record StationDefinition(UUID stationId, String displayName, List<Integer> platformMarkerIds, Vec3 teleportPosition, boolean major) {}
    public record RouteDefinition(UUID routeId, String displayName, List<Integer> platformMarkerIds) {}
    public record LineDefinition(UUID lineId, String displayName, String code, int color, List<Integer> platformMarkerIds, Map<UUID, String> stationNumbers) {}
}
