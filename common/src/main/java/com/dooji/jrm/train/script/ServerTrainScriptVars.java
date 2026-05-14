package com.dooji.jrm.train.script;

import com.dooji.jrm.entity.TrainEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.Undefined;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ServerTrainScriptVars {
    private static final Map<UUID, Map<String, TrainScriptValue>> varsByTrain = new LinkedHashMap<>();
    private static final List<UUID> dirtyTrains = new ArrayList<>();

    private ServerTrainScriptVars() {
    }

    public static void clear() {
        varsByTrain.clear();
        dirtyTrains.clear();
    }

    public static Map<UUID, Map<String, TrainScriptValue>> all() {
        Map<UUID, Map<String, TrainScriptValue>> copy = new LinkedHashMap<>();
        for (Map.Entry<UUID, Map<String, TrainScriptValue>> entry : varsByTrain.entrySet()) {
            copy.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }

        return copy;
    }

    static boolean pollDirty(TrainEntity train) {
        return train != null && dirtyTrains.remove(train.getUUID());
    }

    static void set(TrainEntity train, String rawName, Object rawValue) {
        String name = rawName == null ? "" : rawName.trim();
        if (train == null || name.isEmpty()) {
            return;
        }

        UUID trainId = train.getUUID();
        if (rawValue == Scriptable.NOT_FOUND || rawValue == Undefined.instance) {
            Map<String, TrainScriptValue> vars = varsByTrain.get(trainId);
            if (vars != null && vars.remove(name) != null) {
                markDirty(trainId);
                if (vars.isEmpty()) {
                    varsByTrain.remove(trainId);
                }
            }

            return;
        }

        TrainScriptValue value = TrainScriptValue.fromJs(rawValue);
        if (value == null) {
            return;
        }

        varsByTrain.computeIfAbsent(trainId, ignored -> new LinkedHashMap<>()).put(name, value);
        markDirty(trainId);
    }

    static TrainScriptValue get(TrainEntity train, String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        Map<String, TrainScriptValue> vars = train == null ? null : varsByTrain.get(train.getUUID());
        return vars == null ? null : vars.get(name);
    }

    public static void read(TrainEntity train, CompoundTag tag) {
        if (train == null || tag == null) {
            return;
        }

        UUID trainId = train.getUUID();
        varsByTrain.remove(trainId);
        if (!tag.contains("ScriptVars", Tag.TAG_LIST)) {
            return;
        }

        ListTag list = tag.getList("ScriptVars", Tag.TAG_COMPOUND);
        Map<String, TrainScriptValue> vars = new LinkedHashMap<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag valueTag = list.getCompound(i);
            String name = valueTag.getString("Name").trim();
            if (name.isEmpty()) {
                continue;
            }

            CompoundTag storedValue = valueTag.contains("Value", Tag.TAG_COMPOUND) ? valueTag.getCompound("Value") : valueTag;
            vars.put(name, TrainScriptValue.fromTag(storedValue));
        }

        if (!vars.isEmpty()) {
            varsByTrain.put(trainId, vars);
            if (!dirtyTrains.contains(trainId)) {
                dirtyTrains.add(trainId);
            }
        }
    }

    public static void write(TrainEntity train, CompoundTag tag) {
        if (train == null || tag == null) {
            return;
        }

        Map<String, TrainScriptValue> vars = varsByTrain.get(train.getUUID());
        if (vars == null || vars.isEmpty()) {
            return;
        }

        ListTag list = new ListTag();
        for (Map.Entry<String, TrainScriptValue> entry : vars.entrySet()) {
            TrainScriptValue value = entry.getValue();
            if (value == null) {
                continue;
            }

            CompoundTag valueTag = new CompoundTag();
            valueTag.putString("Name", entry.getKey());
            valueTag.put("Value", value.toTag());
            list.add(valueTag);
        }

        if (!list.isEmpty()) {
            tag.put("ScriptVars", list);
        }
    }

    private static void markDirty(UUID trainId) {
        if (trainId == null || dirtyTrains.contains(trainId)) {
            return;
        }

        dirtyTrains.add(trainId);
    }
}
