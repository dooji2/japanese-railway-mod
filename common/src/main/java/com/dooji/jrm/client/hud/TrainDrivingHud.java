package com.dooji.jrm.client.hud;

import com.dooji.jrm.client.script.TrainHudScript;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public class TrainDrivingHud {
    public static void render(GuiGraphics guiGraphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.options.hideGui) {
            return;
        }

        if (!(client.player.getVehicle() instanceof TrainSeatEntity seat)) {
            return;
        }

        if (!seat.getSeatType().isDriver()) {
            return;
        }

        TrainEntity train = seat.getTrain();
        if (train == null) {
            return;
        }

        TrainHudScript.render(guiGraphics, train);
    }
}
