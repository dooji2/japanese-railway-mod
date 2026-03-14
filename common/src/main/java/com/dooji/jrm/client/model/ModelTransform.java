package com.dooji.jrm.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.phys.Vec3;

public record ModelTransform(Vec3 offset, Vec3 rotation, Vec3 scale) {
    public static ModelTransform identity() {
        return new ModelTransform(Vec3.ZERO, Vec3.ZERO, new Vec3(1.0, 1.0, 1.0));
    }

    public static ModelTransform fromJson(JsonObject jsonObject) {
        if (jsonObject == null) {
            return identity();
        }

        Vec3 offset = readVec3(jsonObject.get("offset"), Vec3.ZERO);
        Vec3 rotation = readVec3(jsonObject.get("rotation"), Vec3.ZERO);
        Vec3 scale = readVec3(jsonObject.get("scale"), new Vec3(1.0, 1.0, 1.0));
        return new ModelTransform(offset, rotation, scale);
    }

    private static Vec3 readVec3(JsonElement element, Vec3 fallback) {
        if (element == null || element.isJsonNull()) {
            return fallback;
        }

        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            if (array.size() >= 3) {
                double offsetX = array.get(0).getAsDouble();
                double offsetY = array.get(1).getAsDouble();
                double offsetZ = array.get(2).getAsDouble();
                return new Vec3(offsetX, offsetY, offsetZ);
            }

            return fallback;
        }

        if (element.isJsonObject()) {
            JsonObject vectorObject = element.getAsJsonObject();
            double offsetX = GsonHelper.getAsDouble(vectorObject, "x", fallback.x);
            double offsetY = GsonHelper.getAsDouble(vectorObject, "y", fallback.y);
            double offsetZ = GsonHelper.getAsDouble(vectorObject, "z", fallback.z);
            return new Vec3(offsetX, offsetY, offsetZ);
        }
        
        return fallback;
    }
}
