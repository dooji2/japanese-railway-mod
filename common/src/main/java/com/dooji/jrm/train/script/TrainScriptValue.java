package com.dooji.jrm.train.script;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.NativeArray;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.mozilla.javascript.Undefined;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class TrainScriptValue {
    private static final byte numberType = 0;
    private static final byte stringType = 1;
    private static final byte boolType = 2;
    private static final byte arrayType = 3;
    private static final byte objectType = 4;
    private static final byte nullType = 5;

    private static final int maxDepth = 32;
    private static final int maxCollectionEntries = 1024;
    private static final TrainScriptValue nullValue = new TrainScriptValue(nullType, 0.0, "", List.of(), Map.of());

    private final byte type;
    private final double number;
    private final String text;
    private final List<TrainScriptValue> values;
    private final Map<String, TrainScriptValue> fields;

    private TrainScriptValue(byte type, double number, String text, List<TrainScriptValue> values, Map<String, TrainScriptValue> fields) {
        this.type = type;
        this.number = number;
        this.text = text == null ? "" : text;
        this.values = values == null ? List.of() : List.copyOf(values);
        this.fields = fields == null ? Map.of() : Map.copyOf(fields);
    }

    public static TrainScriptValue nullValue() {
        return nullValue;
    }

    public static TrainScriptValue fromJs(Object rawValue) {
        if (rawValue == Scriptable.NOT_FOUND || rawValue == Undefined.instance) {
            return null;
        }

        return fromJs(rawValue, new IdentityHashMap<>(), 0);
    }

    private static TrainScriptValue fromJs(Object rawValue, IdentityHashMap<Object, Boolean> seen, int depth) {
        if (rawValue == null) {
            return nullValue;
        }

        if (depth >= maxDepth) {
            return nullValue;
        }

        if (rawValue instanceof Boolean bool) {
            return new TrainScriptValue(boolType, bool ? 1.0 : 0.0, "", List.of(), Map.of());
        }

        if (rawValue instanceof Number number) {
            double value = number.doubleValue();
            return Double.isFinite(value) ? new TrainScriptValue(numberType, value, "", List.of(), Map.of()) : nullValue;
        }

        if (rawValue instanceof CharSequence text) {
            return new TrainScriptValue(stringType, 0.0, text.toString(), List.of(), Map.of());
        }

        if (rawValue instanceof NativeArray array) {
            if (seen.put(rawValue, Boolean.TRUE) != null) {
                return nullValue;
            }

            try {
                int size = (int) Math.min(array.getLength(), maxCollectionEntries);
                List<TrainScriptValue> values = new ArrayList<>(size);
                for (int index = 0; index < size; index++) {
                    Object child = ScriptableObject.getProperty(array, index);
                    TrainScriptValue value = child == Scriptable.NOT_FOUND || child == Undefined.instance
                            ? nullValue
                            : fromJs(child, seen, depth + 1);
                    values.add(value == null ? nullValue : value);
                }

                return new TrainScriptValue(arrayType, 0.0, "", values, Map.of());
            } finally {
                seen.remove(rawValue);
            }
        }

        if (rawValue instanceof Scriptable scriptable) {
            if (seen.put(rawValue, Boolean.TRUE) != null) {
                return nullValue;
            }

            try {
                Map<String, TrainScriptValue> fields = new LinkedHashMap<>();
                Object[] ids = scriptable.getIds();
                int size = Math.min(ids.length, maxCollectionEntries);
                for (int index = 0; index < size; index++) {
                    Object id = ids[index];
                    String key;
                    Object child;
                    if (id instanceof Number number) {
                        int propertyIndex = number.intValue();
                        key = Integer.toString(propertyIndex);
                        child = ScriptableObject.getProperty(scriptable, propertyIndex);
                    } else {
                        key = Context.toString(id);
                        child = ScriptableObject.getProperty(scriptable, key);
                    }

                    if (key == null || key.isBlank()) {
                        continue;
                    }

                    TrainScriptValue value = child == Scriptable.NOT_FOUND || child == Undefined.instance
                            ? nullValue
                            : fromJs(child, seen, depth + 1);
                    fields.put(key, value == null ? nullValue : value);
                }

                return new TrainScriptValue(objectType, 0.0, "", List.of(), fields);
            } finally {
                seen.remove(rawValue);
            }
        }

        return new TrainScriptValue(stringType, 0.0, Context.toString(rawValue), List.of(), Map.of());
    }

    public static TrainScriptValue fromTag(CompoundTag tag) {
        if (tag == null) {
            return nullValue;
        }

        byte type = tag.getByte("Type");
        return switch (type) {
            case stringType -> new TrainScriptValue(stringType, 0.0, tag.getString("Text"), List.of(), Map.of());
            case boolType -> new TrainScriptValue(boolType, tag.contains("Bool", Tag.TAG_BYTE) ? (tag.getBoolean("Bool") ? 1.0 : 0.0) : (tag.getDouble("Number") != 0.0 ? 1.0 : 0.0), "", List.of(), Map.of());
            case arrayType -> {
                ListTag list = tag.getList("Values", Tag.TAG_COMPOUND);
                List<TrainScriptValue> values = new ArrayList<>(list.size());
                for (int index = 0; index < list.size(); index++) {
                    values.add(fromTag(list.getCompound(index)));
                }

                yield new TrainScriptValue(arrayType, 0.0, "", values, Map.of());
            }
            case objectType -> {
                ListTag list = tag.getList("Fields", Tag.TAG_COMPOUND);
                Map<String, TrainScriptValue> fields = new LinkedHashMap<>();
                for (int index = 0; index < list.size(); index++) {
                    CompoundTag entry = list.getCompound(index);
                    String name = entry.getString("Name").trim();
                    if (name.isEmpty()) {
                        continue;
                    }

                    fields.put(name, fromTag(entry.getCompound("Value")));
                }

                yield new TrainScriptValue(objectType, 0.0, "", List.of(), fields);
            }
            case nullType -> nullValue;
            case numberType -> new TrainScriptValue(numberType, tag.getDouble("Number"), "", List.of(), Map.of());
            default -> nullValue;
        };
    }

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putByte("Type", type);
        switch (type) {
            case stringType -> tag.putString("Text", text);
            case boolType -> tag.putBoolean("Bool", number != 0.0);
            case arrayType -> {
                ListTag list = new ListTag();
                for (TrainScriptValue value : values) {
                    list.add((value == null ? nullValue : value).toTag());
                }

                tag.put("Values", list);
            }
            case objectType -> {
                ListTag list = new ListTag();
                for (Map.Entry<String, TrainScriptValue> entry : fields.entrySet()) {
                    CompoundTag entryTag = new CompoundTag();
                    entryTag.putString("Name", entry.getKey());
                    entryTag.put("Value", (entry.getValue() == null ? nullValue : entry.getValue()).toTag());
                    list.add(entryTag);
                }

                tag.put("Fields", list);
            }
            case numberType -> tag.putDouble("Number", number);
            default -> {
            }
        }

        return tag;
    }

    public Object toJs(Scriptable scope) {
        return switch (type) {
            case stringType -> text;
            case boolType -> number != 0.0;
            case arrayType -> {
                Object[] raw = new Object[values.size()];
                for (int index = 0; index < values.size(); index++) {
                    raw[index] = values.get(index).toJs(scope);
                }

                yield Context.getCurrentContext().newArray(scope, raw);
            }
            case objectType -> {
                Scriptable object = Context.getCurrentContext().newObject(scope);
                for (Map.Entry<String, TrainScriptValue> entry : fields.entrySet()) {
                    ScriptableObject.putProperty(object, entry.getKey(), entry.getValue().toJs(scope));
                }

                yield object;
            }
            case nullType -> null;
            default -> number;
        };
    }

    public Object toPlainObject() {
        return switch (type) {
            case stringType -> text;
            case boolType -> number != 0.0;
            case arrayType -> {
                List<Object> plain = new ArrayList<>(values.size());
                for (TrainScriptValue value : values) {
                    plain.add(value.toPlainObject());
                }

                yield plain;
            }
            case objectType -> {
                Map<String, Object> plain = new LinkedHashMap<>();
                for (Map.Entry<String, TrainScriptValue> entry : fields.entrySet()) {
                    plain.put(entry.getKey(), entry.getValue().toPlainObject());
                }

                yield plain;
            }
            case nullType -> null;
            default -> number;
        };
    }

    public byte type() {
        return type;
    }

    public double number() {
        return number;
    }

    public String text() {
        return text;
    }

    public List<TrainScriptValue> values() {
        return values;
    }

    public Map<String, TrainScriptValue> fields() {
        return fields;
    }

    public String stringOrNull() {
        return type == stringType ? text : null;
    }

    public double numberOr(double fallback) {
        if (type == numberType || type == boolType) {
            return number;
        }

        return fallback;
    }

    public boolean isString() {
        return type == stringType;
    }

    public boolean isNumericLike() {
        return type == numberType || type == boolType;
    }
}
