package com.dooji.jrm.client.script;

import com.dooji.jrm.Constants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.awt.AlphaComposite;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.HashMap;
import java.util.Map;

public final class ScriptDrawSurface {
    private static final Map<String, ScriptDrawSurface> surfacesByKey = new HashMap<>();
    private final ResourceLocation textureLocation;
    private BufferedImage image;
    private Graphics2D graphics;
    private ScriptGraphics scriptGraphics;
    private DynamicTexture texture;
    private boolean dirty = true;

    ScriptDrawSurface(ResourceLocation textureLocation, int width, int height) {
        this.textureLocation = textureLocation;
        resize(width, height);
    }

    void close() {
        graphics.dispose();
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(textureLocation);
        }
    }

    static ScriptDrawSurface get(String ownerKey, String material, int width, int height) {
        String key = ownerKey + "|" + material;
        ScriptDrawSurface surface = surfacesByKey.get(key);
        if (surface == null) {
            ResourceLocation textureLocation = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dynamic/script/" + Integer.toHexString(key.hashCode()));
            surface = new ScriptDrawSurface(textureLocation, width, height);
            surfacesByKey.put(key, surface);
            return surface;
        }

        if (surface.image.getWidth() != width || surface.image.getHeight() != height) {
            surface.resize(width, height);
        }

        return surface;
    }

    public BufferedImage image() {
        return image;
    }

    int[] pixels() {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    public ScriptGraphics graphics() {
        return scriptGraphics;
    }

    public Graphics2D rawGraphics() {
        dirty = true;
        return graphics;
    }

    public ResourceLocation texture() {
        return textureLocation;
    }

    public boolean uploaded() {
        return texture != null;
    }

    public void upload() {
        if (!dirty && texture != null) {
            return;
        }

        NativeImage nativeImage = texture != null ? texture.getPixels() : null;
        if (nativeImage == null || nativeImage.getWidth() != image.getWidth() || nativeImage.getHeight() != image.getHeight()) {
            if (texture != null) {
                texture.close();
            }

            nativeImage = new NativeImage(image.getWidth(), image.getHeight(), true);
            texture = new DynamicTexture(nativeImage);
            Minecraft.getInstance().getTextureManager().register(textureLocation, texture);
        }

        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = pixels();
        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                nativeImage.setPixelRGBA(x, y, argbToAbgr(pixels[row + x]));
            }
        }

        texture.upload();
        dirty = false;
    }

    public void clear() {
        Composite composite = graphics.getComposite();
        graphics.setComposite(AlphaComposite.Clear);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        graphics.setComposite(composite);
        dirty = true;
    }

    public void markDirty() {
        dirty = true;
    }

    private void resize(int width, int height) {
        int safeWidth = Math.max(1, width);
        int safeHeight = Math.max(1, height);
        if (graphics != null) {
            graphics.dispose();
        }

        image = new BufferedImage(safeWidth, safeHeight, BufferedImage.TYPE_INT_ARGB);
        graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        if (scriptGraphics == null) {
            scriptGraphics = new ScriptGraphics(graphics, this);
        } else {
            scriptGraphics.setGraphics(graphics);
        }

        dirty = true;
    }

    private static int argbToAbgr(int argb) {
        return (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16);
    }
}
