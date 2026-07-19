package com.dooji.jrm.mixin;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.gui.JRMConfigButton;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class FabricCreativeModeInventoryScreenMixin<T extends AbstractContainerMenu> extends EffectRenderingInventoryScreen<T> {
    @Shadow private static CreativeModeTab selectedTab;
    @Unique private JRMConfigButton configButton;

    public FabricCreativeModeInventoryScreenMixin(T menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void addConfigButton(CallbackInfo callbackInfo) {
        String version = FabricLoader.getInstance().getModContainer(Constants.MOD_ID).orElseThrow().getMetadata().getVersion().getFriendlyString();
        configButton = addRenderableWidget(new JRMConfigButton(this, version, leftPos + 154, topPos + 4));
        configButton.visible = JRMConfigButton.isJRMTab(selectedTab);
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void updateConfigButton(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo callbackInfo) {
        if (configButton != null) {
            configButton.visible = JRMConfigButton.isJRMTab(selectedTab);
        }
    }
}
