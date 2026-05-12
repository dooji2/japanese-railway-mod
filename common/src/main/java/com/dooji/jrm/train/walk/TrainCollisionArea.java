package com.dooji.jrm.train.walk;

import com.dooji.jrm.train.door.TrainDoorSide;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public record TrainCollisionArea(List<TrainCollidableSurface> floors, List<TrainCollidableSurface> solids, List<TrainDoorwaySurface> doorways, List<TrainRampSurface> ramps) {
    public static final TrainCollisionArea EMPTY = new TrainCollisionArea(List.of(), List.of(), List.of(), List.of());

    public TrainCollisionArea {
        floors = floors == null ? List.of() : List.copyOf(floors);
        solids = solids == null ? List.of() : List.copyOf(solids);
        doorways = doorways == null ? List.of() : List.copyOf(doorways);
        ramps = ramps == null ? List.of() : List.copyOf(ramps);
    }

    public boolean isEmpty() {
        return floors.isEmpty() && solids.isEmpty() && doorways.isEmpty() && ramps.isEmpty();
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

    private static List<TrainCollidableSurface> parseBoxes(JsonObject walkable, String name) {
        if (!walkable.has(name) || !walkable.get(name).isJsonArray()) {
            return List.of();
        }

        JsonArray array = walkable.getAsJsonArray(name);
        List<TrainCollidableSurface> boxes = new ArrayList<>();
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

            boxes.add(new TrainCollidableSurface(GsonHelper.getAsString(box, "id", ""), min, max));
        }

        return boxes.isEmpty() ? List.of() : List.copyOf(boxes);
    }

    private static List<TrainDoorwaySurface> parseDoorways(JsonObject walkable) {
        if (!walkable.has("doorways") || !walkable.get("doorways").isJsonArray()) {
            return List.of();
        }

        JsonArray array = walkable.getAsJsonArray("doorways");
        List<TrainDoorwaySurface> doorways = new ArrayList<>();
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
            doorways.add(new TrainDoorwaySurface(
                    GsonHelper.getAsString(doorway, "id", ""),
                    side,
                    min,
                    max
            ));
        }

        return doorways.isEmpty() ? List.of() : List.copyOf(doorways);
    }

    private static List<TrainRampSurface> parseRamps(JsonObject walkable) {
        if (!walkable.has("ramps") || !walkable.get("ramps").isJsonArray()) {
            return List.of();
        }

        JsonArray array = walkable.getAsJsonArray("ramps");
        List<TrainRampSurface> ramps = new ArrayList<>();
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

            ramps.add(new TrainRampSurface(
                    GsonHelper.getAsString(ramp, "id", ""),
                    min,
                    max,
                    GsonHelper.getAsDouble(ramp, "from_y", min.y),
                    GsonHelper.getAsDouble(ramp, "to_y", max.y),
                    TrainRampSurface.Axis.fromString(GsonHelper.getAsString(ramp, "axis", "z"))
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
