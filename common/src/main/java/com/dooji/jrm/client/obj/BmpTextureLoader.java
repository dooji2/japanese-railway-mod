package com.dooji.jrm.client.obj;

import com.dooji.jrm.Constants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class BmpTextureLoader {
    private static final ResourceLocation fallbackTexture = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final Map<ResourceLocation, ResourceLocation> cache = new HashMap<>();

    public static void reset() {
        cache.clear();
    }

    public static ResourceLocation loadTexture(ResourceManager resourceManager, ResourceLocation originalTexture) {
        String path = originalTexture.getPath().toLowerCase(Locale.ROOT);
        if (!path.endsWith(".bmp")) {
            return originalTexture;
        }

        return cache.computeIfAbsent(originalTexture, texturePath -> load(resourceManager, texturePath));
    }

    private static ResourceLocation load(ResourceManager resourceManager, ResourceLocation texturePath) {
        Resource resource = resourceManager.getResource(texturePath).orElse(null);
        if (resource == null) {
            return fallbackTexture;
        }

        try (InputStream stream = resource.open()) {
            BufferedImage image = ImageIO.read(stream);
            if (image == null) {
                return fallbackTexture;
            }

            NativeImage nativeImage = new NativeImage(image.getWidth(), image.getHeight(), false);
            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    int argb = image.getRGB(x, y);
                    int red = (argb >> 16) & 0xff;
                    int blue = argb & 0xff;
                    nativeImage.setPixelRGBA(x, y, (argb & 0xFF00FF00) | (blue << 16) | red);
                }
            }

            DynamicTexture dynamicTexture = new DynamicTexture(nativeImage);
            ResourceLocation finalTexture = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "bmp/" + texturePath.getNamespace() + "/" + texturePath.getPath());
            Minecraft.getInstance().getTextureManager().register(finalTexture, dynamicTexture);
            return finalTexture;
        } catch (IOException ignored) {
            return fallbackTexture;
        }
    }
}
