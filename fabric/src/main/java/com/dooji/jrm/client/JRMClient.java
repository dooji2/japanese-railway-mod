package com.dooji.jrm.client;

import com.dooji.jrm.client.hud.SelectionHintHud;
import com.dooji.jrm.client.hud.ScenarioEditorHud;
import com.dooji.jrm.client.hud.TrainDrivingHud;
import com.dooji.jrm.client.hud.TrainManualScheduleHud;
import com.dooji.jrm.client.input.ScenarioEditorInput;
import com.dooji.jrm.client.input.TrainPartInteractionClient;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient;
import com.dooji.jrm.client.network.JRMClientNetworking;
import com.dooji.jrm.client.model.FabricGantryModelReloadListener;
import com.dooji.jrm.client.model.FabricObjBlockModelReloadListener;
import com.dooji.jrm.client.model.FabricRailModelReloadListener;
import com.dooji.jrm.client.model.FabricTrainModelReloadListener;
import com.dooji.jrm.client.sound.RailCrossingSoundManager;
import com.dooji.jrm.client.sound.ScenarioSoundMarkerManager;
import com.dooji.jrm.client.sound.TrainSoundManager;
import com.dooji.jrm.client.input.TrainDriverInput;
import com.dooji.jrm.client.scenario.render.RailwayPidsScreen;
import com.dooji.jrm.client.gui.RailwaySignOverlayScreen;
import com.dooji.jrm.client.gui.StationSignOverlayScreen;
import com.dooji.jrm.client.gui.SpeedLimitSignScreen;
import com.dooji.jrm.client.render.DirectionalSpeedLimitSignBlockEntityRenderer;
import com.dooji.jrm.client.render.ObjModelBlockEntityRenderer;
import com.dooji.jrm.client.render.RailWorldRenderer;
import com.dooji.jrm.client.render.TrainCollisionBoxViewerRenderer;
import com.dooji.jrm.client.render.TrainBogieEntityRenderer;
import com.dooji.jrm.client.render.TrainDriverEntityRenderer;
import com.dooji.jrm.client.render.TrainEntityRenderer;
import com.dooji.jrm.client.render.TrainSeatEntityRenderer;
import com.dooji.jrm.registry.JRMBlocks;
import com.dooji.jrm.registry.JRMBlockEntities;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.registry.JRMMenus;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.server.packs.PackType;

public class JRMClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        JRMClientNetworking.register();
        registerRenderers();
        registerMenuScreens();
        registerInput();
        registerHud();
        registerWorldRender();
        registerClientTicks();
        registerReloadListeners();

        BlockRenderLayerMap.INSTANCE.putBlock(JRMBlocks.railNode, RenderType.cutout());
    }

    private static void registerRenderers() {
        BlockEntityRenderers.register(JRMBlockEntities.directionalSpeedLimitSign, DirectionalSpeedLimitSignBlockEntityRenderer::new);
        BlockEntityRenderers.register(JRMBlockEntities.objModel, ObjModelBlockEntityRenderer::new);
        EntityRendererRegistry.register(JRMEntities.train, TrainEntityRenderer::new);
        EntityRendererRegistry.register(JRMEntities.trainBogie, TrainBogieEntityRenderer::new);
        EntityRendererRegistry.register(JRMEntities.trainSeat, TrainSeatEntityRenderer::new);
        EntityRendererRegistry.register(JRMEntities.trainDriver, TrainDriverEntityRenderer::new);
    }

    private static void registerMenuScreens() {
        MenuScreens.register(JRMMenus.speedLimitSign, SpeedLimitSignScreen::new);
        MenuScreens.register(JRMMenus.stationSignOverlay, StationSignOverlayScreen::new);
        MenuScreens.register(JRMMenus.railwaySignOverlay, RailwaySignOverlayScreen::new);
        MenuScreens.register(JRMMenus.railwayPids, RailwayPidsScreen::new);
    }

    private static void registerInput() {
        TrainDriverInput.register();
        ScenarioEditorInput.register();
    }

    private static void registerHud() {
        HudRenderCallback.EVENT.register((guiGraphics, tickDelta) -> {
            TrainDrivingHud.render(guiGraphics);
            TrainManualScheduleHud.render(guiGraphics);
            ScenarioEditorHud.render(guiGraphics);
            SelectionHintHud.render(guiGraphics);
        });
    }

    private static void registerClientTicks() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            TrainSoundManager.onClientTick(client);
            RailCrossingSoundManager.onClientTick(client);
            ScenarioSoundMarkerManager.onClientTick(client);
            TrainCameraHandler.onClientTick(client);
            TrainWalkingClient.onClientTick(client);
            TrainPartInteractionClient.onClientTick(client);
            ScenarioEditorHud.onClientTick(client);
            SelectionHintHud.onClientTick(client);
        });
    }

    private static void registerWorldRender() {
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            Minecraft client = Minecraft.getInstance();
            BufferSource bufferSource = client.renderBuffers().bufferSource();
            RailWorldRenderer.render(context.matrixStack(), bufferSource, context.camera().getPosition());
            float partialTicks = context.tickCounter().getGameTimeDeltaPartialTick(false);
            TrainCollisionBoxViewerRenderer.render(context.matrixStack(), context.consumers(), context.camera().getPosition(), partialTicks);
            ScenarioMarkerClient.render(context.matrixStack(), context.camera().getPosition(), bufferSource);
            bufferSource.endBatch();
        });
    }

    private static void registerReloadListeners() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new FabricTrainModelReloadListener());
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new FabricRailModelReloadListener());
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new FabricGantryModelReloadListener());
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new FabricObjBlockModelReloadListener());
    }
}
