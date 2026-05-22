package com.dooji.jrm.client.render;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.obj.ObjModel;
import com.dooji.jrm.client.obj.ObjTransform;
import com.dooji.jrm.obj.ObjModelBlockEntity;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Map;

public final class RailwayPidsRenderHelper {
    private static final ResourceLocation fontLocation = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "fonts/jnrfont_n.ttf");
    private static final String[] groupNames = {"destination", "hour", "minute_1", "minute_2", "number", "platform", "service_type"};
    private static final double overlayInsetRatio = 0.04;
    private static final int textForegroundColor = 0xFFFFFFFF;
    private static final double lowerPanelRotationDeg = -1.91312;
    private static final Map<String, ResourceLocation> textTexturesByKey = new HashMap<>();
    private static final Map<String, DynamicTexture> dynamicTexturesByKey = new HashMap<>();
    private static Font cachedFont;
    private static boolean missingFontLogged;

    private RailwayPidsRenderHelper() {
    }

    public static boolean appliesTo(ObjModelBlockEntity blockEntity) {
        return blockEntity != null && blockEntity.isRailwayPids();
    }

    public static void render(ObjModel model, ObjModelBlockEntity blockEntity, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!appliesTo(blockEntity) || blockEntity.getLevel() == null) {
            return;
        }

        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            ObjModelBlockEntity.RailwayPidsRowDisplay rowDisplay = rowIndex == 0 ? blockEntity.railwayPidsFirstRow() : blockEntity.railwayPidsSecondRow();
            for (String groupName : groupNames) {
                ResourceLocation currentTexture = panelTexture(rowDisplay, groupName);
                String p1 = partName(groupName, 1, rowIndex);
                String p2 = partName(groupName, 2, rowIndex);
                renderPanelHalf(model, poseStack, buffer, packedLight, packedOverlay, staticPanelTransform(model, p1), p1, currentTexture, 0.0f, 0.5f);
                renderPanelHalf(model, poseStack, buffer, packedLight, packedOverlay, staticPanelTransform(model, p2), p2, currentTexture, 0.5f, 1.0f);
            }
        }
    }

    private static void renderPanelHalf(ObjModel model, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay, ObjTransform transform, String boundsPartName, ResourceLocation texture, float minV, float maxV) {
        if (texture == null) {
            return;
        }

        ObjModel.Bounds bounds = model.partBounds().get(boundsPartName);
        if (bounds == null) {
            return;
        }

        float insetX = (float) (bounds.sizeX() * overlayInsetRatio);
        float insetY = (float) (bounds.sizeY() * overlayInsetRatio);
        float minX = (float) bounds.minX() + insetX;
        float maxX = (float) bounds.maxX() - insetX;
        float minY = (float) bounds.minY() + insetY;
        float maxY = (float) bounds.maxY() - insetY;
        float frontZ = (float) bounds.maxZ() + 0.001f;
        float backZ = (float) bounds.minZ() - 0.001f;

        poseStack.pushPose();
        applyTransform(poseStack, transform);
        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
        consumer.addVertex(matrix, minX, minY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, maxV).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, minY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, maxV).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, maxY, frontZ).setColor(255, 255, 255, 255).setUv(1.0f, minV).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, minX, maxY, frontZ).setColor(255, 255, 255, 255).setUv(0.0f, minV).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, 1.0f);
        consumer.addVertex(matrix, maxX, minY, backZ).setColor(255, 255, 255, 255).setUv(0.0f, maxV).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, -1.0f);
        consumer.addVertex(matrix, minX, minY, backZ).setColor(255, 255, 255, 255).setUv(1.0f, maxV).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, -1.0f);
        consumer.addVertex(matrix, minX, maxY, backZ).setColor(255, 255, 255, 255).setUv(1.0f, minV).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, -1.0f);
        consumer.addVertex(matrix, maxX, maxY, backZ).setColor(255, 255, 255, 255).setUv(0.0f, minV).setOverlay(packedOverlay).setLight(packedLight).setNormal(0.0f, 0.0f, -1.0f);
        poseStack.popPose();
    }

    private static void applyTransform(PoseStack poseStack, ObjTransform transform) {
        if (transform == null) {
            return;
        }

        Vec3 pivot = transform.pivot();
        if (transform.hasRotation()) {
            poseStack.translate(pivot.x, pivot.y, pivot.z);
            if (transform.hasAxisRotation()) {
                Vec3 axis = transform.axis();
                poseStack.mulPose(new Quaternionf().rotationAxis((float) (transform.axisRotationDeg() * Math.PI / 180.0), (float) axis.x, (float) axis.y, (float) axis.z));
            } else {
                Vec3 rotation = transform.rotationDeg();
                poseStack.mulPose(Axis.XP.rotationDegrees((float) rotation.x));
                poseStack.mulPose(Axis.YP.rotationDegrees((float) rotation.y));
                poseStack.mulPose(Axis.ZP.rotationDegrees((float) rotation.z));
            }
            poseStack.translate(-pivot.x, -pivot.y, -pivot.z);
        }

        Vec3 offset = transform.offset();
        if (offset.x != 0.0 || offset.y != 0.0 || offset.z != 0.0) {
            poseStack.translate(offset.x, offset.y, offset.z);
        }
    }

    private static ResourceLocation panelTexture(ObjModelBlockEntity.RailwayPidsRowDisplay rowDisplay, String groupName) {
        if (rowDisplay == null) {
            return textTexture("", 0x00000000, textForegroundColor, false, 0.9, 0.68, 512, 256);
        }

        if ("destination".equals(groupName)) {
            return textTexture(rowDisplay.destinationName(), 0x00000000, textForegroundColor, false, 0.9, 0.68, 512, 256);
        }

        if ("hour".equals(groupName) || "minute_1".equals(groupName) || "minute_2".equals(groupName)) {
            String[] localTime = localTimeText(rowDisplay);
            if ("hour".equals(groupName)) {
                String hourText = localTime[0].isEmpty() ? "" : localTime[0] + ":";
                return textTexture(hourText, 0x00000000, textForegroundColor, false, 0.98, 0.98, 512, 256);
            }

            if ("minute_1".equals(groupName)) {
                return textTexture(localTime[1].substring(0, 1), 0x00000000, textForegroundColor, false, 0.98, 0.98, 256, 256, 1.18);
            }

            return textTexture(localTime[1].substring(1), 0x00000000, textForegroundColor, false, 0.98, 0.98, 256, 256, 1.18);
        }

        if ("number".equals(groupName)) {
            return textTexture(rowDisplay.numberText(), 0x00000000, textForegroundColor, false, 0.98, 0.98, 512, 256);
        }

        if ("platform".equals(groupName)) {
            return textTexture(rowDisplay.platformText(), 0x00000000, textForegroundColor, false, 0.98, 0.98, 512, 256, 1.55);
        }

        if ("service_type".equals(groupName)) {
            if (rowDisplay.serviceType().isEmpty() && rowDisplay.serviceName().isEmpty()) {
                return null;
            }

            return serviceTexture(rowDisplay);
        }

        return textTexture("", 0x00000000, textForegroundColor, false, 0.9, 0.68, 512, 256);
    }

    public static ResourceLocation textTexture(String text, int backgroundColor, int foregroundColor, boolean uppercase, double widthFill, double heightFill, int textureWidth, int textureHeight) {
        return textTexture(text, backgroundColor, foregroundColor, uppercase, widthFill, heightFill, textureWidth, textureHeight, 1.0);
    }

    private static ResourceLocation textTexture(String text, int backgroundColor, int foregroundColor, boolean uppercase, double widthFill, double heightFill, int textureWidth, int textureHeight, double textScaleX) {
        String normalizedText = text == null ? "" : text.trim();
        String renderedText = uppercase ? normalizedText.toUpperCase() : normalizedText;
        String cacheKey = renderedText + "|" + Integer.toHexString(backgroundColor) + "|" + Integer.toHexString(foregroundColor) + "|" + uppercase + "|" + widthFill + "|" + heightFill + "|" + textureWidth + "|" + textureHeight + "|" + textScaleX;
        ResourceLocation existing = textTexturesByKey.get(cacheKey);
        if (existing != null) {
            return existing;
        }

        BufferedImage image = new BufferedImage(textureWidth, textureHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_GASP);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        graphics.setBackground(new Color(backgroundColor, true));
        graphics.clearRect(0, 0, image.getWidth(), image.getHeight());
        if (!renderedText.isEmpty()) {
            Font font = fittedFont(graphics, renderedText, (int) (image.getWidth() / textScaleX), image.getHeight(), widthFill, heightFill);
            graphics.setFont(font);
            graphics.setColor(new Color(foregroundColor, true));
            FontRenderContext fontRenderContext = graphics.getFontRenderContext();
            Rectangle2D bounds = font.getStringBounds(renderedText, fontRenderContext);
            int drawX = (int) Math.round((image.getWidth() / textScaleX - bounds.getWidth()) * 0.5 - bounds.getX());
            int drawY = (int) Math.round((image.getHeight() - bounds.getHeight()) * 0.5 - bounds.getY());
            graphics.scale(textScaleX, 1.0);
            graphics.drawString(renderedText, drawX, drawY);
        }
        
        graphics.dispose();
        return registerDynamicTexture(cacheKey, image);
    }

    private static ResourceLocation serviceTexture(ObjModelBlockEntity.RailwayPidsRowDisplay rowDisplay) {
        String serviceType = rowDisplay.serviceType();
        String serviceName = rowDisplay.serviceName();
        int backgroundColor = 0xFF000000 | rowDisplay.serviceBackgroundColor();
        int foregroundColor = 0xFF000000 | rowDisplay.serviceTextColor();
        String cacheKey = "service|" + serviceType + "|" + serviceName + "|" + Integer.toHexString(backgroundColor) + "|" + Integer.toHexString(foregroundColor);
        ResourceLocation existing = textTexturesByKey.get(cacheKey);
        if (existing != null) {
            return existing;
        }

        BufferedImage image = new BufferedImage(512, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_GASP);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        graphics.setColor(new Color(backgroundColor, true));
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        graphics.setColor(new Color(foregroundColor, true));
        if (serviceName.isEmpty()) {
            Font font = fittedFont(graphics, serviceType, image.getWidth(), image.getHeight(), 0.9, 0.68);
            graphics.setFont(font);
            FontRenderContext fontRenderContext = graphics.getFontRenderContext();
            Rectangle2D bounds = font.getStringBounds(serviceType, fontRenderContext);
            int drawX = (int) Math.round((image.getWidth() - bounds.getWidth()) * 0.5 - bounds.getX());
            int drawY = (int) Math.round((image.getHeight() - bounds.getHeight()) * 0.5 - bounds.getY());
            graphics.drawString(serviceType, drawX, drawY);
        } else {
            Font serviceTypeFont = fittedFont(graphics, serviceType, image.getWidth() / 2, image.getHeight() / 4, 0.9, 0.68).deriveFont(Font.BOLD);
            graphics.setFont(serviceTypeFont);
            graphics.drawString(serviceType, 28, 58);

            Font serviceNameFont = fittedFont(graphics, serviceName, image.getWidth() - 56, image.getHeight() - 84, 0.9, 0.68);
            graphics.setFont(serviceNameFont);
            FontRenderContext fontRenderContext = graphics.getFontRenderContext();
            Rectangle2D bounds = serviceNameFont.getStringBounds(serviceName, fontRenderContext);
            int drawX = 28;
            int drawY = (int) Math.round((image.getHeight() - bounds.getHeight()) * 0.5 - bounds.getY() + 20);
            graphics.drawString(serviceName, drawX, drawY);
        }

        graphics.dispose();
        return registerDynamicTexture(cacheKey, image);
    }

    private static ResourceLocation registerDynamicTexture(String cacheKey, BufferedImage image) {
        NativeImage nativeImage = new NativeImage(image.getWidth(), image.getHeight(), true);
        for (int pixelY = 0; pixelY < image.getHeight(); pixelY++) {
            for (int pixelX = 0; pixelX < image.getWidth(); pixelX++) {
                nativeImage.setPixelRGBA(pixelX, pixelY, argbToAbgr(image.getRGB(pixelX, pixelY)));
            }
        }

        ResourceLocation textureLocation = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dynamic/railway_pids/" + Integer.toHexString(cacheKey.hashCode()));
        DynamicTexture texture = new DynamicTexture(nativeImage);
        Minecraft.getInstance().getTextureManager().register(textureLocation, texture);
        textTexturesByKey.put(cacheKey, textureLocation);
        dynamicTexturesByKey.put(cacheKey, texture);
        return textureLocation;
    }

    public static void onResourcesReloaded() {
        cachedFont = null;
        missingFontLogged = false;
        textTexturesByKey.clear();
        for (DynamicTexture texture : dynamicTexturesByKey.values()) {
            texture.close();
        }

        dynamicTexturesByKey.clear();
    }

    private static int argbToAbgr(int argb) {
        return (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16);
    }

    private static ObjTransform staticPanelTransform(ObjModel model, String partName) {
        if (!partName.contains("_2")) {
            return null;
        }

        ObjModel.Bounds bounds = model.partBounds().get(partName);
        if (bounds == null) {
            return null;
        }

        Vec3 pivot = new Vec3((bounds.minX() + bounds.maxX()) * 0.5, (bounds.minY() + bounds.maxY()) * 0.5, (bounds.minZ() + bounds.maxZ()) * 0.5);
        return new ObjTransform(Vec3.ZERO, new Vec3(lowerPanelRotationDeg, 0.0, 0.0), pivot);
    }

    private static Font fittedFont(Graphics2D graphics, String text, int width, int height, double widthFill, double heightFill) {
        Font baseFont = railwayPidsFont();
        float fontSize = Math.max(12.0f, (float) (height * heightFill));
        Font fittedFont = baseFont.deriveFont(Font.BOLD, fontSize);
        FontRenderContext fontRenderContext = graphics.getFontRenderContext();
        Rectangle2D bounds = fittedFont.getStringBounds(text, fontRenderContext);
        if (bounds.getWidth() <= 1.0) {
            return fittedFont;
        }

        double targetWidth = width * widthFill;
        double widthScale = targetWidth / bounds.getWidth();
        if (widthScale >= 1.0) {
            return fittedFont;
        }

        float scaledFontSize = (float) Math.max(8.0, fontSize * widthScale);
        return baseFont.deriveFont(Font.BOLD, scaledFontSize);
    }

    private static Font railwayPidsFont() {
        if (cachedFont != null) {
            return cachedFont;
        }

        ResourceManager resourceManager = Minecraft.getInstance().getResourceManager();
        try {
            Resource resource = resourceManager.getResourceOrThrow(fontLocation);
            try (InputStream inputStream = resource.open()) {
                cachedFont = Font.createFont(Font.TRUETYPE_FONT, inputStream);
                return cachedFont;
            }
        } catch (IOException | FontFormatException exception) {
            if (!missingFontLogged) {
                Constants.LOGGER.warn("Railway PIDS font {} missing or invalid, falling back to SansSerif", fontLocation, exception);
                missingFontLogged = true;
            }

            cachedFont = new Font("SansSerif", Font.BOLD, 32);
            return cachedFont;
        }
    }

    private static String[] localTimeText(ObjModelBlockEntity.RailwayPidsRowDisplay rowDisplay) {
        if (rowDisplay != null && !rowDisplay.hourText().isEmpty() && !rowDisplay.minuteTensText().isEmpty() && !rowDisplay.minuteOnesText().isEmpty()) {
            return new String[]{rowDisplay.hourText(), rowDisplay.minuteTensText() + rowDisplay.minuteOnesText()};
        }

        if (rowDisplay != null && rowDisplay.scheduledArrivalTimeMillis() >= 0L) {
            ZonedDateTime localArrivalTime = Instant.ofEpochMilli(rowDisplay.scheduledArrivalTimeMillis()).atZone(ZoneId.systemDefault());
            String hourText = String.format("%02d", localArrivalTime.getHour());
            String minuteText = String.format("%02d", localArrivalTime.getMinute());
            return new String[]{hourText, minuteText};
        }

        if (rowDisplay == null || rowDisplay.estimatedArrivalTicks() < 0L) {
            return new String[]{"", "  "};
        }

        long etaMillis = rowDisplay.estimatedArrivalTicks() * 50L;
        long roundedEtaMillis = ((etaMillis + 59999L) / 60000L) * 60000L;
        ZonedDateTime localArrivalTime = Instant.ofEpochMilli(System.currentTimeMillis() + roundedEtaMillis).atZone(ZoneId.systemDefault());
        String hourText = String.format("%02d", localArrivalTime.getHour());
        String minuteText = String.format("%02d", localArrivalTime.getMinute());
        return new String[]{hourText, minuteText};
    }

    private static String partName(String groupName, int flapIndex, int rowIndex) {
        return groupName + "_" + flapIndex + (rowIndex == 0 ? "" : ".001");
    }
}
