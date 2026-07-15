package com.dooji.jrm.client.gui;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

public class JRMLearnPlacingTrainScene extends JRMLearnRailScene {
    public JRMLearnPlacingTrainScene() {
        Component useTrainItem = Component.translatable("screen.jrm.learn.placing_train.use_train_item");

        RailNode firstNode = placeRailNode(new BlockPos(0, 1, -12), Direction.SOUTH, useTrainItem);
        RailNode secondNode = placeRailNode(new BlockPos(0, 1, 12), Direction.NORTH, useTrainItem);
        linkRailNodes(firstNode, secondNode, useTrainItem);
        idle(60);
        placeTrain(new Vec3(0.5, 1, 0.5), Direction.SOUTH, Component.translatable("screen.jrm.learn.placing_train.placed"));
        idle(60);
        pointAt(new Vec3(0.5, 2.0, 9.5), Component.translatable("screen.jrm.learn.placing_train.driver_seat"));
        idle(80);
    }
}
