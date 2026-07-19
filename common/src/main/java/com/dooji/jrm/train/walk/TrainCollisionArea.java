package com.dooji.jrm.train.walk;

import com.dooji.jrm.train.door.TrainDoorSide;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public record TrainCollisionArea(List<TrainCollisionBox> floors, List<TrainCollisionBox> solids, List<TrainDoorway> doorways, List<TrainRamp> ramps) {
    public static final TrainCollisionArea EMPTY = new TrainCollisionArea(List.of(), List.of(), List.of(), List.of());

    public TrainCollisionArea {
        floors = List.copyOf(floors);
        solids = List.copyOf(solids);
        doorways = List.copyOf(doorways);
        ramps = List.copyOf(ramps);
    }

    public boolean isEmpty() {
        return floors.isEmpty() && solids.isEmpty() && doorways.isEmpty() && ramps.isEmpty();
    }

    public TrainCollisionArea translatedY(double offset) {
        if (offset == 0.0 || isEmpty()) {
            return this;
        }

        Vec3 translation = new Vec3(0.0, offset, 0.0);
        return new TrainCollisionArea(
                floors.stream().map(box -> new TrainCollisionBox(box.id(), box.min().add(translation), box.max().add(translation))).toList(),
                solids.stream().map(box -> new TrainCollisionBox(box.id(), box.min().add(translation), box.max().add(translation))).toList(),
                doorways.stream().map(doorway -> new TrainDoorway(doorway.id(), doorway.side(), doorway.min().add(translation), doorway.max().add(translation))).toList(),
                ramps.stream().map(ramp -> new TrainRamp(ramp.id(), ramp.fromFloorId(), ramp.toFloorId(), ramp.min().add(translation), ramp.max().add(translation), ramp.axis())).toList()
        );
    }

    public static TrainCollisionArea fromJson(JsonObject root) {
        if (root == null || !root.has("collisionArea") || !root.get("collisionArea").isJsonObject()) {
            return EMPTY;
        }

        JsonObject walkable = root.getAsJsonObject("collisionArea");
        return new TrainCollisionArea(
                parseBoxes(walkable, "floors"),
                parseBoxes(walkable, "solids"),
                parseDoorways(walkable),
                parseRamps(walkable)
        );
    }

    private static List<TrainCollisionBox> parseBoxes(JsonObject walkable, String name) {
        if (!walkable.has(name) || !walkable.get(name).isJsonArray()) {
            return List.of();
        }

        JsonArray array = walkable.getAsJsonArray(name);
        List<TrainCollisionBox> boxes = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject box = element.getAsJsonObject();
            Vec3 min = parseVec3(box, "min");
            Vec3 max = parseVec3(box, "max");
            if (min == null || max == null) {
                continue;
            }

            boxes.add(new TrainCollisionBox(GsonHelper.getAsString(box, "id", ""), new Vec3(-min.x, min.y, -min.z), new Vec3(-max.x, max.y, -max.z)));
        }

        return boxes.isEmpty() ? List.of() : List.copyOf(boxes);
    }

    private static List<TrainDoorway> parseDoorways(JsonObject walkable) {
        if (!walkable.has("doorways") || !walkable.get("doorways").isJsonArray()) {
            return List.of();
        }

        JsonArray array = walkable.getAsJsonArray("doorways");
        List<TrainDoorway> doorways = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject doorway = element.getAsJsonObject();
            Vec3 min = parseVec3(doorway, "min");
            Vec3 max = parseVec3(doorway, "max");
            if (min == null || max == null) {
                continue;
            }

            TrainDoorSide side = TrainDoorSide.fromString(GsonHelper.getAsString(doorway, "side", "none"));
            doorways.add(new TrainDoorway(
                    GsonHelper.getAsString(doorway, "id", ""),
                    side,
                    new Vec3(-min.x, min.y, -min.z),
                    new Vec3(-max.x, max.y, -max.z)
            ));
        }

        return doorways.isEmpty() ? List.of() : List.copyOf(doorways);
    }

    private static List<TrainRamp> parseRamps(JsonObject walkable) {
        if (!walkable.has("ramps") || !walkable.get("ramps").isJsonArray()) {
            return List.of();
        }

        JsonArray array = walkable.getAsJsonArray("ramps");
        List<TrainRamp> ramps = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }

            JsonObject ramp = element.getAsJsonObject();
            Vec3 min = parseVec3(ramp, "min");
            Vec3 max = parseVec3(ramp, "max");
            if (min == null || max == null) {
                continue;
            }

            ramps.add(new TrainRamp(
                    GsonHelper.getAsString(ramp, "id", ""),
                    GsonHelper.getAsString(ramp, "from", ""),
                    GsonHelper.getAsString(ramp, "to", ""),
                    new Vec3(-min.x, min.y, -min.z),
                    new Vec3(-max.x, max.y, -max.z),
                    TrainRamp.Axis.fromString(GsonHelper.getAsString(ramp, "axis", "z"))
            ));
        }

        return ramps.isEmpty() ? List.of() : List.copyOf(ramps);
    }

    private static Vec3 parseVec3(JsonObject object, String name) {
        if (!object.has(name) || !object.get(name).isJsonArray()) {
            return null;
        }

        JsonArray array = object.getAsJsonArray(name);
        if (array.size() < 3) {
            return null;
        }

        return new Vec3(array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble());
    }
}
