package com.dooji.jrm.client;

import com.dooji.jrm.client.config.JRMClientConfig;
import com.dooji.jrm.entity.TrainBogieEntity;
import com.dooji.jrm.entity.TrainEntity;
import com.dooji.jrm.entity.TrainSeatEntity;
import com.dooji.jrm.train.TrainCabCamera;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.physics.TrainSuspensionState;
import com.dooji.jrm.util.JRMMath;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class TrainCameraHandler {
    private static final TrainSuspensionState surge = new TrainSuspensionState();
    private static final TrainSuspensionState headLag = new TrainSuspensionState();
    private static final TrainSuspensionState camPitch = new TrainSuspensionState();

    private static double filteredLongAccel = 0.0;
    private static double lastTrainYaw = 0.0;
    private static boolean wasRiding = false;
    private static int cameraIndex = 0;
    private static int lastTrainId = -1;
    private static Vec3 currentPosition;
    private static float currentYaw;
    private static float currentPitch;
    private static float currentFov;
    private static Float targetFov;
    private static boolean cameraChanged = false;
    private static double cameraChangeStart = -1.0;
    private static double cameraChangeDuration = 0.0;
    private static int previousCameraIndex = 0;
    private static float previousYawOffset = 0.0f;
    private static float previousPitchOffset = 0.0f;
    private static float yawOffset = 0.0f;
    private static float pitchOffset = 0.0f;
    private static double lastMouseX;
    private static double lastMouseY;
    private static boolean cameraDrag;
    private static double dragStartX;
    private static double dragStartY;
    private static double dragX;
    private static double dragY;
    private static boolean cursorHidden;

    private static final String driverCameraId = "driver";
    private static final double omegaCamera = 2.0 * Math.PI * 2.5;
    private static final double zetaCamera = 0.8;
    private static final TrainCabCamera defaultDriverCamera = new TrainCabCamera(driverCameraId, "Driver", Vec3.ZERO, false, 0.0, 0.0, 80.0, 45.0, 50.0, 80.0);

    private TrainCameraHandler() {
    }

    public static void onClientTick(Minecraft client) {
        TrainSeatEntity seat = activeDriverSeat(client);
        if (seat == null) {
            if (hasCameraState()) {
                reset();
            }

            return;
        }

        TrainEntity train = seat.getTrain();
        if (lastTrainId != train.getId()) {
            cameraIndex = 0;
            lastTrainId = train.getId();
            currentPosition = null;
            cameraChanged = false;
            cameraChangeStart = -1.0;
            cameraChangeDuration = 0.0;
            previousCameraIndex = 0;
            previousYawOffset = 0.0f;
            previousPitchOffset = 0.0f;
            yawOffset = 0.0f;
            pitchOffset = 0.0f;
            lastMouseX = client.mouseHandler.xpos();
            lastMouseY = client.mouseHandler.ypos();
            restoreDragCursor(client);
            cameraDrag = false;
            dragStartX = 0.0;
            dragStartY = 0.0;
            dragX = 0.0;
            dragY = 0.0;
        }

        updateMouse(client);
        clampDriverRotation(client, seat, train);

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

        double trainYaw = train.getYRot();
        if (wasRiding) {
            double yawVel = Mth.wrapDegrees(trainYaw - lastTrainYaw) / deltaTimeSeconds;
            double targetLag = -yawVel * 0.008 * movementBlend;
            headLag.tick(targetLag, omegaCamera * 0.5, 0.6, deltaTimeSeconds);
        }

        lastTrainYaw = trainYaw;
        wasRiding = true;
    }

    public static void nextCamera() {
        cycleCamera(1);
    }

    public static void previousCamera() {
        cycleCamera(-1);
    }

    public static void onCameraTypeChanged() {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null
                && client.player.getVehicle() instanceof TrainSeatEntity seat
                && seat.getSeatType().isDriver()
                && hasCameraState()) {
            reset();
        }
    }

    public static boolean cursorMode() {
        Minecraft client = Minecraft.getInstance();
        if (client.screen != null) {
            return false;
        }

        TrainSeatEntity seat = activeDriverSeat(client);
        if (seat == null) {
            return false;
        }

        TrainEntity train = seat.getTrain();
        int index = train == null ? 0 : activeCameraIndex(train);
        TrainCabCamera camera = train == null ? null : cameraAt(train, index);
        return camera != null && (index != 0 || hasDriverCamera(train));
    }

    public static void onMouseMove(double mouseX, double mouseY) {
        if (!cursorMode()) {
            restoreDragCursor(Minecraft.getInstance());
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            cameraDrag = false;
            showCursor(Minecraft.getInstance());
            return;
        }

        if (!cameraDrag) {
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            return;
        }

        double dx = mouseX - lastMouseX;
        double dy = mouseY - lastMouseY;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (dx == 0.0 && dy == 0.0) {
            return;
        }

        dragX += dx;
        dragY += dy;
    }

    public static void handleMouseMovement() {
        if (!cameraDrag || !cursorMode()) {
            dragX = 0.0;
            dragY = 0.0;
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (!(client.player.getVehicle() instanceof TrainSeatEntity seat)) {
            dragX = 0.0;
            dragY = 0.0;
            return;
        }

        TrainEntity train = seat.getTrain();
        TrainCabCamera camera = train == null ? null : activeCamera(train);
        if (camera == null) {
            dragX = 0.0;
            dragY = 0.0;
            return;
        }

        double dx = dragX;
        double dy = dragY;
        dragX = 0.0;
        dragY = 0.0;
        if (dx == 0.0 && dy == 0.0) {
            return;
        }

        double sensitivity = client.options.sensitivity().get() * 0.6 + 0.2;
        double multiplier = sensitivity * sensitivity * sensitivity * 8.0;
        yawOffset = Mth.clamp(yawOffset + (float) (dx * multiplier * 0.25), (float) -camera.horizontalFreedom(), (float) camera.horizontalFreedom());
        pitchOffset = Mth.clamp(pitchOffset + (float) (dy * multiplier * 0.25), (float) -camera.verticalFreedom(), (float) camera.verticalFreedom());
    }

    public static boolean onMouseButton(long window, int button, int action) {
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow().getWindow() != window || button != GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            return false;
        }

        if (action == GLFW.GLFW_PRESS && cursorMode()) {
            cameraDrag = true;
            dragStartX = lastMouseX;
            dragStartY = lastMouseY;
            dragX = 0.0;
            dragY = 0.0;
            hideCursor(client);
            return true;
        } else if (action == GLFW.GLFW_RELEASE) {
            restoreDragCursor(client);
            cameraDrag = false;
            dragX = 0.0;
            dragY = 0.0;
            showCursor(client);
            return cursorMode();
        }

        return false;
    }

    public static boolean onMouseScroll(long window, double vertical) {
        Minecraft client = Minecraft.getInstance();
        if (client.getWindow().getWindow() != window || vertical == 0.0 || !cameraDrag || !cursorMode()) {
            return false;
        }

        if (!(client.player.getVehicle() instanceof TrainSeatEntity seat)) {
            return false;
        }

        TrainEntity train = seat.getTrain();
        TrainCabCamera camera = train == null ? null : activeCamera(train);
        if (camera == null) {
            return false;
        }

        float baseFov = targetFov != null ? targetFov : currentFov;
        if (baseFov <= 0.0f) {
            baseFov = (float) Mth.clamp(client.options.fov().get(), camera.minFov(), camera.maxFov());
        }

        targetFov = (float) Mth.clamp(baseFov - vertical * 5.0, camera.minFov(), camera.maxFov());
        return true;
    }

    public static Vec3 cursorRay(Camera camera) {
        if (!cursorMode()) {
            return null;
        }

        Minecraft client = Minecraft.getInstance();
        double width = client.getWindow().getWidth();
        double height = client.getWindow().getHeight();
        if (width <= 0.0 || height <= 0.0) {
            return null;
        }

        double x = client.mouseHandler.xpos() / width * 2.0 - 1.0;
        double y = 1.0 - client.mouseHandler.ypos() / height * 2.0;
        double fov = currentFov > 0.0f ? currentFov : 70.0;
        double tanY = Math.tan(fov * Mth.DEG_TO_RAD * 0.5);
        double tanX = tanY * width / height;

        Vector3f lookVector = camera.getLookVector();
        Vector3f leftVector = camera.getLeftVector();
        Vector3f upVector = camera.getUpVector();
        Vec3 look = new Vec3(lookVector.x(), lookVector.y(), lookVector.z());
        Vec3 left = new Vec3(leftVector.x(), leftVector.y(), leftVector.z());
        Vec3 up = new Vec3(upVector.x(), upVector.y(), upVector.z());
        Vec3 ray = look.add(left.scale(-x * tanX)).add(up.scale(y * tanY));
        return ray.lengthSqr() < 1.0e-9 ? null : ray.normalize();
    }

    public static CameraView cameraView(Camera camera, TrainSeatEntity seat, float partialTicks) {
        Minecraft client = Minecraft.getInstance();
        if (!client.options.getCameraType().isFirstPerson() || client.player == null || client.player.getVehicle() != seat || !seat.getSeatType().isDriver()) {
            return null;
        }

        TrainEntity train = seat.getTrain();
        if (train == null || train.getDefinition().cabCameras().isEmpty()) {
            return null;
        }

        CameraTarget target = target(camera, seat, train, partialTicks, activeCameraIndex(train), yawOffset, pitchOffset);
        if (target == null) {
            return null;
        }

        if (currentPosition == null) {
            currentPosition = target.position;
            currentYaw = target.yaw;
            currentPitch = target.pitch;
            cameraChanged = false;
        } else if (cameraChanged) {
            double cameraTime = train.level() == null ? partialTicks : (double) train.level().getGameTime() + partialTicks;
            CameraTarget previousTarget = target(camera, seat, train, partialTicks, previousCameraIndex, previousYawOffset, previousPitchOffset);
            if (previousTarget == null) {
                previousTarget = new CameraTarget(currentPosition, currentYaw, currentPitch);
            }

            if (cameraChangeStart < 0.0) {
                cameraChangeStart = cameraTime;
                cameraChangeDuration = Mth.clamp(previousTarget.position.distanceTo(target.position) * 4.0, 8.0, 30.0);
            }

            double progress = Mth.clamp((cameraTime - cameraChangeStart) / cameraChangeDuration, 0.0, 1.0);
            progress = smoothBlend(progress, 0.0, 1.0);
            currentPosition = previousTarget.position.lerp(target.position, progress);
            currentYaw = previousTarget.yaw + Mth.wrapDegrees(target.yaw - previousTarget.yaw) * (float) progress;
            currentPitch = Mth.lerp((float) progress, previousTarget.pitch, target.pitch);
            if (progress >= 1.0) {
                currentPosition = target.position;
                currentYaw = target.yaw;
                currentPitch = target.pitch;
                cameraChanged = false;
                cameraChangeStart = -1.0;
                cameraChangeDuration = 0.0;
            }
        } else {
            currentPosition = target.position;
            currentYaw = target.yaw;
            currentPitch = target.pitch;
        }

        return new CameraView(currentPosition, currentYaw, currentPitch);
    }

    public static Double fov(double baseFov) {
        Minecraft client = Minecraft.getInstance();
        TrainSeatEntity seat = activeDriverSeat(client);
        if (seat == null) {
            currentFov = 0.0f;
            return null;
        }

        TrainEntity train = seat.getTrain();
        if (train == null || train.getDefinition().cabCameras().isEmpty()) {
            currentFov = 0.0f;
            targetFov = null;
            return null;
        }

        TrainCabCamera camera = activeCamera(train);
        if (camera == null) {
            return null;
        }

        float fov = targetFov != null ? targetFov : (float) baseFov;
        fov = (float) Mth.clamp(fov, camera.minFov(), camera.maxFov());
        currentFov = currentFov <= 0.0f ? fov : Mth.lerp(0.25f, currentFov, fov);
        return (double) currentFov;
    }

    public static Vec3 getCameraOffset(float partialTicks) {
        if (JRMClientConfig.reduceVisualEffects()) {
            return Vec3.ZERO;
        }

        return new Vec3(0.0, 0.0, Mth.lerp(partialTicks, (float) surge.previousDisplacement(), (float) surge.displacement()));
    }

    public static float getHeadLagYaw(float partialTicks) {
        if (JRMClientConfig.reduceVisualEffects()) {
            return 0.0f;
        }

        return Mth.lerp(partialTicks, (float) headLag.previousDisplacement(), (float) headLag.displacement()) * (float) Mth.RAD_TO_DEG;
    }

    public static float getCamPitch(float partialTicks) {
        if (JRMClientConfig.reduceVisualEffects()) {
            return 0.0f;
        }

        return Mth.lerp(partialTicks, (float) camPitch.previousDisplacement(), (float) camPitch.displacement()) * (float) Mth.RAD_TO_DEG;
    }

    private static double smoothBlend(double value, double start, double end) {
        double denominator = Math.max(1.0e-6, end - start);
        double normalized = Mth.clamp((value - start) / denominator, 0.0, 1.0);
        return normalized * normalized * (3.0 - 2.0 * normalized);
    }

    private static TrainSeatEntity activeDriverSeat(Minecraft client) {
        if (client.player == null || !client.options.getCameraType().isFirstPerson()) {
            return null;
        }

        Entity vehicle = client.player.getVehicle();
        if (!(vehicle instanceof TrainSeatEntity seat) || !seat.getSeatType().isDriver()) {
            return null;
        }

        return seat.getTrain() == null ? null : seat;
    }

    private static boolean hasCameraState() {
        return wasRiding
                || lastTrainId != -1
                || cameraIndex != 0
                || currentPosition != null
                || currentFov > 0.0f
                || targetFov != null
                || cameraChanged
                || cameraChangeStart >= 0.0
                || cameraChangeDuration != 0.0
                || previousCameraIndex != 0
                || previousYawOffset != 0.0f
                || previousPitchOffset != 0.0f
                || yawOffset != 0.0f
                || pitchOffset != 0.0f
                || cameraDrag
                || dragStartX != 0.0
                || dragStartY != 0.0
                || dragX != 0.0
                || dragY != 0.0
                || cursorHidden;
    }

    private static void reset() {
        surge.reset();
        headLag.reset();
        camPitch.reset();
        filteredLongAccel = 0.0;
        lastTrainYaw = 0.0;
        wasRiding = false;
        lastTrainId = -1;
        cameraIndex = 0;
        currentPosition = null;
        currentFov = 0.0f;
        targetFov = null;
        cameraChanged = false;
        cameraChangeStart = -1.0;
        cameraChangeDuration = 0.0;
        previousCameraIndex = 0;
        previousYawOffset = 0.0f;
        previousPitchOffset = 0.0f;
        yawOffset = 0.0f;
        pitchOffset = 0.0f;
        Minecraft client = Minecraft.getInstance();
        restoreDragCursor(client);
        cameraDrag = false;
        dragStartX = 0.0;
        dragStartY = 0.0;
        dragX = 0.0;
        dragY = 0.0;
        showCursor(client);
        releaseMouseActionKeys(client);
        if (client.screen == null && !client.mouseHandler.isMouseGrabbed()) {
            client.mouseHandler.grabMouse();
        }
    }

    private static void updateMouse(Minecraft client) {
        if (cursorMode()) {
            if (client.mouseHandler.isMouseGrabbed()) {
                client.mouseHandler.releaseMouse();
            }
            if (cameraDrag) {
                hideCursor(client);
            } else {
                showCursor(client);
            }
        } else {
            restoreDragCursor(client);
            cameraDrag = false;
            dragX = 0.0;
            dragY = 0.0;
            showCursor(client);
            releaseMouseActionKeys(client);
            if (client.screen == null && !client.mouseHandler.isMouseGrabbed()) {
                client.mouseHandler.grabMouse();
            }
        }
    }

    private static void hideCursor(Minecraft client) {
        if (!cursorHidden) {
            GLFW.glfwSetInputMode(client.getWindow().getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_HIDDEN);
            cursorHidden = true;
        }
    }

    private static void showCursor(Minecraft client) {
        if (cursorHidden) {
            GLFW.glfwSetInputMode(client.getWindow().getWindow(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            cursorHidden = false;
        }
    }

    private static void restoreDragCursor(Minecraft client) {
        if (cameraDrag) {
            cameraDrag = false;
            GLFW.glfwSetCursorPos(client.getWindow().getWindow(), dragStartX, dragStartY);
            lastMouseX = dragStartX;
            lastMouseY = dragStartY;
        }
    }

    private static void releaseMouseActionKeys(Minecraft client) {
        if (client == null || client.options == null) {
            return;
        }

        releaseKey(client.options.keyUse);
        releaseKey(client.options.keyAttack);
    }

    private static void releaseKey(KeyMapping key) {
        if (key == null) {
            return;
        }

        key.setDown(false);
        while (key.consumeClick()) {
        }
    }

    private static void clampDriverRotation(Minecraft client, TrainSeatEntity seat, TrainEntity train) {
        if (activeCameraIndex(train) != 0 || train.getDefinition().cabCameras().isEmpty()) {
            return;
        }

        TrainCabCamera camera = activeCamera(train);
        LocalPlayer player = client.player;
        if (camera == null || player == null) {
            return;
        }

        if (hasDriverCamera(train)) {
            return;
        }

        float baseYaw = seat.getYRot() + (float) camera.yaw();
        float basePitch = seat.getXRot() + (float) camera.pitch();
        float yaw = baseYaw + Mth.clamp(Mth.wrapDegrees(player.getYRot() - baseYaw), (float) -camera.horizontalFreedom(), (float) camera.horizontalFreedom());
        float pitch = basePitch + Mth.clamp(player.getXRot() - basePitch, (float) -camera.verticalFreedom(), (float) camera.verticalFreedom());

        if (Math.abs(Mth.wrapDegrees(player.getYRot() - yaw)) > 0.001f || Math.abs(player.getXRot() - pitch) > 0.001f) {
            player.setYRot(yaw);
            player.setXRot(pitch);
            player.yRotO = yaw;
            player.xRotO = pitch;
        }
    }

    private static void cycleCamera(int delta) {
        Minecraft client = Minecraft.getInstance();
        TrainSeatEntity seat = activeDriverSeat(client);
        if (seat == null) {
            return;
        }

        TrainEntity train = seat.getTrain();
        if (train == null) {
            return;
        }

        int count = cameraCount(train);
        if (count <= 1) {
            return;
        }

        int nextIndex = Math.floorMod(cameraIndex + delta, count);
        if (nextIndex != cameraIndex) {
            previousCameraIndex = cameraIndex;
            previousYawOffset = yawOffset;
            previousPitchOffset = pitchOffset;
            cameraIndex = nextIndex;
            cameraChanged = true;
            cameraChangeStart = -1.0;
            cameraChangeDuration = 0.0;
            targetFov = null;
            yawOffset = 0.0f;
            pitchOffset = 0.0f;
            cameraDrag = false;
            dragX = 0.0;
            dragY = 0.0;
            showCursor(client);
        }
    }

    private static int cameraCount(TrainEntity train) {
        List<TrainCabCamera> configured = train.getDefinition().cabCameras();
        if (configured.isEmpty()) {
            return 0;
        }

        int count = 1;
        for (TrainCabCamera camera : configured) {
            if (!driverCameraId.equals(camera.id())) {
                count++;
            }
        }

        return count;
    }

    private static TrainCabCamera activeCamera(TrainEntity train) {
        return cameraAt(train, activeCameraIndex(train));
    }

    private static int activeCameraIndex(TrainEntity train) {
        int count = cameraCount(train);
        return count <= 0 ? 0 : Math.floorMod(cameraIndex, count);
    }

    private static TrainCabCamera cameraAt(TrainEntity train, int requestedIndex) {
        List<TrainCabCamera> configured = train.getDefinition().cabCameras();
        int count = cameraCount(train);
        if (count <= 0) {
            return null;
        }

        int index = Math.floorMod(requestedIndex, count);
        TrainCabCamera driver = driverCamera(configured);
        if (index == 0) {
            return driver != null ? driver : defaultDriverCamera;
        }

        int nonDriverIndex = index - 1;
        for (TrainCabCamera camera : configured) {
            if (driverCameraId.equals(camera.id())) {
                continue;
            }

            if (nonDriverIndex == 0) {
                return camera;
            }

            nonDriverIndex--;
        }

        return driver != null ? driver : defaultDriverCamera;
    }

    private static TrainCabCamera driverCamera(List<TrainCabCamera> cameras) {
        for (TrainCabCamera camera : cameras) {
            if (driverCameraId.equals(camera.id())) {
                return camera;
            }
        }

        return null;
    }

    private static boolean hasDriverCamera(TrainEntity train) {
        return driverCamera(train.getDefinition().cabCameras()) != null;
    }

    private static CameraTarget target(Camera gameCamera, TrainSeatEntity seat, TrainEntity train, float partialTicks, int index, float yawOffset, float pitchOffset) {
        TrainCabCamera cabCamera = cameraAt(train, index);
        if (cabCamera == null) {
            return null;
        }

        BodyPose bodyPose = bodyPose(train, partialTicks);
        boolean vanillaDriverCamera = index == 0 && !hasDriverCamera(train);
        boolean driverHeadPosition = index == 0 && !cabCamera.fixedPosition();
        float baseYaw = vanillaDriverCamera ? seat.getYRot() + (float) cabCamera.yaw() : bodyPose.yaw + (float) cabCamera.yaw();
        float basePitch = vanillaDriverCamera ? seat.getXRot() + (float) cabCamera.pitch() : bodyPose.pitch + (float) cabCamera.pitch();
        float yawDelta = vanillaDriverCamera ? Mth.clamp(Mth.wrapDegrees(gameCamera.getYRot() - baseYaw), (float) -cabCamera.horizontalFreedom(), (float) cabCamera.horizontalFreedom()) : yawOffset;
        float pitchDelta = vanillaDriverCamera ? Mth.clamp(gameCamera.getXRot() - basePitch, (float) -cabCamera.verticalFreedom(), (float) cabCamera.verticalFreedom()) : pitchOffset;
        Vec3 position = driverHeadPosition ? gameCamera.getPosition() : localPosition(train, cabCamera.position(), bodyPose, partialTicks);
        if (position == null) {
            position = gameCamera.getPosition();
        }

        return new CameraTarget(position, baseYaw + yawDelta, basePitch + pitchDelta);
    }

    private static Vec3 localPosition(TrainEntity train, Vec3 localPosition, BodyPose bodyPose, float partialTicks) {
        TrainDefinition def = train.getDefinition();

        float heave = train.getBodyHeave(partialTicks);
        float roll = train.getBodyRoll(partialTicks);
        float extraPitch = train.getBodyPitch(partialTicks);
        float sway = train.getBodySway(partialTicks);
        float huntYaw = train.getBodyHuntYaw(partialTicks);

        double pivotY = def.suspensionPivotY();
        double pivotZ = def.suspensionPivotZ();

        Vec3 pivot = new Vec3(0.0, pivotY, pivotZ);
        Vec3 relToPivot = localPosition.subtract(pivot);
        Vec3 rotatedRel = relToPivot.zRot(roll).xRot(extraPitch).yRot(huntYaw);
        Vec3 suspendedLocal = pivot.add(rotatedRel).add(sway, heave, 0.0).add(0.0, train.getRailHeight() + def.trackHeightOffset(), 0.0);
        return bodyPose.position.add(rotateOffset(suspendedLocal, bodyPose.yaw, bodyPose.pitch));
    }

    private static BodyPose bodyPose(TrainEntity train, float partialTicks) {
        Vec3 trainPos = train.getPosition(partialTicks);
        Vec3 bodyPos = null;
        float bodyYaw = train.getYRot();
        float bodyPitch = Mth.lerp(partialTicks, train.xRotO, train.getXRot());

        TrainBogieEntity front = findBogieById(train, train.getFrontBogieEntityId());
        TrainBogieEntity rear = findBogieById(train, train.getRearBogieEntityId());
        if (front != null && rear != null) {
            Vec3 frontPos = front.getPosition(partialTicks);
            Vec3 rearPos = rear.getPosition(partialTicks);
            Vec3 center = frontPos.add(rearPos).scale(0.5);
            Vec3 direction = frontPos.subtract(rearPos);

            if (direction.lengthSqr() < 1e-9) {
                direction = new Vec3(Mth.sin(-bodyYaw * Mth.DEG_TO_RAD), 0.0, Mth.cos(-bodyYaw * Mth.DEG_TO_RAD));
            }

            direction = direction.normalize();
            bodyYaw = JRMMath.getYawFromVector(direction);
            bodyPitch = JRMMath.getPitchFromVector(direction);
            Vec3 entityInterpolatedPos = train.getPosition(partialTicks);
            bodyPos = center.subtract(entityInterpolatedPos);
        }

        return new BodyPose(bodyPos == null ? trainPos : trainPos.add(bodyPos), bodyYaw, bodyPitch);
    }

    private static Vec3 rotateOffset(Vec3 offset, float yawDegrees, float pitchDegrees) {
        float yawRad = -yawDegrees * Mth.DEG_TO_RAD;
        float pitchRad = -pitchDegrees * Mth.DEG_TO_RAD;

        double px = offset.x;
        double py = offset.y * Math.cos(pitchRad) - offset.z * Math.sin(pitchRad);
        double pz = offset.y * Math.sin(pitchRad) + offset.z * Math.cos(pitchRad);

        double x = px * Math.cos(yawRad) + pz * Math.sin(yawRad);
        double z = -px * Math.sin(yawRad) + pz * Math.cos(yawRad);
        return new Vec3(x, py, z);
    }

    private static TrainBogieEntity findBogieById(TrainEntity train, int bogieEntityId) {
        if (bogieEntityId == -1 || train.level() == null) {
            return null;
        }

        Entity entity = train.level().getEntity(bogieEntityId);
        return entity instanceof TrainBogieEntity trainBogieEntity ? trainBogieEntity : null;
    }

    public record CameraView(Vec3 position, float yaw, float pitch) {
    }

    private record BodyPose(Vec3 position, float yaw, float pitch) {
    }

    private record CameraTarget(Vec3 position, float yaw, float pitch) {
    }
}
