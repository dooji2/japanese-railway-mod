package com.dooji.jrm.client;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.train.physics.TrainSuspensionState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public class TrainCameraHandler {
    private static final TrainSuspensionState surge = new TrainSuspensionState();
    private static final TrainSuspensionState headLag = new TrainSuspensionState();
    private static final TrainSuspensionState camPitch = new TrainSuspensionState();

    private static double filteredLongAccel = 0.0;
    private static double lastTrainYaw = 0.0;
    private static boolean wasRiding = false;

    private static final double omegaCamera = 2.0 * Math.PI * 2.5;
    private static final double zetaCamera = 0.8;

    public static void onClientTick(Minecraft client) {
        if (client.player == null) {
            return;
        }

        Entity vehicle = client.player.getVehicle();
        if (!(vehicle instanceof TrainSeatEntity seat)) {
            reset();
            return;
        }

        TrainEntity train = seat.getTrain();
        if (train == null) {
            reset();
            return;
        }

        double deltaTimeSeconds = 0.05;
        double speedKmh = Math.abs(train.getSpeed()) * 72.0;
        double movementBlend = smoothBlend(speedKmh, 1.5, 12.0);

        float longAccel = Mth.clamp(train.getLongAccel(1.0f), -2.4f, 1.8f);
        float jerk = Mth.clamp(train.getLongJerk(1.0f), -3.5f, 3.5f);

        filteredLongAccel = Mth.lerp(0.10, filteredLongAccel, (double) longAccel);
        double targetSurge = (-0.040 * filteredLongAccel - 0.002 * jerk) * movementBlend;
        targetSurge = Mth.clamp(targetSurge, -0.06, 0.06);
        surge.tick(targetSurge, omegaCamera, zetaCamera, deltaTimeSeconds);

        double targetCamPitch = (-filteredLongAccel * 0.0018) * movementBlend;
        camPitch.tick(targetCamPitch, omegaCamera * 0.8, zetaCamera, deltaTimeSeconds);

        double currentYaw = train.getYRot();
        if (wasRiding) {
            double yawVel = Mth.wrapDegrees(currentYaw - lastTrainYaw) / deltaTimeSeconds;
            double targetLag = -yawVel * 0.008 * movementBlend;
            headLag.tick(targetLag, omegaCamera * 0.5, 0.6, deltaTimeSeconds);
        }

        lastTrainYaw = currentYaw;
        wasRiding = true;
    }

    public static Vec3 getCameraOffset(float partialTicks) {
        return new Vec3(0.0, 0.0, Mth.lerp(partialTicks, (float) surge.previousDisplacement(), (float) surge.displacement()));
    }

    public static float getHeadLagYaw(float partialTicks) {
        return Mth.lerp(partialTicks, (float) headLag.previousDisplacement(), (float) headLag.displacement()) * (float) Mth.RAD_TO_DEG;
    }

    public static float getCamPitch(float partialTicks) {
        return Mth.lerp(partialTicks, (float) camPitch.previousDisplacement(), (float) camPitch.displacement()) * (float) Mth.RAD_TO_DEG;
    }

    private static double smoothBlend(double value, double start, double end) {
        double denominator = Math.max(1.0e-6, end - start);
        double normalized = Mth.clamp((value - start) / denominator, 0.0, 1.0);
        return normalized * normalized * (3.0 - 2.0 * normalized);
    }

    private static void reset() {
        surge.reset();
        headLag.reset();
        camPitch.reset();
        filteredLongAccel = 0.0;
        lastTrainYaw = 0.0;
        wasRiding = false;
    }
}
