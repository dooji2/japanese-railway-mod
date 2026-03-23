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

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ScenarioTrainDriverRegistry extends SavedData {
    private static final String dataName = "jrm_scenario_train_driver";
    private static final Map<ResourceKey<Level>, ScenarioTrainDriverRegistry> clientRegistryByDimension = new HashMap<>();

    private final Map<UUID, DriverState> statesByConsist = new HashMap<>();

    public static ScenarioTrainDriverRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioTrainDriverRegistry::new, ScenarioTrainDriverRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioTrainDriverRegistry());
    }

    public DriverState state(UUID consistId) {
        if (consistId == null) {
            return DriverState.disabled();
        }

        return statesByConsist.getOrDefault(consistId, DriverState.disabled());
    }

    public void setEnabled(UUID consistId, boolean enabled) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(enabled, driverState.loopRoute(), enabled ? driverState.runtime() : null));
    }

    public void setLoopRoute(UUID consistId, boolean loopRoute) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(driverState.enabled(), loopRoute, driverState.runtime()));
    }

    public void setRuntime(UUID consistId, DriverRuntime driverRuntime) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(driverState.enabled(), driverState.loopRoute(), driverRuntime));
    }

    public void clearRuntime(UUID consistId) {
        DriverState driverState = state(consistId);
        setState(consistId, new DriverState(driverState.enabled(), driverState.loopRoute(), null));
    }

    public void setState(UUID consistId, DriverState driverState) {
        if (consistId == null || driverState == null) {
            return;
        }

        DriverState normalizedState = driverState.normalized();
        if (!normalizedState.enabled() && !normalizedState.loopRoute() && normalizedState.runtime() == null) {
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
            stateTag.putBoolean("LoopRoute", driverState.loopRoute());

            if (driverState.runtime() != null) {
                CompoundTag runtimeTag = new CompoundTag();
                runtimeTag.putUUID("LeadTrainId", driverState.runtime().leadTrainId());
                runtimeTag.putBoolean("UseRearAnchor", driverState.runtime().useRearAnchor());
                runtimeTag.putDouble("SearchX", driverState.runtime().searchCenter().x);
                runtimeTag.putDouble("SearchY", driverState.runtime().searchCenter().y);
                runtimeTag.putDouble("SearchZ", driverState.runtime().searchCenter().z);
                runtimeTag.putInt("NextStopIndex", driverState.runtime().nextStopIndex());
                runtimeTag.putLong("DwellTicksRemaining", driverState.runtime().dwellTicksRemaining());
                runtimeTag.putBoolean("CompletedLoop", driverState.runtime().completedLoop());
                stateTag.put("Runtime", runtimeTag);
            }

            stateList.add(stateTag);
        }

        tag.put("States", stateList);
        return tag;
    }

    private static ScenarioTrainDriverRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioTrainDriverRegistry registry = new ScenarioTrainDriverRegistry();
        ListTag stateList = tag.getList("States", Tag.TAG_COMPOUND);
        for (int stateIndex = 0; stateIndex < stateList.size(); stateIndex++) {
            CompoundTag stateTag = stateList.getCompound(stateIndex);
            if (!stateTag.hasUUID("ConsistId")) {
                continue;
            }

            DriverState driverState = new DriverState(stateTag.getBoolean("Enabled"), stateTag.getBoolean("LoopRoute"), loadRuntime(stateTag)).normalized();
            if (!driverState.enabled() && !driverState.loopRoute() && driverState.runtime() == null) {
                continue;
            }

            registry.statesByConsist.put(stateTag.getUUID("ConsistId"), driverState);
        }

        return registry;
    }

    private static DriverRuntime loadRuntime(CompoundTag stateTag) {
        if (!stateTag.contains("Runtime", Tag.TAG_COMPOUND)) {
            return null;
        }

        CompoundTag runtimeTag = stateTag.getCompound("Runtime");
        if (!runtimeTag.hasUUID("LeadTrainId")) {
            return null;
        }

        return new DriverRuntime(
                runtimeTag.getUUID("LeadTrainId"),
                runtimeTag.getBoolean("UseRearAnchor"),
                new Vec3(runtimeTag.getDouble("SearchX"), runtimeTag.getDouble("SearchY"), runtimeTag.getDouble("SearchZ")),
                Math.max(0, runtimeTag.getInt("NextStopIndex")),
                Math.max(0L, runtimeTag.getLong("DwellTicksRemaining")),
                runtimeTag.getBoolean("CompletedLoop")
        );
    }

    public record DriverState(boolean enabled, boolean loopRoute, DriverRuntime runtime) {
        public static DriverState disabled() {
            return new DriverState(false, false, null);
        }

        public boolean running() {
            return enabled && runtime != null;
        }

        public DriverState normalized() {
            return new DriverState(enabled, loopRoute, enabled ? runtime : null);
        }
    }

    public record DriverRuntime(UUID leadTrainId, boolean useRearAnchor, Vec3 searchCenter, int nextStopIndex, long dwellTicksRemaining, boolean completedLoop) {}
}
