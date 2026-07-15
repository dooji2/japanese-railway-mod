package com.dooji.jrm.client.gui;

import com.dooji.jrm.Constants;
import com.dooji.jrm.train.TrainDefinition;
import com.dooji.jrm.train.TrainRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

public class JRMLearnCouplingScene extends JRMLearnRailScene {
    private static final ResourceLocation motorCar = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "jnr_101_motor_car");

    private final Train firstTrain;
    private final Train secondTrain;

    public JRMLearnCouplingScene() {
        Component selectFirst = Component.translatable("screen.jrm.learn.coupling_trains.select_first");
        RailNode firstNode = placeRailNode(new BlockPos(0, 1, -30), Direction.SOUTH, selectFirst);
        RailNode secondNode = placeRailNode(new BlockPos(0, 1, 30), Direction.NORTH, selectFirst);
        linkRailNodes(firstNode, secondNode, selectFirst);
        firstTrain = placeTrain(new Vec3(0.5, 1.0, -12.5), Direction.NORTH, selectFirst);
        secondTrain = placeTrain(new Vec3(0.5, 1.0, 13.5), Direction.SOUTH, selectFirst);
        idle(80);
        pointAt(bogiePosition(secondTrain, true), Component.translatable("screen.jrm.learn.coupling_trains.select_second"));
        idle(80);
        pointAt(new Vec3(0.5, 2.0, 0.5), Component.translatable("screen.jrm.learn.coupling_trains.couple"));
        idle(120);
        pointAt(bogiePosition(firstTrain, false), Component.translatable("screen.jrm.learn.coupling_trains.lead", Component.keybind("key.jrm.train_take_lead")));
        idle(80);
        pointAt(new Vec3(0.5, 2.0, 0.5), Component.translatable("screen.jrm.learn.coupling_trains.drive"));
        idle(160);
        pointAt(bogiePosition(firstTrain, true), Component.translatable("screen.jrm.learn.coupling_trains.decouple"));
        idle(120);
    }

    @Override
    public Vec3 trainPosition(Train train) {
        double approach = Mth.clamp((time() - 160) / 120.0, 0.0, 1.0) * 2.5;
        double drive = Mth.clamp((time() - 360) / 160.0, 0.0, 1.0);
        drive = (3.0 - drive * 2.0) * drive * drive * 5.0;
        if (train == firstTrain) {
            return new Vec3(0.5, 1.0, -12.5 + approach * 2.0 - drive);
        }

        return new Vec3(0.5, 1.0, 13.5 - drive);
    }

    @Override
    public ResourceLocation trainType(Train train) {
        return train == firstTrain ? motorCar : super.trainType(train);
    }

    @Override
    public float trainOpacity(Train train) {
        if ((time() < 80 && train == firstTrain) || (time() >= 80 && time() < 160 && train == secondTrain)) {
            return 0.45f;
        }

        return 1.0f;
    }

    @Override
    public Map<String, Double> trainScriptVars(Train train) {
        if (time() < 280) {
            return super.trainScriptVars(train);
        }

        return Map.of(
                "movement_distance", trainPosition(train).distanceTo(train.position()),
                "line_powered", 1.0,
                train == firstTrain ? "front_head_lights" : "front_tail_lights", 1.0
        );
    }

    @Override
    public TrainBogieHighlight trainBogieHighlight() {
        if (time() < 80) {
            return new TrainBogieHighlight(firstTrain, true);
        }

        if (time() < 160) {
            return new TrainBogieHighlight(secondTrain, true);
        }

        if (time() >= 280 && time() < 360) {
            return new TrainBogieHighlight(firstTrain, false);
        }

        if (time() >= 520) {
            return new TrainBogieHighlight(firstTrain, true);
        }

        return null;
    }

    @Override
    public Vec3 cameraFocus() {
        if (time() >= 360 && time() < 520) {
            return trainPosition(firstTrain).add(trainPosition(secondTrain)).scale(0.5).add(0.0, 1.0, 0.0);
        }

        if (time() >= 280) {
            return currentTarget();
        }

        return new Vec3(0.5, 1.0, 0.5);
    }

    @Override
    public float cameraZoom() {
        if (time() >= 360 && time() < 520) {
            return 3.0f;
        }

        return time() >= 280 ? 3.5f : 4.5f;
    }

    @Override
    public Vec3 currentTarget() {
        if (time() < 80) {
            return bogiePosition(firstTrain, true);
        }

        if (time() < 160) {
            return bogiePosition(secondTrain, true);
        }

        if (time() >= 280 && time() < 360) {
            return bogiePosition(firstTrain, false);
        }

        if (time() >= 360 && time() < 520) {
            return trainPosition(firstTrain).add(trainPosition(secondTrain)).scale(0.5).add(0.0, 2.0, 0.0);
        }

        if (time() >= 520) {
            return bogiePosition(firstTrain, true);
        }

        return new Vec3(0.5, 2.0, 0.5);
    }

    private Vec3 bogiePosition(Train train, boolean front) {
        TrainDefinition definition = TrainRegistry.get(trainType(train));
        Direction facing = trainFacing(train);
        Vec3 position = trainPosition(train);
        double offset = front ? definition.resolvedFrontOffset() : definition.resolvedRearOffset();
        return position.add(-facing.getStepX() * offset, 1.0, -facing.getStepZ() * offset);
    }
}
