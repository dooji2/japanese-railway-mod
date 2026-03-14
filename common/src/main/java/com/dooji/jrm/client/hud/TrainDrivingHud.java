package com.dooji.jrm.client.hud;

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

        TrainEntity train = seat.getTrain();
        if (train == null) {
            return;
        }

        int notch = train.getThrottleNotch();
        int reverser = train.getReverser();

        double speedKmh = train.getSpeed() * 72.0;
        double accelKmhPerSec = train.getCurrentAccelKmhPerSec();

        int speedLimit = train.getCurrentSpeedLimit();
        int atsState = train.getAtsState();

        double brakePipeKpa = train.getBrakePipeKpa();
        double brakePipeRefKpa = train.getBrakePipeRefKpa();
        double brakePipeDropRate = train.getBrakePipeDropRateKpaPerSec();
        double brakeCylinderKpa = train.getBrakeCylinderKpa();
        double mainReservoirKpa = train.getMainReservoirKpa();
        double lineCurrentA = train.getLineCurrentA();

        String brakeCylinderModeName = train.getBrakeCylinderMode().name();

        String speedText = String.format(Locale.ROOT, "Speed: %.1f km/h", speedKmh);
        String throttleText = "Throttle: " + (notch > 0 ? "+" : "") + notch;
        String reverserText = "Reverser: " + (reverser > 0 ? "F" : (reverser < 0 ? "R" : "D"));
        String accelText = String.format(Locale.ROOT, "Accel: %.2f km/h/s", accelKmhPerSec);
        String limitText = speedLimit <= 0 ? "Limit: Unlimited" : "Limit: " + speedLimit + " km/h";
        String atsText = switch (atsState) {
            case 1 -> "ATS: WARN";
            case 2 -> "ATS: EMG";
            case 3 -> "ATS-P: WARN";
            case 4 -> "ATS-P: SRV";
            case 5 -> "ATS-P: EMG";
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
