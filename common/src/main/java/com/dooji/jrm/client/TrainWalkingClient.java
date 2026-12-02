package com.dooji.jrm.client;

import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.network.TrainWalkingEnterPayload;
import com.dooji.jrm.network.TrainWalkingInputPayload;
import com.dooji.jrm.platform.Services;
import com.dooji.jrm.train.TrainBodyPose;
import com.dooji.jrm.train.walk.TrainCollisionResolver;
import com.dooji.jrm.train.walk.TrainWalkingController;
import com.dooji.jrm.train.walk.TrainWalkingManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class TrainWalkingClient {
    private TrainWalkingClient() {
    }

    public static void onClientTick(Minecraft client) {
        if (client.level == null || client.player == null) {
            TrainWalkingManager.resetClient();
            return;
        }

        if (client.isPaused()) {
            return;
        }

        LocalPlayer player = client.player;
        boolean shiftKeyDown = client.options.keyShift.isDown();
        TrainEntity train = TrainWalkingManager.clientTrain(player);
        if (train == null) {
            if (TrainWalkingManager.isClientWalking() && !player.isSpectator() && TrainWalkingManager.tickClientWalking()) {
                return;
            }

            TrainWalkingManager.clearClientState();
            if (!shiftKeyDown) {
                findTrain(player);
            }
            return;
        }

        if (player.isSpectator() || !TrainWalkingManager.tickClientWalking()) {
            TrainWalkingManager.clearClientState();
            return;
        }

        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(train, 1.0f);
        boolean confirmed = TrainWalkingManager.isClientConfirmed();
        boolean passenger = player.isPassenger();
        boolean canMove = confirmed && !passenger && !train.level().tickRateManager().isEntityFrozen(train);
        Vec3 movement = canMove
                ? TrainWalkingController.inputMovement(player.getYRot(), player.xxa, player.zza, pose)
                : Vec3.ZERO;
        float localX = (float) movement.x;
        float localZ = (float) movement.z;
        TrainCollisionResolver.LocalBody body = confirmed
                ? TrainWalkingManager.predictClientBody(train, canMove && !shiftKeyDown, new Vec3(localX, 0.0, localZ))
                : TrainWalkingManager.clientBody();
        if (passenger) {
            TrainWalkingManager.clientBodyYawDelta(pose.bodyYawDegrees());
            return;
        }

        place(player, pose, body);
        if (confirmed) {
            Services.PLATFORM.sendToServer(new TrainWalkingInputPayload(train.getId(), localX, localZ, shiftKeyDown));
        }
    }

    private static void findTrain(LocalPlayer player) {
        if (player.isPassenger() || player.isSpectator() || !TrainWalkingManager.tickClientEnterCooldown()) {
            return;
        }

        TrainEntity nearestTrain = null;
        TrainCollisionResolver.LocalBody nearestBody = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (Entity entity : player.clientLevel.entitiesForRendering()) {
            if (!(entity instanceof TrainEntity train)) {
                continue;
            }

            TrainCollisionResolver.LocalBody body = train.walking().findEntryBody(player);
            if (body == null) {
                continue;
            }

            double distance = player.distanceToSqr(train);
            if (distance < nearestDistance) {
                nearestTrain = train;
                nearestBody = body;
                nearestDistance = distance;
            }
        }

        if (nearestTrain == null) {
            return;
        }

        TrainWalkingManager.beginClientWalking(nearestTrain, nearestBody);
        TrainBodyPose pose = TrainBodyPose.ofBogieEntityIds(nearestTrain, 1.0f);
        place(player, pose, nearestBody);
        Vec3 feetPos = nearestBody.feetPos();
        Services.PLATFORM.sendToServer(new TrainWalkingEnterPayload(nearestTrain.getId(), feetPos.x, feetPos.y, feetPos.z, player.xxa, player.zza));
    }

    private static void place(LocalPlayer player, TrainBodyPose pose, TrainCollisionResolver.LocalBody body) {
        Vec3 worldFeet = pose.localToWorld(body.feetPos());
        player.setPos(worldFeet.x, worldFeet.y, worldFeet.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0f;

        float yawDelta = TrainWalkingManager.clientBodyYawDelta(pose.bodyYawDegrees());
        if (Math.abs(yawDelta) > 1.0e-5F) {
            player.setYRot(player.getYRot() + yawDelta);
            player.setYHeadRot(player.getYHeadRot() + yawDelta);
            player.setYBodyRot(player.yBodyRot + yawDelta);
        }
    }
}
