package com.dooji.jrm.client.gui;

import com.dooji.trace.TraceCategory;
import com.dooji.trace.TraceGuide;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class JRMLearnScenes {
    private JRMLearnScenes() {
    }

    public static List<TraceCategory> categories() {
        return List.of(
                new TraceCategory(
                        Component.translatable("screen.jrm.learn.category.railway_basics"),
                        Component.translatable("screen.jrm.learn.category.railway_basics.description"),
                        List.of(
                                new TraceGuide(
                                        Component.translatable("screen.jrm.learn.connecting_rail_nodes"),
                                        Component.translatable("screen.jrm.learn.connecting_rail_nodes.description"),
                                        JRMLearnConnectingRailNodesScene::new
                                ),
                                new TraceGuide(
                                        Component.translatable("screen.jrm.learn.junctions"),
                                        Component.translatable("screen.jrm.learn.junctions.description"),
                                        JRMLearnJunctionScene::new
                                ),
                                new TraceGuide(
                                        Component.translatable("screen.jrm.learn.placing_train"),
                                        Component.translatable("screen.jrm.learn.placing_train.description"),
                                        JRMLearnPlacingTrainScene::new
                                ),
                                new TraceGuide(
                                        Component.translatable("screen.jrm.learn.driving_train"),
                                        Component.translatable("screen.jrm.learn.driving_train.description"),
                                        JRMLearnDrivingScene::new
                                ),
                                new TraceGuide(
                                        Component.translatable("screen.jrm.learn.coupling_trains"),
                                        Component.translatable("screen.jrm.learn.coupling_trains.description"),
                                        JRMLearnCouplingScene::new
                                )
                        )
                )
        );
    }
}
