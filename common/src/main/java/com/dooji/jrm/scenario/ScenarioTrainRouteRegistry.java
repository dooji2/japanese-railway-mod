package com.dooji.jrm.scenario;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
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
    private static final String defaultRouteTime = "08:00";

    private final Map<UUID, List<TaskEntry>> tasksByConsist = new HashMap<>();

    public static ScenarioTrainRouteRegistry get(Level level) {
        if (level instanceof ServerLevel serverLevel) {
            return serverLevel.getDataStorage().computeIfAbsent(new SavedData.Factory<>(ScenarioTrainRouteRegistry::new, ScenarioTrainRouteRegistry::load, DataFixTypes.LEVEL), dataName);
        }

        return clientRegistryByDimension.computeIfAbsent(level.dimension(), key -> new ScenarioTrainRouteRegistry());
    }

    public List<UUID> route(UUID consistId) {
        List<TaskEntry> taskEntries = tasksByConsist.get(consistId);
        if (taskEntries != null) {
            return taskEntries.stream()
                    .filter(taskEntry -> taskEntry.type() == TaskType.ROUTE && taskEntry.routeId() != null)
                    .map(TaskEntry::routeId)
                    .toList();
        }

        return List.of();
    }

    public List<TaskEntry> taskEntries(UUID consistId) {
        List<TaskEntry> taskEntries = tasksByConsist.get(consistId);
        if (taskEntries != null && !taskEntries.isEmpty()) {
            return List.copyOf(taskEntries);
        }

        return List.of(defaultReturnToDepotTask());
    }

    public List<UUID> consistIds() {
        return List.copyOf(tasksByConsist.keySet());
    }

    public static String defaultRouteTime() {
        return defaultRouteTime;
    }

    public static TaskEntry defaultReturnToDepotTask() {
        return TaskEntry.returnToDepot(null);
    }

    public static List<TaskEntry> normalizeTaskEntries(List<TaskEntry> taskEntries) {
        return normalizeEntries(taskEntries);
    }

    public void setTasks(Map<UUID, List<TaskEntry>> nextTasksByConsist) {
        tasksByConsist.clear();
        for (Map.Entry<UUID, List<TaskEntry>> entry : nextTasksByConsist.entrySet()) {
            List<TaskEntry> taskEntries = normalizeEntries(entry.getValue());
            if (!taskEntries.isEmpty()) {
                tasksByConsist.put(entry.getKey(), taskEntries);
            }
        }

        setDirty();
    }

    public void setTaskEntries(UUID consistId, List<TaskEntry> taskEntries) {
        List<TaskEntry> savedTaskEntries = normalizeEntries(taskEntries);
        if (savedTaskEntries.isEmpty()) {
            tasksByConsist.remove(consistId);
        } else {
            tasksByConsist.put(consistId, savedTaskEntries);
        }

        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag taskList = new ListTag();
        for (Map.Entry<UUID, List<TaskEntry>> entry : tasksByConsist.entrySet()) {
            CompoundTag consistTag = new CompoundTag();
            consistTag.putUUID("ConsistId", entry.getKey());

            ListTag entryTags = new ListTag();
            for (TaskEntry taskEntry : entry.getValue()) {
                CompoundTag taskEntryTag = new CompoundTag();
                taskEntryTag.putString("Type", taskEntry.type().name());
                if (taskEntry.routeId() != null) {
                    taskEntryTag.putUUID("RouteId", taskEntry.routeId());
                }
                if (taskEntry.timeText() != null) {
                    taskEntryTag.putString("Time", taskEntry.normalizedTimeText());
                }
                if (taskEntry.sidingMarkerId() != null) {
                    taskEntryTag.putInt("SidingMarkerId", taskEntry.sidingMarkerId());
                }

                entryTags.add(taskEntryTag);
            }

            consistTag.put("TaskEntries", entryTags);
            taskList.add(consistTag);
        }

        tag.put("Routes", taskList);
        return tag;
    }

    private static ScenarioTrainRouteRegistry load(CompoundTag tag, HolderLookup.Provider provider) {
        ScenarioTrainRouteRegistry registry = new ScenarioTrainRouteRegistry();
        ListTag consistList = tag.getList("Routes", Tag.TAG_COMPOUND);
        for (int consistIndex = 0; consistIndex < consistList.size(); consistIndex++) {
            CompoundTag consistTag = consistList.getCompound(consistIndex);
            UUID consistId = consistTag.getUUID("ConsistId");

            List<TaskEntry> taskEntries = new ArrayList<>();
            if (consistTag.contains("TaskEntries", Tag.TAG_LIST)) {
                ListTag entryTags = consistTag.getList("TaskEntries", Tag.TAG_COMPOUND);
                for (int entryIndex = 0; entryIndex < entryTags.size(); entryIndex++) {
                    CompoundTag taskEntryTag = entryTags.getCompound(entryIndex);
                    TaskType taskType = readTaskType(taskEntryTag.getString("Type"));
                    taskEntries.add(new TaskEntry(
                            taskType,
                            taskEntryTag.contains("RouteId") ? taskEntryTag.getUUID("RouteId") : null,
                            taskEntryTag.contains("Time", Tag.TAG_STRING) ? taskEntryTag.getString("Time") : null,
                            taskEntryTag.contains("SidingMarkerId", Tag.TAG_INT) ? taskEntryTag.getInt("SidingMarkerId") : null
                    ).normalized());
                }
            }

            List<TaskEntry> normalizedTaskEntries = normalizeEntries(taskEntries);
            if (!normalizedTaskEntries.isEmpty()) {
                registry.tasksByConsist.put(consistId, normalizedTaskEntries);
            }
        }

        return registry;
    }

    public static void writeTaskEntry(RegistryFriendlyByteBuf buffer, TaskEntry taskEntry) {
        TaskEntry normalizedTaskEntry = taskEntry == null ? defaultReturnToDepotTask() : taskEntry.normalized();
        buffer.writeVarInt(normalizedTaskEntry.type().ordinal());
        buffer.writeBoolean(normalizedTaskEntry.routeId() != null);
        if (normalizedTaskEntry.routeId() != null) {
            buffer.writeUUID(normalizedTaskEntry.routeId());
        }
        buffer.writeBoolean(normalizedTaskEntry.timeText() != null);
        if (normalizedTaskEntry.timeText() != null) {
            buffer.writeUtf(normalizedTaskEntry.normalizedTimeText(), 5);
        }
        buffer.writeBoolean(normalizedTaskEntry.sidingMarkerId() != null);
        if (normalizedTaskEntry.sidingMarkerId() != null) {
            buffer.writeVarInt(normalizedTaskEntry.sidingMarkerId());
        }
    }

    public static TaskEntry readTaskEntry(RegistryFriendlyByteBuf buffer) {
        TaskType[] taskTypes = TaskType.values();
        int typeIndex = Math.clamp(buffer.readVarInt(), 0, taskTypes.length - 1);
        UUID routeId = buffer.readBoolean() ? buffer.readUUID() : null;
        String timeText = buffer.readBoolean() ? buffer.readUtf(5) : null;
        Integer sidingMarkerId = buffer.readBoolean() ? buffer.readVarInt() : null;
        return new TaskEntry(taskTypes[typeIndex], routeId, timeText, sidingMarkerId).normalized();
    }

    private static List<TaskEntry> normalizeEntries(List<TaskEntry> taskEntries) {
        List<TaskEntry> normalizedEntries = new ArrayList<>();
        TaskEntry returnToDepotTask = null;
        if (taskEntries != null) {
            for (TaskEntry taskEntry : taskEntries) {
                if (taskEntry == null) {
                    continue;
                }

                TaskEntry normalizedTaskEntry = taskEntry.normalized();
                if (normalizedTaskEntry == null) {
                    continue;
                }

                if (normalizedTaskEntry.type() == TaskType.RETURN_TO_DEPOT) {
                    returnToDepotTask = normalizedTaskEntry;
                    continue;
                }

                if (normalizedTaskEntry.type() == TaskType.ROUTE && normalizedTaskEntry.routeId() == null) {
                    continue;
                }

                normalizedEntries.add(normalizedTaskEntry);
            }
        }

        if (returnToDepotTask == null) {
            returnToDepotTask = defaultReturnToDepotTask();
        }

        normalizedEntries.add(returnToDepotTask);
        return List.copyOf(normalizedEntries);
    }

    private static TaskType readTaskType(String rawTaskType) {
        if (rawTaskType == null || rawTaskType.isBlank()) {
            return TaskType.ROUTE;
        }

        try {
            return TaskType.valueOf(rawTaskType);
        } catch (IllegalArgumentException exception) {
            return TaskType.ROUTE;
        }
    }

    private static String normalizeOptionalTimeText(TaskType taskType, String rawTimeText) {
        if (taskType != TaskType.ROUTE) {
            return null;
        }

        return normalizeTimeText(rawTimeText);
    }

    private static Integer normalizeOptionalSidingMarkerId(Integer rawSidingMarkerId) {
        if (rawSidingMarkerId == null || rawSidingMarkerId <= 0) {
            return null;
        }

        return rawSidingMarkerId;
    }

    public enum TaskType {
        ROUTE,
        GO_TO_DEPOT,
        RETURN_TO_DEPOT
    }

    public record TaskEntry(
            TaskType type,
            UUID routeId,
            String timeText,
            Integer sidingMarkerId
    ) {
        public static TaskEntry route(UUID routeId, String timeText) {
            return new TaskEntry(TaskType.ROUTE, routeId, timeText, null);
        }

        public static TaskEntry goToDepot(Integer sidingMarkerId) {
            return new TaskEntry(TaskType.GO_TO_DEPOT, null, null, sidingMarkerId);
        }

        public static TaskEntry returnToDepot(Integer sidingMarkerId) {
            return new TaskEntry(TaskType.RETURN_TO_DEPOT, null, null, sidingMarkerId);
        }

        public TaskEntry normalized() {
            TaskType normalizedType = type == null ? TaskType.ROUTE : type;
            return switch (normalizedType) {
                case ROUTE -> route(routeId, normalizeTimeText(timeText));
                case GO_TO_DEPOT -> goToDepot(normalizeOptionalSidingMarkerId(sidingMarkerId));
                case RETURN_TO_DEPOT -> returnToDepot(normalizeOptionalSidingMarkerId(sidingMarkerId));
            };
        }

        public boolean isFixedTerminal() {
            return type == TaskType.RETURN_TO_DEPOT;
        }

        public boolean usesTimeField() {
            return type == TaskType.ROUTE;
        }

        public boolean usesDepotAssignment() {
            return type == TaskType.GO_TO_DEPOT || type == TaskType.RETURN_TO_DEPOT;
        }

        public String normalizedTimeText() {
            return normalizeOptionalTimeText(type == null ? TaskType.ROUTE : type, timeText);
        }

        public int scheduledMinutes() {
            String normalizedTimeText = normalizedTimeText();
            if (normalizedTimeText == null) {
                return 0;
            }

            int hour = Integer.parseInt(normalizedTimeText.substring(0, 2));
            int minute = Integer.parseInt(normalizedTimeText.substring(3, 5));
            return hour * 60 + minute;
        }

        public TaskEntry withTimeText(String nextTimeText) {
            return new TaskEntry(type, routeId, nextTimeText, sidingMarkerId).normalized();
        }

        public TaskEntry withSidingMarkerId(Integer nextSidingMarkerId) {
            return new TaskEntry(type, routeId, timeText, nextSidingMarkerId).normalized();
        }
    }

    private static String normalizeTimeText(String rawTimeText) {
        if (rawTimeText == null) {
            return defaultRouteTime;
        }

        String trimmedTimeText = rawTimeText.trim();
        if (trimmedTimeText.length() != 5 || trimmedTimeText.charAt(2) != ':') {
            return defaultRouteTime;
        }

        int hourTens = Character.digit(trimmedTimeText.charAt(0), 10);
        int hourOnes = Character.digit(trimmedTimeText.charAt(1), 10);
        int minuteTens = Character.digit(trimmedTimeText.charAt(3), 10);
        int minuteOnes = Character.digit(trimmedTimeText.charAt(4), 10);
        if (hourTens < 0 || hourOnes < 0 || minuteTens < 0 || minuteOnes < 0) {
            return defaultRouteTime;
        }

        int hour = hourTens * 10 + hourOnes;
        int minute = minuteTens * 10 + minuteOnes;
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
            return defaultRouteTime;
        }

        return String.format("%02d:%02d", hour, minute);
    }
}
