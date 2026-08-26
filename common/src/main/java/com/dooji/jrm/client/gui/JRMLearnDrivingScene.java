package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import com.dooji.jrm.train.simulation.TrainPhysics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

public class JRMLearnDrivingScene extends JRMLearnRailScene {
    private static final ResourceLocation trainType = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "jnr_101_motor_car");
    private static final Vec3 railDirection = new Vec3(0.0, 0.0, 1.0);

    private final TrainDefinition definition;
    private int reverser;
    private int throttleNotch;
    private double speedMs;
    private double positionZ;
    private double tractionCurrentA;
    private double brakeCylinderKpa;
    private float pantographProgress;

    public JRMLearnDrivingScene() {
        Component pantograph = Component.translatable("screen.jrm.learn.driving_train.pantograph", Component.keybind("key.jrm.train_pantograph"));
        RailNode firstNode = placeRailNode(new BlockPos(0, 1, -30), Direction.SOUTH, pantograph);
        RailNode secondNode = placeRailNode(new BlockPos(0, 1, 30), Direction.NORTH, pantograph);
        linkRailNodes(firstNode, secondNode, pantograph);
        placeTrain(new Vec3(0.5, 1.0, -5.5), Direction.SOUTH, pantograph);
        idle(60);
        pointAt(new Vec3(0.5, 2.0, 0.5), Component.translatable("screen.jrm.learn.driving_train.reverser", Component.keybind("key.jrm.train_reverser_forward")));
        idle(60);
        pointAt(new Vec3(0.5, 2.0, 0.5), Component.translatable("screen.jrm.learn.driving_train.power", Component.keybind("key.jrm.train_throttle_up")));
        idle(160);
        pointAt(new Vec3(0.5, 2.0, 0.5), Component.translatable("screen.jrm.learn.driving_train.neutral", Component.keybind("key.jrm.train_throttle_down")));
        idle(60);
        pointAt(new Vec3(0.5, 2.0, 0.5), Component.translatable("screen.jrm.learn.driving_train.brake", Component.keybind("key.jrm.train_throttle_down")));
        idle(180);

        definition = TrainRegistry.get(trainType);
        replay();
    }

    @Override
    public void tick() {
        reverser = time() >= 60 ? 1 : 0;
        throttleNotch = time() < 120 ? 0 : time() < 280 ? 1 : time() < 340 ? 0 : -3;
        pantographProgress = Mth.approach(pantographProgress, 1.0f, 0.08f);
        boolean linePowered = pantographProgress >= 1.0f;
        tractionCurrentA = linePowered ? TrainPhysics.updateTractionCurrent(definition, throttleNotch, reverser, definition.carMassKg(), tractionCurrentA, 1.0 / 20.0) : 0.0;

        int maxBrakeNotch = Math.max(1, definition.brakeNotches());
        double targetBrakeCylinderKpa = throttleNotch < 0 ? definition.pressure().brakeCylinderServiceMaxKpa() * Math.min(1.0, -throttleNotch / (double) maxBrakeNotch) : 0.0;
        brakeCylinderKpa += Mth.clamp(targetBrakeCylinderKpa - brakeCylinderKpa, -20.0, 20.0);

        double netForce = TrainPhysics.computeNetForce(
                definition,
                speedMs,
                brakeCylinderKpa,
                throttleNotch,
                definition.carMassKg(),
                definition.carMassKg() / 1000.0,
                reverser,
                railDirection,
                tractionCurrentA,
                -maxBrakeNotch,
                reverser == 0 ? 1 : reverser,
                1
        );

        double nextSpeedMs = speedMs + netForce / definition.carMassKg() / 20.0;
        if (speedMs * nextSpeedMs < 0.0 || Math.abs(nextSpeedMs) < 0.01 && throttleNotch <= 0) {
            nextSpeedMs = 0.0;
        }

        speedMs = Mth.clamp(nextSpeedMs, 0.0, definition.maxSpeedKmh() / 3.6);
        positionZ = Mth.clamp(positionZ + speedMs / 20.0, -20.0, 20.0);
        super.tick();
    }

    @Override
    public void replay() {
        reverser = 0;
        throttleNotch = 0;
        speedMs = 0.0;
        positionZ = -6.0;
        tractionCurrentA = 0.0;
        brakeCylinderKpa = 0.0;
        pantographProgress = 0.0f;
        super.replay();
    }

    @Override
    public Vec3 currentTarget() {
        return new Vec3(0.5, 2.0, positionZ + 9.5);
    }

    @Override
    public Vec3 trainPosition(Train train) {
        return new Vec3(0.5, 1.0, positionZ + 0.5);
    }

    @Override
    public ResourceLocation trainType(Train train) {
        return trainType;
    }

    @Override
    public Map<String, Double> trainScriptVars(Train train) {
        boolean linePowered = pantographProgress >= 1.0f;
        return Map.of(
                "movement_distance", trainPosition(train).distanceTo(train.position()),
                "line_powered", linePowered ? 1.0 : 0.0,
                "pantograph_progress", (double) pantographProgress,
                "front_head_lights", linePowered ? 1.0 : 0.0,
                "reverser", (double) reverser,
                "speed", speedMs / 20.0,
                "speed_kmh", speedMs * 3.6
        );
    }

    @Override
    public Vec3 cameraFocus() {
        return new Vec3(0.5, 1.0, positionZ + 0.5);
    }

    @Override
    public float cameraZoom() {
        return 4.0f;
    }
}
