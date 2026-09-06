package com.dooji.jrm.scenario;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class ScenarioTrainDriverRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_train_driver";
    private static final Map<ResourceKey<Level>, ScenarioTrainDriverRegistry> clientRegistryByDimension = new HashMap<>();
    private static final String defaultServiceType = "普通";
    private static final String defaultServiceName = "";
    private static final int defaultServiceBackgroundColor = 0x732436;
    private static final int defaultServiceTextColor = 0xF3D6DF;
    private static final String defaultPlatformDoorSide = "none";

    private final Map<UUID, DriverState> statesByConsist = new HashMap<>();
    private long scheduleOffsetMillis;

    public static ScenarioTrainDriverRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioTrainDriverRegistry::new, ScenarioTrainDriverRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioTrainDriverRegistry());
    }

    public static void tick(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            get(level).setDirty();
        }
    }

    long scheduleOffsetMillis() {
        return scheduleOffsetMillis;
    }

    public static String defaultServiceType() {
        return defaultServiceType;
    }

    public static String defaultServiceName() {
        return defaultServiceName;
    }

    public static int defaultServiceBackgroundColor() {
        return defaultServiceBackgroundColor;
    }

    public static int defaultServiceTextColor() {
        return defaultServiceTextColor;
    }

    public DriverState state(UUID consistId) {
        if (consistId == null) {
            return DriverState.disabled();
        }

        return statesByConsist.getOrDefault(consistId, DriverState.disabled());
    }

    public List<UUID> consistIds() {
        return List.copyOf(statesByConsist.keySet());
    }

    public void setStates(Map<UUID, DriverState> nextStatesByConsist) {
        statesByConsist.clear();
        for (Map.Entry<UUID, DriverState> entry : nextStatesByConsist.entrySet()) {
            DriverState normalizedState = entry.getValue() == null ? null : entry.getValue().normalized();
            if (normalizedState == null || (!normalizedState.enabled() && !normalizedState.manualScheduleActive() && !normalizedState.loopRoute() && normalizedState.runtime() == null && !normalizedState.hasCustomService())) {
                continue;
            }

            statesByConsist.put(entry.getKey(), normalizedState);
        }

        setDirty();
    }

    public void setEnabled(UUID consistId, boolean enabled) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(enabled, false, driverState.loopRoute(), enabled ? driverState.runtime() : null, driverState.serviceType(), driverState.serviceName(), driverState.serviceBackgroundColor(), driverState.serviceTextColor()));
    }

    public void setLoopRoute(UUID consistId, boolean loopRoute) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(driverState.enabled(), driverState.manualScheduleActive(), loopRoute, driverState.runtime(), driverState.serviceType(), driverState.serviceName(), driverState.serviceBackgroundColor(), driverState.serviceTextColor()));
    }

    public void setRuntime(UUID consistId, DriverRuntime driverRuntime) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(driverState.enabled(), driverState.manualScheduleActive(), driverState.loopRoute(), driverRuntime, driverState.serviceType(), driverState.serviceName(), driverState.serviceBackgroundColor(), driverState.serviceTextColor()));
    }

    public void clearRuntime(UUID consistId) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(driverState.enabled(), driverState.manualScheduleActive(), driverState.loopRoute(), null, driverState.serviceType(), driverState.serviceName(), driverState.serviceBackgroundColor(), driverState.serviceTextColor()));
    }

    public void setManualScheduleActive(UUID consistId, boolean manualScheduleActive) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(false, manualScheduleActive, driverState.loopRoute(), manualScheduleActive ? driverState.runtime() : null, driverState.serviceType(), driverState.serviceName(), driverState.serviceBackgroundColor(), driverState.serviceTextColor()));
    }

    public void setService(UUID consistId, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(driverState.enabled(), driverState.manualScheduleActive(), driverState.loopRoute(), driverState.runtime(), serviceType, serviceName, serviceBackgroundColor, serviceTextColor));
    }

    public void setState(UUID consistId, DriverState driverState) {
        if (consistId == null || driverState == null) {
            return;
        }

        DriverState normalizedState = driverState.normalized();
        if (!normalizedState.enabled() && !normalizedState.manualScheduleActive() && !normalizedState.loopRoute() && normalizedState.runtime() == null && !normalizedState.hasCustomService()) {
            statesByConsist.remove(consistId);
        } else {
            statesByConsist.put(consistId, normalizedState);
        }

        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag stateList = new ListTag();
        for (Map.Entry<UUID, DriverState> entry : statesByConsist.entrySet()) {
            DriverState driverState = entry.getValue().normalized();
            CompoundTag stateTag = new CompoundTag();
            stateTag.putUUID("ConsistId", entry.getKey());
            stateTag.putBoolean("Enabled", driverState.enabled());
            stateTag.putBoolean("ManualScheduleActive", driverState.manualScheduleActive());
            stateTag.putBoolean("LoopRoute", driverState.loopRoute());
            stateTag.putString("ServiceType", driverState.serviceType());
            stateTag.putString("ServiceName", driverState.serviceName());
            stateTag.putInt("ServiceBackgroundColor", driverState.serviceBackgroundColor());
            stateTag.putInt("ServiceTextColor", driverState.serviceTextColor());

            if (driverState.runtime() != null) {
                CompoundTag runtimeTag = new CompoundTag();
                runtimeTag.putUUID("LeadTrainId", driverState.runtime().leadTrainId());
                runtimeTag.putBoolean("UseRearAnchor", driverState.runtime().useRearAnchor());
                runtimeTag.putDouble("SearchX", driverState.runtime().searchCenter().x);
                runtimeTag.putDouble("SearchY", driverState.runtime().searchCenter().y);
                runtimeTag.putDouble("SearchZ", driverState.runtime().searchCenter().z);
                runtimeTag.putInt("GlobalTargetIndex", driverState.runtime().globalTargetIndex());
                runtimeTag.putInt("ScheduledTaskEntryIndex", driverState.runtime().scheduledTaskEntryIndex());
                runtimeTag.putLong("ScheduledTaskStartTimeMillis", driverState.runtime().scheduledTaskStartTimeMillis());
                runtimeTag.putLong("PlannedElapsedBeforeTargetTicks", driverState.runtime().plannedElapsedBeforeTargetTicks());
                runtimeTag.putLong("ScheduledTargetArrivalTimeMillis", driverState.runtime().scheduledTargetArrivalTimeMillis());
                runtimeTag.putLong("CycleAnchorTimeMillis", driverState.runtime().cycleAnchorTimeMillis());
                runtimeTag.putInt("CycleAnchorScheduledMinutes", driverState.runtime().cycleAnchorScheduledMinutes());
                runtimeTag.putBoolean("RelativeCycleScheduling", driverState.runtime().relativeCycleScheduling());
                runtimeTag.putLong("DwellTicksRemaining", driverState.runtime().dwellTicksRemaining());
                runtimeTag.putBoolean("Dwelling", driverState.runtime().dwelling());
                runtimeTag.putString("PlatformDoorSide", normalizePlatformDoorSide(driverState.runtime().platformDoorSide()));
                runtimeTag.putDouble("RemainingDistance", driverState.runtime().remainingDistance());
                runtimeTag.putLong("DelayTicks", driverState.runtime().delayTicks());
                runtimeTag.putInt("OccupiedPassengerSeatCount", driverState.runtime().occupiedPassengerSeatCount());
                runtimeTag.putBoolean("RequiredPlatformDoorsOpened", driverState.runtime().requiredPlatformDoorsOpened());
                stateTag.put("Runtime", runtimeTag);
            }

            stateList.add(stateTag);
        }

        tag.put("States", stateList);
        tag.putLong("SavedTimeMillis", System.currentTimeMillis());
        tag.putLong("ScheduleOffsetMillis", scheduleOffsetMillis);
        return tag;
    }

    private static ScenarioTrainDriverRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioTrainDriverRegistry registry = new ScenarioTrainDriverRegistry();
        long offlineMillis = tag.contains("SavedTimeMillis", Tag.TAG_LONG) ? Math.max(0L, System.currentTimeMillis() - tag.getLong("SavedTimeMillis")) : 0L;
        registry.scheduleOffsetMillis = tag.getLong("ScheduleOffsetMillis") + offlineMillis;
        ListTag stateList = tag.getList("States", Tag.TAG_COMPOUND);
        for (int stateIndex = 0; stateIndex < stateList.size(); stateIndex++) {
            CompoundTag stateTag = stateList.getCompound(stateIndex);
            if (!stateTag.hasUUID("ConsistId")) {
                continue;
            }

            DriverState driverState = new DriverState(
                    stateTag.getBoolean("Enabled"),
                    stateTag.contains("ManualScheduleActive", Tag.TAG_BYTE) && stateTag.getBoolean("ManualScheduleActive"),
                    stateTag.getBoolean("LoopRoute"),
                    loadRuntime(stateTag, offlineMillis),
                    stateTag.getString("ServiceType"),
                    stateTag.getString("ServiceName"),
                    stateTag.getInt("ServiceBackgroundColor"),
                    stateTag.getInt("ServiceTextColor")
            ).normalized();
            if (!driverState.enabled() && !driverState.manualScheduleActive() && !driverState.loopRoute() && driverState.runtime() == null && !driverState.hasCustomService()) {
                continue;
            }

            registry.statesByConsist.put(stateTag.getUUID("ConsistId"), driverState);
        }

        return registry;
    }

    private static DriverRuntime loadRuntime(CompoundTag stateTag, long offlineMillis) {
        if (!stateTag.contains("Runtime", Tag.TAG_COMPOUND)) {
            return null;
        }

        CompoundTag runtimeTag = stateTag.getCompound("Runtime");
        if (!runtimeTag.hasUUID("LeadTrainId")) {
            return null;
        }

        for (String key : List.of("ScheduledTaskStartTimeMillis", "ScheduledTargetArrivalTimeMillis", "CycleAnchorTimeMillis")) {
            if (runtimeTag.getLong(key) > 0L) {
                runtimeTag.putLong(key, runtimeTag.getLong(key) + offlineMillis);
            }
        }

        return new DriverRuntime(
                runtimeTag.getUUID("LeadTrainId"),
                runtimeTag.getBoolean("UseRearAnchor"),
                new Vec3(runtimeTag.getDouble("SearchX"), runtimeTag.getDouble("SearchY"), runtimeTag.getDouble("SearchZ")),
                Math.max(0, runtimeTag.getInt("GlobalTargetIndex")),
                runtimeTag.contains("ScheduledTaskEntryIndex", Tag.TAG_INT) ? runtimeTag.getInt("ScheduledTaskEntryIndex") : -1,
                runtimeTag.contains("ScheduledTaskStartTimeMillis", Tag.TAG_LONG) ? runtimeTag.getLong("ScheduledTaskStartTimeMillis") : -1L,
                Math.max(0L, runtimeTag.contains("PlannedElapsedBeforeTargetTicks", Tag.TAG_LONG) ? runtimeTag.getLong("PlannedElapsedBeforeTargetTicks") : 0L),
                runtimeTag.contains("ScheduledTargetArrivalTimeMillis", Tag.TAG_LONG) ? runtimeTag.getLong("ScheduledTargetArrivalTimeMillis") : -1L,
                runtimeTag.contains("CycleAnchorTimeMillis", Tag.TAG_LONG) ? runtimeTag.getLong("CycleAnchorTimeMillis") : -1L,
                runtimeTag.contains("CycleAnchorScheduledMinutes", Tag.TAG_INT) ? runtimeTag.getInt("CycleAnchorScheduledMinutes") : 0,
                runtimeTag.contains("RelativeCycleScheduling", Tag.TAG_BYTE) && runtimeTag.getBoolean("RelativeCycleScheduling"),
                Math.max(0L, runtimeTag.getLong("DwellTicksRemaining")),
                runtimeTag.getBoolean("Dwelling"),
                normalizePlatformDoorSide(runtimeTag.getString("PlatformDoorSide")),
                runtimeTag.contains("RemainingDistance", Tag.TAG_DOUBLE) ? runtimeTag.getDouble("RemainingDistance") : Double.POSITIVE_INFINITY,
                Math.max(0L, runtimeTag.contains("DelayTicks", Tag.TAG_LONG) ? runtimeTag.getLong("DelayTicks") : 0L),
                Math.max(0, runtimeTag.getInt("OccupiedPassengerSeatCount")),
                runtimeTag.contains("RequiredPlatformDoorsOpened", Tag.TAG_BYTE) && runtimeTag.getBoolean("RequiredPlatformDoorsOpened")
        );
    }

    public record DriverState(boolean enabled, boolean manualScheduleActive, boolean loopRoute, DriverRuntime runtime, String serviceType, String serviceName, int serviceBackgroundColor, int serviceTextColor) {
        public static DriverState disabled() {
            return new DriverState(false, false, false, null, defaultServiceType, defaultServiceName, defaultServiceBackgroundColor, defaultServiceTextColor);
        }

        public boolean running() {
            return scheduleActive() && runtime != null;
        }

        public boolean scheduleActive() {
            return enabled || manualScheduleActive;
        }

        public boolean hasCustomService() {
            return !defaultServiceType.equals(serviceType) || !defaultServiceName.equals(serviceName) || serviceBackgroundColor != defaultServiceBackgroundColor || serviceTextColor != defaultServiceTextColor;
        }

        public DriverState normalized() {
            boolean normalizedEnabled = enabled;
            boolean normalizedManualScheduleActive = manualScheduleActive && !normalizedEnabled;
            String normalizedServiceType = serviceType == null || serviceType.trim().isEmpty() ? defaultServiceType : serviceType.trim();
            String normalizedServiceName = serviceName == null ? "" : serviceName.trim();
            DriverRuntime normalizedRuntime = null;
            if ((normalizedEnabled || normalizedManualScheduleActive) && runtime != null) {
                normalizedRuntime = new DriverRuntime(
                        runtime.leadTrainId(),
                        runtime.useRearAnchor(),
                        runtime.searchCenter(),
                        runtime.globalTargetIndex(),
                        runtime.scheduledTaskEntryIndex(),
                        runtime.scheduledTaskStartTimeMillis(),
                        runtime.plannedElapsedBeforeTargetTicks(),
                        runtime.scheduledTargetArrivalTimeMillis(),
                        runtime.cycleAnchorTimeMillis(),
                        runtime.cycleAnchorScheduledMinutes(),
                        runtime.relativeCycleScheduling(),
                        runtime.dwellTicksRemaining(),
                        runtime.dwelling(),
                        normalizePlatformDoorSide(runtime.platformDoorSide()),
                        runtime.remainingDistance(),
                        runtime.delayTicks(),
                        runtime.occupiedPassengerSeatCount(),
                        runtime.requiredPlatformDoorsOpened()
                );
            }

            return new DriverState(normalizedEnabled, normalizedManualScheduleActive, loopRoute, normalizedRuntime, normalizedServiceType, normalizedServiceName, serviceBackgroundColor & 0xFFFFFF, serviceTextColor & 0xFFFFFF);
        }
    }

    public record DriverRuntime(
            UUID leadTrainId,
            boolean useRearAnchor,
            Vec3 searchCenter,
            int globalTargetIndex,
            int scheduledTaskEntryIndex,
            long scheduledTaskStartTimeMillis,
            long plannedElapsedBeforeTargetTicks,
            long scheduledTargetArrivalTimeMillis,
            long cycleAnchorTimeMillis,
            int cycleAnchorScheduledMinutes,
            boolean relativeCycleScheduling,
            long dwellTicksRemaining,
            boolean dwelling,
            String platformDoorSide,
            double remainingDistance,
            long delayTicks,
            int occupiedPassengerSeatCount,
            boolean requiredPlatformDoorsOpened
    ) {
        public static DriverRuntime script(int globalTargetIndex, boolean dwelling, String platformDoorSide, int occupiedPassengerSeatCount, long scheduledTargetArrivalTimeMillis) {
            return new DriverRuntime(
                    null,
                    false,
                    Vec3.ZERO,
                    Math.max(0, globalTargetIndex),
                    -1,
                    -1L,
                    0L,
                    scheduledTargetArrivalTimeMillis,
                    -1L,
                    0,
                    false,
                    0L,
                    dwelling,
                    normalizePlatformDoorSide(platformDoorSide),
                    Double.POSITIVE_INFINITY,
                    0L,
                    Math.max(0, occupiedPassengerSeatCount),
                    false
            );
        }
    }

    private static String normalizePlatformDoorSide(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return defaultPlatformDoorSide;
        }

        return raw.trim().toLowerCase(Locale.ROOT);
    }
}
