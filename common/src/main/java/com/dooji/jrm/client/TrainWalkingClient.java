package com.dooji.jrm.client;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.walk.TrainWalkingManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

public final class TrainWalkingClient {
    private TrainWalkingClient() {
    }

    public static void onClientTick(Minecraft client) {
        if (client.level == null) {
            TrainWalkingManager.clearClientState();
            return;
        }

        LocalPlayer player = client.player;
        if (player == null || !(player.getVehicle() instanceof TrainEntity train)) {
            TrainWalkingManager.clearClientState(player);
            return;
        }

        if (TrainWalkingManager.clientLocalBody(player) == null) {
            TrainWalkingManager.clearClientState(player);
            return;
        }

        Vec3 localDelta = inputLocalDelta(player, TrainBodyPose.ofBogieEntityIds(train, 1.0f));
        if (localDelta.lengthSqr() > 1.0e-12) {
            TrainWalkingManager.predictClient(player, train, localDelta);
        }
    }

    private static Vec3 inputLocalDelta(LocalPlayer player, TrainBodyPose pose) {
        double strafe = player.xxa;
        double forward = player.zza;
        if (Math.abs(strafe) < 1.0e-4 && Math.abs(forward) < 1.0e-4) {
            return Vec3.ZERO;
        }

        double yaw = player.getYRot() * Math.PI / 180.0;
        Vec3 forwardWorld = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 rightWorld = new Vec3(Math.cos(yaw), 0.0, Math.sin(yaw));
        Vec3 worldDelta = forwardWorld.scale(forward).add(rightWorld.scale(strafe)).scale(0.18);
        if (worldDelta.length() > 1.2) {
            worldDelta = worldDelta.normalize().scale(1.2);
        }

        Vec3 localDelta = pose.worldDirectionToLocal(worldDelta);
        Vec3 horizontalLocalDelta = new Vec3(localDelta.x, 0.0, localDelta.z);
        double targetLength = worldDelta.horizontalDistance();
        double localLength = horizontalLocalDelta.length();
        if (targetLength > 1.0e-8 && localLength > 1.0e-8) {
            horizontalLocalDelta = horizontalLocalDelta.scale(targetLength / localLength);
        }

        return horizontalLocalDelta;
    }
}
