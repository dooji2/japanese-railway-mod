package com.dooji.jrm.client.input;

import com.dooji.jrm.client.TrainCameraHandler;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.network.JRMNetworking;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class TrainDriverInput {
    private static final String category = "key.categories.jrm";
    private static KeyMapping throttleUp;
    private static KeyMapping throttleDown;
    private static KeyMapping horn;
    private static KeyMapping reverserForward;
    private static KeyMapping reverserNeutral;
    private static KeyMapping reverserReverse;
    private static KeyMapping doorLeft;
    private static KeyMapping doorRight;
    private static KeyMapping atsAck;
    private static KeyMapping interiorLights;
    private static KeyMapping headTailLights;
    private static KeyMapping pantograph;
    private static KeyMapping takeLead;
    private static KeyMapping cameraLeft;
    private static KeyMapping cameraRight;

    public static void register() {
        throttleUp = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_throttle_up", GLFW.GLFW_KEY_UP, category));
        throttleDown = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_throttle_down", GLFW.GLFW_KEY_DOWN, category));
        horn = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_horn", GLFW.GLFW_KEY_H, category));
        reverserForward = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_reverser_forward", GLFW.GLFW_KEY_U, category));
        reverserNeutral = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_reverser_neutral", GLFW.GLFW_KEY_I, category));
        reverserReverse = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_reverser_reverse", GLFW.GLFW_KEY_O, category));
        doorLeft = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_door_left", GLFW.GLFW_KEY_Z, category));
        doorRight = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_door_right", GLFW.GLFW_KEY_V, category));
        atsAck = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_ats_ack", GLFW.GLFW_KEY_C, category));
        interiorLights = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_interior_lights", GLFW.GLFW_KEY_K, category));
        headTailLights = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_head_tail_lights", GLFW.GLFW_KEY_L, category));
        pantograph = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_pantograph", GLFW.GLFW_KEY_J, category));
        takeLead = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_take_lead", GLFW.GLFW_KEY_G, category));
        cameraLeft = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_camera_left", GLFW.GLFW_KEY_LEFT, category));
        cameraRight = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.jrm.train_camera_right", GLFW.GLFW_KEY_RIGHT, category));
        ClientTickEvents.END_CLIENT_TICK.register(TrainDriverInput::onClientTick);
    }

    private static void onClientTick(Minecraft client) {
        processInput(client);
    }

    private static void processInput(Minecraft client) {
        if (client == null || client.player == null) {
            clearClicks();
            return;
        }

        if (!(client.player.getVehicle() instanceof TrainSeatEntity seat)) {
            clearClicks();
            return;
        }

        if (!seat.getSeatType().isDriver()) {
            clearClicks();
            return;
        }

        if (throttleUp != null && throttleUp.consumeClick()) {
            JRMNetworking.sendThrottleDelta(1);
        }

        if (throttleDown != null && throttleDown.consumeClick()) {
            JRMNetworking.sendThrottleDelta(-1);
        }

        if (horn != null && horn.consumeClick()) {
            JRMNetworking.sendHorn();
        }

        if (reverserForward != null && reverserForward.consumeClick()) {
            JRMNetworking.sendReverser(1);
        }

        if (reverserNeutral != null && reverserNeutral.consumeClick()) {
            JRMNetworking.sendReverser(0);
        }

        if (reverserReverse != null && reverserReverse.consumeClick()) {
            JRMNetworking.sendReverser(-1);
        }

        if (doorLeft != null && doorLeft.consumeClick()) {
            JRMNetworking.sendDoor((byte) 0);
        }

        if (doorRight != null && doorRight.consumeClick()) {
            JRMNetworking.sendDoor((byte) 1);
        }

        if (atsAck != null && atsAck.consumeClick()) {
            JRMNetworking.sendAtsAck();
        }

        if (interiorLights != null && interiorLights.consumeClick()) {
            JRMNetworking.sendInteriorLightsToggle();
        }

        if (headTailLights != null && headTailLights.consumeClick()) {
            JRMNetworking.sendHeadTailLightsToggle();
        }

        if (pantograph != null && pantograph.consumeClick()) {
            JRMNetworking.sendPantographToggle();
        }

        if (takeLead != null && takeLead.consumeClick()) {
            JRMNetworking.sendTakeLead();
        }

        if (cameraLeft != null && cameraLeft.consumeClick()) {
            TrainCameraHandler.previousCamera();
        }

        if (cameraRight != null && cameraRight.consumeClick()) {
            TrainCameraHandler.nextCamera();
        }
    }

    private static void clearClicks() {
        clearClicks(throttleUp);
        clearClicks(throttleDown);
        clearClicks(horn);
        clearClicks(reverserForward);
        clearClicks(reverserNeutral);
        clearClicks(reverserReverse);
        clearClicks(doorLeft);
        clearClicks(doorRight);
        clearClicks(atsAck);
        clearClicks(interiorLights);
        clearClicks(headTailLights);
        clearClicks(pantograph);
        clearClicks(takeLead);
        clearClicks(cameraLeft);
        clearClicks(cameraRight);
    }

    private static void clearClicks(KeyMapping key) {
        if (key == null) {
            return;
        }

        while (key.consumeClick()) {
        }
    }
}
