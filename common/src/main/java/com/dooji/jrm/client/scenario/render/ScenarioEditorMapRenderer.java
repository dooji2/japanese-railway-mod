package com.dooji.jrm.client.scenario.render;

import com.dooji.jrm.Constants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.dooji.jrm.client.scenario.ScenarioEditorMap;
import com.dooji.jrm.network.ScenarioMapDataPayload;
import com.dooji.jrm.network.ScenarioMapDynamicPayload;
import com.dooji.jrm.network.ScenarioMapRequestPayload;
import com.dooji.jrm.network.ScenarioSelectTrainPayload;
import com.dooji.jrm.network.ScenarioMapSubscriptionPayload;
import com.dooji.jrm.platform.Services;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ScenarioEditorMapRenderer {
    private static final ResourceLocation mapIconsTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/gui/map_icons.png");
    private static final int mapPaddingBlocks = 96;
    private static final int mapRefreshMarginBlocks = 32;
    private static final long trainInterpolationNanos = 50_000_000L;
    private static final List<ScenarioMapDataPayload.Line> staticLines = new ArrayList<>();
    private static final List<ScenarioMapDataPayload.Marker> staticMarkers = new ArrayList<>();
    private static final List<ScenarioMapDataPayload.Label> staticLabels = new ArrayList<>();
    private static final List<ScenarioMapDataPayload.Line> dynamicLines = new ArrayList<>();
    private static final List<ScenarioMapDataPayload.Marker> dynamicMarkers = new ArrayList<>();
    private static final Map<UUID, TrainVisual> trainVisuals = new HashMap<>();

    private static int cachedMinX;
    private static int cachedMaxX;
    private static int cachedMinY;
    private static int cachedMaxY;
    private static int cachedMinZ;
    private static int cachedMaxZ;
    private static ResourceKey<Level> cachedDimension;

    private static int requestedMinX;
    private static int requestedMaxX;
    private static int requestedMinY;
    private static int requestedMaxY;
    private static int requestedMinZ;
    private static int requestedMaxZ;
    private static int subscribedMinX;
    private static int subscribedMaxX;
    private static int subscribedMinY;
    private static int subscribedMaxY;
    private static int subscribedMinZ;
    private static int subscribedMaxZ;
    private static ResourceKey<Level> subscribedDimension;
    private static boolean waitingForMapData;
    private static boolean draggingMap;
    private static double zoomAnchorWorldX;
    private static double zoomAnchorWorldZ;
    private static int zoomAnchorScreenX;
    private static int zoomAnchorScreenY;
    private static boolean zoomAnchored;
    private static int renderOriginX;
    private static int renderOriginY;
    private static float renderScale = 1.0F;

    private ScenarioEditorMapRenderer() {
    }

    static void setRenderTransform(int originX, int originY, float scale) {
        renderOriginX = originX;
        renderOriginY = originY;
        renderScale = scale;
    }

    static void render(GuiGraphics guiGraphics, int x, int y, int width, int height, ScenarioMapDataPayload mapData) {
        int innerX = x + 1;
        int innerY = y + 1;
        int innerWidth = Math.max(0, width - 2);
        int innerHeight = Math.max(0, height - 2);
        if (innerWidth <= 0 || innerHeight <= 0) {
            return;
        }

        if (mapData != null) {
            renderMap(guiGraphics, innerX, innerY, innerWidth, innerHeight, 6.0, mapData);
            return;
        }

        Minecraft client = Minecraft.getInstance();
        Level level = client.level;
        if (level == null || ScenarioEditorMap.dimension() == null || !level.dimension().equals(ScenarioEditorMap.dimension())) {
            return;
        }

        ScenarioEditorMap.tickZoom();
        double pixelsPerBlock = ScenarioEditorMap.zoom();
        double centerX = innerX + innerWidth * 0.5;
        double centerY = innerY + innerHeight * 0.5;
        applyZoomAnchor(centerX, centerY, pixelsPerBlock);
        double halfWidthBlocks = innerWidth / (pixelsPerBlock * 2.0);
        double halfHeightBlocks = innerHeight / (pixelsPerBlock * 2.0);

        int viewMinX = (int) Math.floor(ScenarioEditorMap.centerWorldX() - halfWidthBlocks);
        int viewMaxX = (int) Math.ceil(ScenarioEditorMap.centerWorldX() + halfWidthBlocks);
        int viewMinZ = (int) Math.floor(ScenarioEditorMap.centerWorldZ() - halfHeightBlocks);
        int viewMaxZ = (int) Math.ceil(ScenarioEditorMap.centerWorldZ() + halfHeightBlocks);
        int centerWorldY = client.player != null ? (int) Math.floor(client.player.getY()) : 64;
        int minY = Math.max(level.getMinBuildHeight(), centerWorldY - 64);
        int maxY = Math.min(level.getMaxBuildHeight(), centerWorldY + 64);

        if (shouldRequestMapData(level, viewMinX, viewMaxX, minY, maxY, viewMinZ, viewMaxZ)) {
            requestMapData(viewMinX - mapPaddingBlocks, viewMaxX + mapPaddingBlocks, minY, maxY, viewMinZ - mapPaddingBlocks, viewMaxZ + mapPaddingBlocks);
        }

        renderMap(guiGraphics, innerX, innerY, innerWidth, innerHeight, pixelsPerBlock, null);
    }

    private static void renderMap(GuiGraphics guiGraphics, int innerX, int innerY, int innerWidth, int innerHeight, double pixelsPerBlock, ScenarioMapDataPayload mapData) {
        double centerX = innerX + innerWidth * 0.5;
        double centerY = innerY + innerHeight * 0.5;
        double worldX = mapData == null ? ScenarioEditorMap.centerWorldX() : (mapData.minX() + mapData.maxX()) * 0.5;
        double worldZ = mapData == null ? ScenarioEditorMap.centerWorldZ() : (mapData.minZ() + mapData.maxZ()) * 0.5;
        guiGraphics.fill(innerX, innerY, innerX + innerWidth, innerY + innerHeight, 0xFF0D0D0D);
        renderGrid(guiGraphics, innerX, innerY, innerWidth, innerHeight, centerX, centerY, pixelsPerBlock, worldX, worldZ);

        for (ScenarioMapDataPayload.Line line : mapData == null ? staticLines : mapData.lines()) {
            drawLine(
                    guiGraphics,
                    worldToScreen(line.x1(), worldX, centerX, pixelsPerBlock),
                    worldToScreen(line.z1(), worldZ, centerY, pixelsPerBlock),
                    worldToScreen(line.x2(), worldX, centerX, pixelsPerBlock),
                    worldToScreen(line.z2(), worldZ, centerY, pixelsPerBlock),
                    line.color(),
                    innerX,
                    innerY,
                    innerWidth,
                    innerHeight
            );
        }

        List<ScenarioMapDataPayload.Line> lines = mapData == null ? dynamicLines : List.of();
        for (ScenarioMapDataPayload.Line line : lines) {
            drawLine(
                    guiGraphics,
                    worldToScreenX(line.x1(), centerX, pixelsPerBlock),
                    worldToScreenY(line.z1(), centerY, pixelsPerBlock),
                    worldToScreenX(line.x2(), centerX, pixelsPerBlock),
                    worldToScreenY(line.z2(), centerY, pixelsPerBlock),
                    line.color(),
                    innerX,
                    innerY,
                    innerWidth,
                    innerHeight
            );
        }

        enableViewportScissor(guiGraphics, innerX, innerY, innerWidth, innerHeight);
        try {
            for (ScenarioMapDataPayload.Marker marker : mapData == null ? staticMarkers : mapData.markers()) {
                drawMarker(guiGraphics, marker, centerX, centerY, pixelsPerBlock, innerX, innerY, innerWidth, innerHeight, worldX, worldZ);
            }

            List<ScenarioMapDataPayload.Marker> markers = mapData == null ? dynamicMarkers : List.of();
            for (ScenarioMapDataPayload.Marker marker : markers) {
                drawMarker(guiGraphics, marker, centerX, centerY, pixelsPerBlock, innerX, innerY, innerWidth, innerHeight, worldX, worldZ);
            }

            renderLabels(guiGraphics, centerX, centerY, pixelsPerBlock, innerX, innerY, innerWidth, innerHeight, worldX, worldZ, mapData == null ? staticLabels : mapData.labels());
            if (mapData != null) {
                return;
            }

            renderTrains(guiGraphics, centerX, centerY, pixelsPerBlock, innerX, innerY, innerWidth, innerHeight);

            Minecraft client = Minecraft.getInstance();
            if (client.player != null) {
                drawPlayer(guiGraphics, client.player.getX(), client.player.getZ(), centerX, centerY, pixelsPerBlock, innerX, innerY, innerWidth, innerHeight);
            }
        } finally {
            guiGraphics.disableScissor();
        }
    }

    private static void enableViewportScissor(GuiGraphics guiGraphics, int x, int y, int width, int height) {
        int scissorX = renderOriginX + Math.round(x * renderScale);
        int scissorY = renderOriginY + Math.round(y * renderScale);
        int scissorMaxX = renderOriginX + Math.round((x + width) * renderScale);
        int scissorMaxY = renderOriginY + Math.round((y + height) * renderScale);
        guiGraphics.enableScissor(scissorX, scissorY, scissorMaxX, scissorMaxY);
    }

    static boolean mouseClicked(int mouseX, int mouseY, int button, int x, int y, int width, int height) {
        if (button != 0 || !ScenarioEditorPanels.hover(mouseX, mouseY, x + 1, y + 1, Math.max(0, width - 2), Math.max(0, height - 2))) {
            return false;
        }

        if (ScenarioEditorPanelsRenderer.isTrainSection()) {
            UUID consistId = findClickedTrain(mouseX, mouseY, x + 1, y + 1, Math.max(0, width - 2), Math.max(0, height - 2));
            if (consistId != null) {
                Services.PLATFORM.sendToServer(new ScenarioSelectTrainPayload(consistId));
                return true;
            }
        }

        draggingMap = true;
        return true;
    }

    static boolean mouseDragged(int button, double dragX, double dragY) {
        if (!draggingMap || button != 0) {
            return false;
        }

        zoomAnchored = false;
        ScenarioEditorMap.moveCenterBy(-dragX / ScenarioEditorMap.zoom(), -dragY / ScenarioEditorMap.zoom());
        return true;
    }

    static boolean mouseReleased(int button) {
        if (button != 0) {
            return false;
        }

        boolean handled = draggingMap;
        draggingMap = false;
        return handled;
    }

    static boolean mouseScrolled(int mouseX, int mouseY, double scrollY, int x, int y, int width, int height) {
        int innerX = x + 1;
        int innerY = y + 1;
        int innerWidth = Math.max(0, width - 2);
        int innerHeight = Math.max(0, height - 2);
        if (!ScenarioEditorPanels.hover(mouseX, mouseY, innerX, innerY, innerWidth, innerHeight) || scrollY == 0.0) {
            return false;
        }

        double centerX = innerX + innerWidth * 0.5;
        double centerY = innerY + innerHeight * 0.5;
        double pixelsPerBlock = ScenarioEditorMap.zoom();
        zoomAnchorWorldX = screenToWorldX(mouseX, centerX, pixelsPerBlock);
        zoomAnchorWorldZ = screenToWorldZ(mouseY, centerY, pixelsPerBlock);
        zoomAnchorScreenX = mouseX;
        zoomAnchorScreenY = mouseY;
        zoomAnchored = true;

        double zoomTarget = ScenarioEditorMap.zoomTarget();
        if (scrollY > 0.0) {
            ScenarioEditorMap.setZoomTarget(zoomTarget * 1.12);
        } else {
            ScenarioEditorMap.setZoomTarget(zoomTarget / 1.12);
        }

        return true;
    }

    public static void applyNetworkData(ScenarioMapDataPayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }

        boolean matchesRequested = payload.minX() == requestedMinX
                && payload.maxX() == requestedMaxX
                && payload.minY() == requestedMinY
                && payload.maxY() == requestedMaxY
                && payload.minZ() == requestedMinZ
                && payload.maxZ() == requestedMaxZ;
        boolean matchesSubscription = client.level.dimension().equals(subscribedDimension)
                && payload.minX() == subscribedMinX
                && payload.maxX() == subscribedMaxX
                && payload.minY() == subscribedMinY
                && payload.maxY() == subscribedMaxY
                && payload.minZ() == subscribedMinZ
                && payload.maxZ() == subscribedMaxZ;
        if (!matchesRequested && !matchesSubscription) {
            return;
        }

        staticLines.clear();
        staticLines.addAll(payload.lines());
        staticMarkers.clear();
        staticMarkers.addAll(payload.markers());
        staticLabels.clear();
        staticLabels.addAll(payload.labels());
        cachedMinX = payload.minX();
        cachedMaxX = payload.maxX();
        cachedMinY = payload.minY();
        cachedMaxY = payload.maxY();
        cachedMinZ = payload.minZ();
        cachedMaxZ = payload.maxZ();
        cachedDimension = client.level.dimension();
        if (matchesRequested) {
            waitingForMapData = false;
        }

        updateSubscription();
    }

    public static void applyDynamicData(ScenarioMapDynamicPayload payload) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }

        if (!client.level.dimension().equals(subscribedDimension)
                || payload.minX() != subscribedMinX
                || payload.maxX() != subscribedMaxX
                || payload.minY() != subscribedMinY
                || payload.maxY() != subscribedMaxY
                || payload.minZ() != subscribedMinZ
                || payload.maxZ() != subscribedMaxZ) {
            return;
        }

        updateTrainVisuals(payload.trains());
        dynamicLines.clear();
        dynamicLines.addAll(payload.lines());
        dynamicMarkers.clear();
        dynamicMarkers.addAll(payload.markers());
    }

    private static boolean shouldRequestMapData(Level level, int viewMinX, int viewMaxX, int minY, int maxY, int viewMinZ, int viewMaxZ) {
        return !level.dimension().equals(cachedDimension)
                || viewMinX < cachedMinX + mapRefreshMarginBlocks
                || viewMaxX > cachedMaxX - mapRefreshMarginBlocks
                || viewMinZ < cachedMinZ + mapRefreshMarginBlocks
                || viewMaxZ > cachedMaxZ - mapRefreshMarginBlocks
                || minY != cachedMinY
                || maxY != cachedMaxY;
    }

    private static void requestMapData(int minX, int maxX, int minY, int maxY, int minZ, int maxZ) {
        if (waitingForMapData
                && minX == requestedMinX
                && maxX == requestedMaxX
                && minY == requestedMinY
                && maxY == requestedMaxY
                && minZ == requestedMinZ
                && maxZ == requestedMaxZ) {
            return;
        }

        waitingForMapData = true;
        requestedMinX = minX;
        requestedMaxX = maxX;
        requestedMinY = minY;
        requestedMaxY = maxY;
        requestedMinZ = minZ;
        requestedMaxZ = maxZ;
        Services.PLATFORM.sendToServer(new ScenarioMapRequestPayload(minX, maxX, minY, maxY, minZ, maxZ));
    }

    private static void renderGrid(GuiGraphics guiGraphics, int x, int y, int width, int height, double centerX, double centerY, double pixelsPerBlock, double centerWorldX, double centerWorldZ) {
        double halfWidthBlocks = width / (pixelsPerBlock * 2.0);
        double halfHeightBlocks = height / (pixelsPerBlock * 2.0);
        int minGridX = (int) Math.floor((centerWorldX - halfWidthBlocks) / 16.0) * 16;
        int maxGridX = (int) Math.ceil((centerWorldX + halfWidthBlocks) / 16.0) * 16;
        int minGridZ = (int) Math.floor((centerWorldZ - halfHeightBlocks) / 16.0) * 16;
        int maxGridZ = (int) Math.ceil((centerWorldZ + halfHeightBlocks) / 16.0) * 16;

        for (int worldX = minGridX; worldX <= maxGridX; worldX += 16) {
            int lineX = (int) Math.round(worldToScreen(worldX, centerWorldX, centerX, pixelsPerBlock));
            if (lineX >= x && lineX < x + width) {
                guiGraphics.fill(lineX, y, lineX + 1, y + height, 0x66383838);
            }
        }

        for (int worldZ = minGridZ; worldZ <= maxGridZ; worldZ += 16) {
            int lineY = (int) Math.round(worldToScreen(worldZ, centerWorldZ, centerY, pixelsPerBlock));
            if (lineY >= y && lineY < y + height) {
                guiGraphics.fill(x, lineY, x + width, lineY + 1, 0x66383838);
            }
        }
    }

    private static void drawMarker(GuiGraphics guiGraphics, ScenarioMapDataPayload.Marker marker, double centerX, double centerY, double pixelsPerBlock, int x, int y, int width, int height, double worldX, double worldZ) {
        double drawX = worldToScreen(marker.x(), worldX, centerX, pixelsPerBlock);
        double drawY = worldToScreen(marker.z(), worldZ, centerY, pixelsPerBlock);
        switch (marker.kind()) {
            case ScenarioMapDataPayload.markerSignalRed -> drawMapIcon(guiGraphics, drawX, drawY, 0, 30, 16, 16, x, y, width, height);
            case ScenarioMapDataPayload.markerSignalYellow -> drawMapIcon(guiGraphics, drawX, drawY, 16, 30, 16, 16, x, y, width, height);
            case ScenarioMapDataPayload.markerSignalGreen -> drawMapIcon(guiGraphics, drawX, drawY, 32, 30, 16, 16, x, y, width, height);
            case ScenarioMapDataPayload.markerDeadEnd -> drawDeadEnd(guiGraphics, drawX, drawY, marker.dirX(), marker.dirZ(), x, y, width, height);
            default -> {}
        }
    }

    private static void drawPlayer(GuiGraphics guiGraphics, double worldX, double worldZ, double centerX, double centerY, double pixelsPerBlock, int x, int y, int width, int height) {
        drawMapIcon(guiGraphics, worldToScreenX(worldX, centerX, pixelsPerBlock), worldToScreenY(worldZ, centerY, pixelsPerBlock), 0, 14, 16, 16, x, y, width, height);
    }

    private static void renderTrains(GuiGraphics guiGraphics, double centerX, double centerY, double pixelsPerBlock, int x, int y, int width, int height) {
        tickTrainVisuals();
        for (TrainVisual trainVisual : trainVisuals.values()) {
            drawTrainSprite(guiGraphics, worldToScreenX(trainVisual.displayX(), centerX, pixelsPerBlock), worldToScreenY(trainVisual.displayZ(), centerY, pixelsPerBlock), trainVisual.dirX(), trainVisual.dirZ(), trainVisual.length() * pixelsPerBlock, trainVisual.locomotive(), x, y, width, height);
        }
    }

    private static void renderLabels(GuiGraphics guiGraphics, double centerX, double centerY, double pixelsPerBlock, int x, int y, int width, int height, double worldX, double worldZ, List<ScenarioMapDataPayload.Label> labels) {
        Font font = Minecraft.getInstance().font;
        for (ScenarioMapDataPayload.Label label : labels) {
            drawLabel(guiGraphics, font, label, centerX, centerY, pixelsPerBlock, x, y, width, height, worldX, worldZ);
        }
    }

    private static void drawLabel(GuiGraphics guiGraphics, Font font, ScenarioMapDataPayload.Label label, double centerX, double centerY, double pixelsPerBlock, int x, int y, int width, int height, double worldX, double worldZ) {
        String text = label.text();
        if (text == null || text.isBlank()) {
            return;
        }

        double drawX = worldToScreen(label.x(), worldX, centerX, pixelsPerBlock);
        double drawY = worldToScreen(label.z(), worldZ, centerY, pixelsPerBlock);
        int margin = 48;
        if (drawX < x - margin || drawX > x + width + margin || drawY < y - margin || drawY > y + height + margin) {
            return;
        }

        double directionLength = Math.sqrt(label.dirX() * label.dirX() + label.dirZ() * label.dirZ());
        if (directionLength < 1.0e-6) {
            return;
        }

        double normalizedDirX = label.dirX() / directionLength;
        double normalizedDirZ = label.dirZ() / directionLength;
        double angleDegrees = Math.toDegrees(Math.atan2(normalizedDirZ, normalizedDirX));
        if (angleDegrees > 90.0 || angleDegrees < -90.0) {
            angleDegrees += 180.0;
        }

        float scale;
        if (pixelsPerBlock >= 6.0) {
            scale = 0.8f;
        } else if (pixelsPerBlock >= 2.0) {
            scale = 0.65f;
        } else if (pixelsPerBlock >= 1.0) {
            scale = 0.55f;
        } else {
            scale = 0.45f;
        }
        
        int textWidth = font.width(text);

        guiGraphics.pose().pushPose();
        double offsetDistance = 7.0 * scale;
        double offsetX = -normalizedDirZ * offsetDistance;
        double offsetY = normalizedDirX * offsetDistance;
        guiGraphics.pose().translate(drawX + offsetX, drawY + offsetY, 0.0);
        guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees((float) angleDegrees));
        guiGraphics.pose().scale(scale, scale, 1.0f);
        int textX = -textWidth / 2;
        int textY = -4;
        guiGraphics.drawString(font, text, textX, textY, label.color(), false);
        guiGraphics.pose().popPose();
    }

    private static UUID findClickedTrain(int mouseX, int mouseY, int x, int y, int width, int height) {
        double pixelsPerBlock = ScenarioEditorMap.zoom();
        double centerX = x + width * 0.5;
        double centerY = y + height * 0.5;
        TrainVisual bestTrainVisual = null;
        double bestDistanceSquared = Double.POSITIVE_INFINITY;
        tickTrainVisuals();
        for (TrainVisual trainVisual : trainVisuals.values()) {
            double screenX = worldToScreenX(trainVisual.displayX(), centerX, pixelsPerBlock);
            double screenY = worldToScreenY(trainVisual.displayZ(), centerY, pixelsPerBlock);
            double distanceSquared = trainHitDistanceSquared(mouseX, mouseY, screenX, screenY, trainVisual.dirX(), trainVisual.dirZ(), trainVisual.length() * pixelsPerBlock, trainVisual.locomotive());
            if (Double.isInfinite(distanceSquared) || distanceSquared >= bestDistanceSquared) {
                continue;
            }

            bestDistanceSquared = distanceSquared;
            bestTrainVisual = trainVisual;
        }

        return bestTrainVisual == null ? null : bestTrainVisual.consistId();
    }

    private static double trainHitDistanceSquared(double mouseX, double mouseY, double centerX, double centerY, double dirX, double dirZ, double lengthPixels, boolean locomotive) {
        double directionLength = Math.sqrt(dirX * dirX + dirZ * dirZ);
        if (directionLength < 1.0e-6) {
            dirX = 1.0;
            dirZ = 0.0;
        } else {
            dirX /= directionLength;
            dirZ /= directionLength;
        }

        int spriteHeight = 7;
        int leftWidth = 3;
        int rightWidth = locomotive ? 5 : 3;
        int totalWidth = Math.max(leftWidth + rightWidth, (int) Math.round(lengthPixels) - 1);
        double localX = (mouseX - centerX) * dirX + (mouseY - centerY) * dirZ;
        double localY = -(mouseX - centerX) * dirZ + (mouseY - centerY) * dirX;
        double halfWidth = totalWidth * 0.5;
        double halfHeight = spriteHeight * 0.5;
        if (localX < -halfWidth || localX > halfWidth || localY < -halfHeight || localY > halfHeight) {
            return Double.POSITIVE_INFINITY;
        }

        return localX * localX + localY * localY;
    }

    private static void drawTrainSprite(GuiGraphics guiGraphics, double centerDrawX, double centerDrawY, double dirX, double dirZ, double lengthPixels, boolean locomotive, int x, int y, int width, int height) {
        int drawX = (int) Math.round(centerDrawX);
        int drawY = (int) Math.round(centerDrawY);
        int spriteHeight = 7;
        int padding = Math.max((int) Math.ceil(lengthPixels), spriteHeight);
        if (drawX + padding < x || drawX - padding >= x + width || drawY + padding < y || drawY - padding >= y + height) {
            return;
        }

        double directionLength = Math.sqrt(dirX * dirX + dirZ * dirZ);
        if (directionLength < 1.0e-6) {
            dirX = 1.0;
            dirZ = 0.0;
        } else {
            dirX /= directionLength;
            dirZ /= directionLength;
        }

        int leftWidth = 3;
        int rightWidth = locomotive ? 5 : 3;
        int middleU = 3;
        int v = locomotive ? 7 : 0;
        int totalWidth = Math.max(leftWidth + rightWidth, (int) Math.round(lengthPixels) - 1);
        int middleWidth = Math.max(0, totalWidth - leftWidth - rightWidth);
        float angle = (float) Math.atan2(dirZ, dirX);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(drawX, drawY, 0.0);
        guiGraphics.pose().mulPose(Axis.ZP.rotation(angle));
        guiGraphics.pose().translate(-totalWidth * 0.5, -spriteHeight * 0.5, 0.0);
        RenderSystem.enableBlend();
        guiGraphics.blit(mapIconsTexture, 0, 0, 0, v, leftWidth, spriteHeight, 128, 128);
        for (int middleIndex = 0; middleIndex < middleWidth; middleIndex++) {
            guiGraphics.blit(mapIconsTexture, leftWidth + middleIndex, 0, middleU, v, 1, spriteHeight, 128, 128);
        }

        guiGraphics.blit(mapIconsTexture, leftWidth + middleWidth, 0, 15, v, rightWidth, spriteHeight, 128, 128);
        guiGraphics.pose().popPose();
    }

    private static void drawMapIcon(GuiGraphics guiGraphics, double centerDrawX, double centerDrawY, int u, int v, int spriteWidth, int spriteHeight, int x, int y, int width, int height) {
        int drawX = (int) Math.round(centerDrawX) - spriteWidth / 2;
        int drawY = (int) Math.round(centerDrawY) - spriteHeight / 2;
        if (drawX + spriteWidth < x || drawX >= x + width || drawY + spriteHeight < y || drawY >= y + height) {
            return;
        }

        RenderSystem.enableBlend();
        guiGraphics.blit(mapIconsTexture, drawX, drawY, u, v, spriteWidth, spriteHeight, 128, 128);
    }

    private static void drawDeadEnd(GuiGraphics guiGraphics, double endX, double endY, double dirX, double dirZ, int x, int y, int width, int height) {
        int spriteWidth = 5;
        int spriteHeight = 13;
        int padding = Math.max(spriteWidth, spriteHeight);
        int drawX = (int) Math.round(endX);
        int drawY = (int) Math.round(endY);
        if (drawX + padding < x || drawX - padding >= x + width || drawY + padding < y || drawY - padding >= y + height) {
            return;
        }

        float angle = (float) Math.atan2(dirZ, dirX);
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(endX, endY, 0.0);
        guiGraphics.pose().mulPose(Axis.ZP.rotation(angle));
        guiGraphics.pose().translate(-1.0, -spriteHeight * 0.5, 0.0);
        RenderSystem.enableBlend();
        guiGraphics.blit(mapIconsTexture, 0, 0, 0, 46, spriteWidth, spriteHeight, 128, 128);
        guiGraphics.pose().popPose();
    }

    private static void updateTrainVisuals(List<ScenarioMapDataPayload.TrainMarker> nextTrains) {
        Map<UUID, ScenarioMapDataPayload.TrainMarker> nextById = new HashMap<>();
        for (ScenarioMapDataPayload.TrainMarker train : nextTrains) {
            nextById.put(train.trainId(), train);
        }

        trainVisuals.entrySet().removeIf(entry -> !nextById.containsKey(entry.getKey()));
        long now = System.nanoTime();
        for (ScenarioMapDataPayload.TrainMarker train : nextTrains) {
            TrainVisual trainVisual = trainVisuals.get(train.trainId());
            if (trainVisual == null) {
                trainVisuals.put(train.trainId(), new TrainVisual(
                        train.trainId(),
                        train.consistId(),
                        train.locomotive(),
                        train.length(),
                        train.x(),
                        train.z(),
                        train.x(),
                        train.z(),
                        train.x(),
                        train.z(),
                        train.dirX(),
                        train.dirZ(),
                        now
                ));
                continue;
            }

            double currentX = trainVisual.displayX();
            double currentZ = trainVisual.displayZ();
            trainVisuals.put(train.trainId(), new TrainVisual(
                    train.trainId(),
                    train.consistId(),
                    train.locomotive(),
                    train.length(),
                    currentX,
                    currentZ,
                    currentX,
                    currentZ,
                    train.x(),
                    train.z(),
                    train.dirX(),
                    train.dirZ(),
                    now
            ));
        }
    }

    private static void tickTrainVisuals() {
        long now = System.nanoTime();
        List<TrainVisual> updated = new ArrayList<>(trainVisuals.size());
        for (TrainVisual trainVisual : trainVisuals.values()) {
            double animation = Math.min(1.0, (now - trainVisual.lastSyncNanos()) / (double) trainInterpolationNanos);
            updated.add(new TrainVisual(
                    trainVisual.trainId(),
                    trainVisual.consistId(),
                    trainVisual.locomotive(),
                    trainVisual.length(),
                    trainVisual.startX() + (trainVisual.targetX() - trainVisual.startX()) * animation,
                    trainVisual.startZ() + (trainVisual.targetZ() - trainVisual.startZ()) * animation,
                    trainVisual.startX(),
                    trainVisual.startZ(),
                    trainVisual.targetX(),
                    trainVisual.targetZ(),
                    trainVisual.dirX(),
                    trainVisual.dirZ(),
                    trainVisual.lastSyncNanos()
            ));
        }

        trainVisuals.clear();
        for (TrainVisual trainVisual : updated) {
            trainVisuals.put(trainVisual.trainId(), trainVisual);
        }
    }

    private static double worldToScreen(double position, double worldCenter, double center, double pixelsPerBlock) {
        return center + (position - worldCenter) * pixelsPerBlock;
    }

    private static double worldToScreenX(double worldX, double centerX, double pixelsPerBlock) {
        return worldToScreen(worldX, ScenarioEditorMap.centerWorldX(), centerX, pixelsPerBlock);
    }

    private static double worldToScreenY(double worldZ, double centerY, double pixelsPerBlock) {
        return worldToScreen(worldZ, ScenarioEditorMap.centerWorldZ(), centerY, pixelsPerBlock);
    }

    private static double screenToWorldX(double screenX, double centerX, double pixelsPerBlock) {
        return ScenarioEditorMap.centerWorldX() + (screenX - centerX) / pixelsPerBlock;
    }

    private static double screenToWorldZ(double screenY, double centerY, double pixelsPerBlock) {
        return ScenarioEditorMap.centerWorldZ() + (screenY - centerY) / pixelsPerBlock;
    }

    private static void drawLine(GuiGraphics guiGraphics, double x1, double y1, double x2, double y2, int color, int clipX, int clipY, int clipWidth, int clipHeight) {
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1))));
        for (int step = 0; step <= steps; step++) {
            double progress = (double) step / steps;
            int drawX = (int) Math.round(x1 + (x2 - x1) * progress);
            int drawY = (int) Math.round(y1 + (y2 - y1) * progress);
            if (!ScenarioEditorPanels.hover(drawX, drawY, clipX, clipY, clipWidth, clipHeight)) {
                continue;
            }

            guiGraphics.fill(drawX, drawY, drawX + 1, drawY + 1, color);
        }
    }

    public static void onScreenOpened() {
        clear();
    }

    public static void onScreenClosed() {
        if (subscribedDimension != null) {
            Services.PLATFORM.sendToServer(new ScenarioMapSubscriptionPayload(subscribedMinX, subscribedMaxX, subscribedMinY, subscribedMaxY, subscribedMinZ, subscribedMaxZ, false));
        }

        clear();
    }

    private static void applyZoomAnchor(double centerX, double centerY, double pixelsPerBlock) {
        if (!zoomAnchored) {
            return;
        }

        ScenarioEditorMap.setCenter(zoomAnchorWorldX - (zoomAnchorScreenX - centerX) / pixelsPerBlock, zoomAnchorWorldZ - (zoomAnchorScreenY - centerY) / pixelsPerBlock);
        if (Math.abs(ScenarioEditorMap.zoomTarget() - ScenarioEditorMap.zoom()) < 0.001) {
            zoomAnchored = false;
        }
    }

    private static void updateSubscription() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !client.level.dimension().equals(cachedDimension)) {
            return;
        }

        if (client.level.dimension().equals(subscribedDimension)
                && cachedMinX == subscribedMinX
                && cachedMaxX == subscribedMaxX
                && cachedMinY == subscribedMinY
                && cachedMaxY == subscribedMaxY
                && cachedMinZ == subscribedMinZ
                && cachedMaxZ == subscribedMaxZ) {
            return;
        }

        subscribedMinX = cachedMinX;
        subscribedMaxX = cachedMaxX;
        subscribedMinY = cachedMinY;
        subscribedMaxY = cachedMaxY;
        subscribedMinZ = cachedMinZ;
        subscribedMaxZ = cachedMaxZ;
        subscribedDimension = cachedDimension;
        Services.PLATFORM.sendToServer(new ScenarioMapSubscriptionPayload(cachedMinX, cachedMaxX, cachedMinY, cachedMaxY, cachedMinZ, cachedMaxZ, true));
    }

    private static void clear() {
        staticLines.clear();
        staticMarkers.clear();
        staticLabels.clear();
        dynamicLines.clear();
        dynamicMarkers.clear();
        trainVisuals.clear();
        cachedMinX = 0;
        cachedMaxX = 0;
        cachedMinY = 0;
        cachedMaxY = 0;
        cachedMinZ = 0;
        cachedMaxZ = 0;
        cachedDimension = null;
        requestedMinX = 0;
        requestedMaxX = 0;
        requestedMinY = 0;
        requestedMaxY = 0;
        requestedMinZ = 0;
        requestedMaxZ = 0;
        subscribedMinX = 0;
        subscribedMaxX = 0;
        subscribedMinY = 0;
        subscribedMaxY = 0;
        subscribedMinZ = 0;
        subscribedMaxZ = 0;
        subscribedDimension = null;
        waitingForMapData = false;
        draggingMap = false;
        zoomAnchored = false;
    }

    private record TrainVisual(UUID trainId, UUID consistId, boolean locomotive, double length, double displayX, double displayZ, double startX, double startZ, double targetX, double targetZ, double dirX, double dirZ, long lastSyncNanos) {}
}
