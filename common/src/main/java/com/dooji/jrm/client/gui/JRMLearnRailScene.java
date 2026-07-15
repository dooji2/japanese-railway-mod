package com.dooji.jrm.client.gui;

import com.dooji.jrm.train.TrainRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class JRMLearnRailScene extends JRMLearnScene {
    private final List<RailNode> railNodes = new ArrayList<>();
    private final List<RailLink> railLinks = new ArrayList<>();
    private final List<RailClick> railClicks = new ArrayList<>();
    private final List<Train> trains = new ArrayList<>();

    public RailNode placeRailNode(BlockPos blockPos, Direction facing, Component message) {
        RailNode railNode = new RailNode(duration(), blockPos, facing);
        railNodes.add(railNode);
        super.pointAt(railNodePoint(railNode), message);
        return railNode;
    }

    public JRMLearnRailScene rightClickRailNode(RailNode railNode, int duration, Component message) {
        railClicks.add(new RailClick(duration(), duration, railNode));
        super.pointAt(railNodePoint(railNode), message);
        super.idle(duration);
        return this;
    }

    public JRMLearnRailScene linkRailNodes(RailNode firstRailNode, RailNode secondRailNode, Component message) {
        railLinks.add(new RailLink(duration(), firstRailNode, secondRailNode));
        super.pointAt(railNodePoint(firstRailNode).add(railNodePoint(secondRailNode)).scale(0.5), message);
        return this;
    }

    public Train placeTrain(Vec3 position, Direction facing, Component message) {
        Train train = new Train(duration(), position, facing);
        trains.add(train);
        super.pointAt(position, message);
        return train;
    }

    @Override
    public JRMLearnRailScene pointAt(Vec3 target, Component message) {
        super.pointAt(target, message);
        return this;
    }

    @Override
    public JRMLearnRailScene idle(int ticks) {
        super.idle(ticks);
        return this;
    }

    public List<RailNode> railNodes() {
        return railNodes;
    }

    public List<RailLink> railLinks() {
        return railLinks;
    }

    public List<Train> trains() {
        return trains;
    }

    public Vec3 trainPosition(Train train) {
        return train.position();
    }

    public Direction trainFacing(Train train) {
        return train.facing();
    }

    public ResourceLocation trainType(Train train) {
        return TrainRegistry.defaultTrainId;
    }

    public float trainOpacity(Train train) {
        return 1.0f;
    }

    public Map<String, Double> trainScriptVars(Train train) {
        return Map.of("movement_distance", trainPosition(train).distanceTo(train.position()));
    }

    public TrainBogieHighlight trainBogieHighlight() {
        return null;
    }

    @Override
    public Vec3 cameraFocus() {
        return new Vec3((railStartX() + railEndX()) / 2.0 + 0.5, 0.0, (railStartZ() + railEndZ()) / 2.0 + 0.5);
    }

    @Override
    public float sceneScale(int width, int height) {
        int railSize = Math.max(railEndX() - railStartX(), railEndZ() - railStartZ()) + 2;
        return Math.min(width / 7.0f, height / 5.0f) * 7.0f / railSize;
    }

    @Override
    protected void render(GuiGraphics guiGraphics) {
        JRMLearnSceneRenderer.render(guiGraphics, this);
    }

    public int railStartZ() {
        return railNodes.stream().mapToInt(railNode -> railNode.blockPos().getZ()).min().orElse(0);
    }

    public int railEndZ() {
        return railNodes.stream().mapToInt(railNode -> railNode.blockPos().getZ()).max().orElse(0);
    }

    public int railStartX() {
        return railNodes.stream().mapToInt(railNode -> railNode.blockPos().getX()).min().orElse(0);
    }

    public int railEndX() {
        return railNodes.stream().mapToInt(railNode -> railNode.blockPos().getX()).max().orElse(0);
    }

    public RailClick activeRailClick() {
        for (RailClick railClick : railClicks) {
            if (time() >= railClick.time() && time() < railClick.time() + railClick.duration()) {
                return railClick;
            }
        }

        return null;
    }

    public boolean isRailNodeVisible(RailNode railNode) {
        if (railNode.time() > time()) {
            return false;
        }

        for (RailLink railLink : railLinks) {
            if (railLink.time() <= time() && (railLink.firstNode() == railNode || railLink.secondNode() == railNode)) {
                return false;
            }
        }

        return true;
    }

    private static Vec3 railNodePoint(RailNode railNode) {
        BlockPos blockPos = railNode.blockPos();
        return new Vec3(blockPos.getX() + 0.5, blockPos.getY() + 0.125, blockPos.getZ() + 0.5);
    }

    public record RailNode(int time, BlockPos blockPos, Direction facing) {}
    public record RailLink(int time, RailNode firstNode, RailNode secondNode) {}
    public record RailClick(int time, int duration, RailNode railNode) {}
    public record Train(int time, Vec3 position, Direction facing) {}
    public record TrainBogieHighlight(Train train, boolean front) {}
}
