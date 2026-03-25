package com.dooji.jrm.client.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class ScenarioEditorMap {
    private static double centerWorldX;
    private static double centerWorldZ;
    private static double zoom = 6.0;
    private static double zoomTarget = 6.0;
    private static ResourceKey<Level> dimension;

    private ScenarioEditorMap() {
    }

    public static void captureCenterAtScreenOpen(Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            return;
        }

        centerWorldX = client.player.getX();
        centerWorldZ = client.player.getZ();
        zoom = 6.0;
        zoomTarget = 6.0;
        dimension = client.level.dimension();
    }

    public static void moveCenterBy(double deltaX, double deltaZ) {
        centerWorldX += deltaX;
        centerWorldZ += deltaZ;
    }

    public static void setCenter(double worldX, double worldZ) {
        centerWorldX = worldX;
        centerWorldZ = worldZ;
    }

    public static void setZoomTarget(double value) {
        zoomTarget = Math.clamp(value, 1.5, 30.0);
    }

    public static void tickZoom() {
        zoom += (zoomTarget - zoom) * 0.18;
        if (Math.abs(zoomTarget - zoom) < 0.001) {
            zoom = zoomTarget;
        }
    }

    public static double centerWorldX() {
        return centerWorldX;
    }

    public static double centerWorldZ() {
        return centerWorldZ;
    }

    public static double zoom() {
        return zoom;
    }

    public static double zoomTarget() {
        return zoomTarget;
    }

    public static ResourceKey<Level> dimension() {
        return dimension;
    }
}
