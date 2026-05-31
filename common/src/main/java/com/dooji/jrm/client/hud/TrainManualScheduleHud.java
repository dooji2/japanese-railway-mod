package com.dooji.jrm.client.hud;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.scenario.ScenarioTrainDriverRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public final class TrainManualScheduleHud {
    private TrainManualScheduleHud() {
    }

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

        if (!ScenarioTrainDriverRegistry.get(train.level()).state(train.getConsistId()).manualScheduleActive()) {
            return;
        }
    }
}
