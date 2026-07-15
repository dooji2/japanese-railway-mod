package com.dooji.jrm.client.gui;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

public class JRMLearnConnectingRailNodesScene extends JRMLearnRailScene {
    public JRMLearnConnectingRailNodesScene() {
        RailNode firstNode = placeRailNode(new BlockPos(0, 1, 0), Direction.SOUTH, Component.translatable("screen.jrm.learn.connecting_rail_nodes.place_first"));
        idle(60);
        RailNode secondNode = placeRailNode(new BlockPos(0, 1, 5), Direction.NORTH, Component.translatable("screen.jrm.learn.connecting_rail_nodes.place_second"));
        idle(60);
        rightClickRailNode(firstNode, 40, Component.translatable("screen.jrm.learn.connecting_rail_nodes.select_first"));
        rightClickRailNode(secondNode, 40, Component.translatable("screen.jrm.learn.connecting_rail_nodes.select_second"));
        linkRailNodes(firstNode, secondNode, Component.translatable("screen.jrm.learn.connecting_rail_nodes.complete"));
        idle(80);
    }
}
