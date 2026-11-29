package com.dooji.jrm.mixin;

import com.dooji.jrm.train.walk.TrainWalkingManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void stopWalkingMovement(MoverType moverType, Vec3 movement, CallbackInfo callbackInfo) {
        if (TrainWalkingManager.isClientWalking() && !((LocalPlayer) (Object) this).isPassenger()) {
            callbackInfo.cancel();
        }
    }

    @ModifyArg(
            method = "sendPosition",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"
            )
    )
    private Packet<?> walkingMovePacket(Packet<?> packet) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (packet instanceof ServerboundMovePlayerPacket movement && movement.hasPosition() && TrainWalkingManager.clientTrain(player) != null && TrainWalkingManager.isClientConfirmed()) {
            return movement.hasRotation()
                    ? new ServerboundMovePlayerPacket.Rot(movement.getYRot(player.getYRot()), movement.getXRot(player.getXRot()), movement.isOnGround())
                    : new ServerboundMovePlayerPacket.StatusOnly(movement.isOnGround());
        }

        return packet;
    }
}
