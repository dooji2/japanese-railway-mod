package com.dooji.jrm.client.hud;

import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.client.script.TrainHudScript;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Locale;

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

        if (!JRMClientConfig.textDrivingHud()) {
            TrainHudScript.render(guiGraphics, train);
            return;
        }

        int notch = train.control().getThrottleNotch();
        int reverser = train.control().getReverser();

        double speedKmh = train.getSpeed() * 72.0;
        double accelKmhPerSec = train.control().getCurrentAccelKmhPerSec();

        int speedLimit = train.ats().getCurrentSpeedLimit();
        int atsState = train.ats().getAtsState();

        double brakePipeKpa = train.brakes().getBrakePipeKpa();
        double brakePipeRefKpa = train.brakes().getBrakePipeRefKpa();
        double brakePipeDropRate = train.brakes().getBrakePipeDropRateKpaPerSec();
        double brakeCylinderKpa = train.brakes().getBrakeCylinderKpa();
        double mainReservoirKpa = train.brakes().getMainReservoirKpa();
        double lineCurrentA = train.control().getLineCurrentA();

        String brakeCylinderModeName = train.brakes().getBrakeCylinderMode().name();

        String speedText = String.format(Locale.ROOT, "Speed: %.1f km/h", speedKmh);
        String throttleText = "Throttle: " + (notch > 0 ? "+" : "") + notch;
        String reverserText = "Reverser: " + (reverser > 0 ? "F" : (reverser < 0 ? "R" : "N"));
        String accelText = String.format(Locale.ROOT, "Accel: %.2f km/h/s", accelKmhPerSec);
        String limitText = speedLimit <= 0 ? "Limit: Unlimited" : "Limit: " + speedLimit + " km/h";
        String atsText = switch (atsState) {
            case TrainEntity.atsStateWarning -> "ATS: WARN";
            case TrainEntity.atsStateEmergency -> "ATS: EMG";
            case TrainEntity.atsStatePWarning -> "ATS-P: WARN";
            case TrainEntity.atsStatePService -> "ATS-P: SRV";
            case TrainEntity.atsStatePEmergency -> "ATS-P: EMG";
            case TrainEntity.atsStateSAcknowledged -> "ATS-S: ACK";
            default -> "ATS: OK";
        };
        String bpText = String.format(Locale.ROOT, "BP: %.1f kPa (ref %.1f)", brakePipeKpa, brakePipeRefKpa);
        String bpRateText = String.format(Locale.ROOT, "BP drop: %.1f kPa/s", brakePipeDropRate);
        String bcText = String.format(Locale.ROOT, "BC: %.1f kPa (%s)", brakeCylinderKpa, brakeCylinderModeName);
        String mrText = String.format(Locale.ROOT, "MR: %.1f kPa", mainReservoirKpa);
        String lineCurrentText = String.format(Locale.ROOT, "Line I: %.0f A", lineCurrentA);

        int x = 8;
        int y = 8;

        guiGraphics.drawString(client.font, speedText, x, y, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, throttleText, x, y + 10, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, reverserText, x, y + 20, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, accelText, x, y + 30, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, limitText, x, y + 40, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, atsText, x, y + 50, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, bpText, x, y + 60, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, bpRateText, x, y + 70, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, bcText, x, y + 80, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, mrText, x, y + 90, 0xFFFFFF, true);
        guiGraphics.drawString(client.font, lineCurrentText, x, y + 100, 0xFFFFFF, true);
    }
}
