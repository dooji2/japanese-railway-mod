package com.dooji.jrm.client.gui;

import com.dooji.jrm.client.render.ProceduralJunctionGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class JRMLearnJunctionScene extends JRMLearnRailScene {
    public JRMLearnJunctionScene() {
        RailNode firstRailNode = placeRailNode(new BlockPos(0, 1, -6), Direction.SOUTH, Component.empty());
        RailNode endRailNode = placeRailNode(new BlockPos(0, 1, 0), Direction.NORTH, Component.empty());
        linkRailNodes(firstRailNode, endRailNode, Component.empty());
        RailNode stem = placeRailNode(new BlockPos(0, 1, 1), Direction.SOUTH, Component.translatable("screen.jrm.learn.junctions.place_stem"));
        idle(60);
        RailNode firstConnection = placeRailNode(new BlockPos(0, 1, 7), Direction.NORTH, Component.translatable("screen.jrm.learn.junctions.place_first"));
        idle(60);
        rightClickRailNode(stem, 40, Component.translatable("screen.jrm.learn.junctions.select_stem"));
        rightClickRailNode(firstConnection, 40, Component.translatable("screen.jrm.learn.junctions.select_first"));
        linkRailNodes(stem, firstConnection, Component.translatable("screen.jrm.learn.junctions.first_connection"));
        idle(80);
        RailNode secondConnection = placeRailNode(new BlockPos(4, 1, 5), Direction.WEST, Component.translatable("screen.jrm.learn.junctions.place_second"));
        idle(60);
        rightClickRailNode(stem, 40, Component.translatable("screen.jrm.learn.junctions.select_stem"));
        rightClickRailNode(secondConnection, 40, Component.translatable("screen.jrm.learn.junctions.select_second"));
        linkRailNodes(stem, secondConnection, Component.translatable("screen.jrm.learn.junctions.second_connection"));
        idle(80);
        placeBlock(stem.blockPos().below(), Blocks.REDSTONE_BLOCK.defaultBlockState(), Component.translatable("screen.jrm.learn.junctions.redstone"));
        idle(100);
    }

    @Override
    public Vec3 cameraFocus() {
        List<ProceduralJunctionGeometry.Layout> layouts = junctionFrame().layouts();
        return layouts.isEmpty() ? super.cameraFocus() : layouts.getFirst().origin().add(0.0, 0.3, 1.0);
    }

    @Override
    public float cameraZoom() {
        return junctionFrame().layouts().isEmpty() ? 1.0f : 2.4f;
    }
}
