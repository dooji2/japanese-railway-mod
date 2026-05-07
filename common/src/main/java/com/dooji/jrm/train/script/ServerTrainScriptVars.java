package com.dooji.jrm.train.script;

import com.dooji.jrm.entity.TrainEntity;
import org.mozilla.javascript.Context;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ServerTrainScriptVars {
    private static final Map<UUID, Map<String, Value>> varsByTrain = new LinkedHashMap<>();
    private static final List<UUID> dirtyTrains = new ArrayList<>();

    private ServerTrainScriptVars() {
    }

    public static void clear() {
        varsByTrain.clear();
        dirtyTrains.clear();
    }

    public static Map<UUID, Map<String, Value>> all() {
        Map<UUID, Map<String, Value>> copy = new LinkedHashMap<>();
        for (Map.Entry<UUID, Map<String, Value>> entry : varsByTrain.entrySet()) {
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

        Value value = Value.fromJs(rawValue);
        if (value == null) {
            return;
        }

        varsByTrain.computeIfAbsent(train.getUUID(), ignored -> new LinkedHashMap<>()).put(name, value);
        if (!dirtyTrains.contains(train.getUUID())) {
            dirtyTrains.add(train.getUUID());
        }
    }

    static Value get(TrainEntity train, String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        Map<String, Value> vars = train == null ? null : varsByTrain.get(train.getUUID());
        return vars == null ? null : vars.get(name);
    }

    public record Value(byte type, double number, String text) {
        public static final byte NUMBER = 0;
        public static final byte STRING = 1;
        public static final byte BOOL = 2;

        static Value fromJs(Object rawValue) {
            if (rawValue instanceof Boolean bool) {
                return new Value(BOOL, bool ? 1.0 : 0.0, "");
            }

            if (rawValue instanceof Number number) {
                double value = number.doubleValue();
                return Double.isFinite(value) ? new Value(NUMBER, value, "") : null;
            }

            return new Value(STRING, 0.0, Context.toString(rawValue));
        }

        public Object toJs() {
            return switch (type) {
                case STRING -> text == null ? "" : text;
                case BOOL -> number != 0.0;
                default -> number;
            };
        }
    }
}
