package com.dooji.jrm.mixin;

import com.dooji.jrm.scenario.ScenarioWorldMetadata;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Supplier;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin {
    @Shadow
    @Final
    private static Component SHARE_TO_LAN;

    @Inject(method = "openScreenButton", at = @At("RETURN"))
    private void disableLan(Component message, Supplier<Screen> screenSupplier, CallbackInfoReturnable<Button> cir) {
        if (message != SHARE_TO_LAN || !ScenarioWorldMetadata.isScenarioWorld(Minecraft.getInstance().getSingleplayerServer())) {
            return;
        }

        Button button = cir.getReturnValue();
        button.active = false;
        button.setTooltip(Tooltip.create(Component.translatable("message.jrm.scenario.lan_disabled")));
    }
}
