package com.dooji.jrm.client;

import com.dooji.jrm.Constants;
import com.dooji.jrm.client.hud.ScenarioEditorHud;
import com.dooji.jrm.client.hud.SelectionHintHud;
import com.dooji.jrm.client.hud.TrainDrivingHud;
import com.dooji.jrm.client.hud.TrainManualScheduleHud;
import com.dooji.jrm.client.gui.JRMConfigScreen;
import com.dooji.jrm.client.input.ScenarioEditorInput;
import com.dooji.jrm.client.input.TrainCollisionBoxViewerInput;
import com.dooji.jrm.client.input.TrainDriverInput;
import com.dooji.jrm.client.input.TrainPartInteractionClient;
import com.dooji.jrm.client.scenario.render.RailwayPidsScreen;
import com.dooji.jrm.client.gui.RailwaySignOverlayScreen;
import com.dooji.jrm.client.gui.StationSignOverlayScreen;
import com.dooji.jrm.client.gui.SpeedLimitSignScreen;
import com.dooji.jrm.client.model.ObjBlockModelRegistry;
import com.dooji.jrm.client.model.RailModelRegistry;
import com.dooji.jrm.client.model.TrainModelRegistry;
import com.dooji.jrm.client.render.DirectionalSpeedLimitSignBlockEntityRenderer;
import com.dooji.jrm.client.render.ObjModelBlockEntityRenderer;
import com.dooji.jrm.client.render.RailWorldRenderer;
import com.dooji.jrm.client.render.TrainCollisionBoxViewerRenderer;
import com.dooji.jrm.client.render.TrainBogieEntityRenderer;
import com.dooji.jrm.client.render.TrainDriverEntityRenderer;
import com.dooji.jrm.client.render.TrainEntityRenderer;
import com.dooji.jrm.client.render.TrainSeatEntityRenderer;
import com.dooji.jrm.client.scenario.ScenarioMarkerClient;
import com.dooji.jrm.client.sound.RailCrossingSoundManager;
import com.dooji.jrm.client.sound.ScenarioSoundMarkerManager;
import com.dooji.jrm.client.sound.TrainSoundManager;
import com.dooji.jrm.registry.JRMBlockEntities;
import com.dooji.jrm.registry.JRMEntities;
import com.dooji.jrm.registry.JRMMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

import java.util.function.Supplier;

@EventBusSubscriber(modid = Constants.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class JRMClient {

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        NeoForge.EVENT_BUS.addListener(TrainDriverInput::onClientTick);
        NeoForge.EVENT_BUS.addListener(ScenarioEditorInput::onClientTick);
        NeoForge.EVENT_BUS.addListener(TrainCollisionBoxViewerInput::onClientTick);
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent renderEvent) -> {
            if (renderEvent.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                return;
            }

            Minecraft client = Minecraft.getInstance();
            BufferSource bufferSource = client.renderBuffers().bufferSource();
            RailWorldRenderer.render(renderEvent.getPoseStack(), bufferSource, renderEvent.getCamera().getPosition());
            float partialTicks = client.getTimer().getGameTimeDeltaPartialTick(false);
            TrainCollisionBoxViewerRenderer.render(renderEvent.getPoseStack(), bufferSource, renderEvent.getCamera().getPosition(), partialTicks);
            ScenarioMarkerClient.render(renderEvent.getPoseStack(), renderEvent.getCamera().getPosition(), bufferSource);
            bufferSource.endBatch();
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post tickEvent) -> {
            Minecraft client = Minecraft.getInstance();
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

    @SubscribeEvent
    public static void onLoadComplete(FMLLoadCompleteEvent event) {
        ModContainer modContainer = ModList.get().getModContainerById(Constants.MOD_ID).orElseThrow();
        Supplier<IConfigScreenFactory> configScreen = () -> (minecraft, previousScreen) -> new JRMConfigScreen(previousScreen, modContainer.getModInfo().getVersion().toString());
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, configScreen);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(JRMBlockEntities.directionalSpeedLimitSign, DirectionalSpeedLimitSignBlockEntityRenderer::new);
        event.registerBlockEntityRenderer(JRMBlockEntities.objModel, ObjModelBlockEntityRenderer::new);
        event.registerEntityRenderer(JRMEntities.train, TrainEntityRenderer::new);
        event.registerEntityRenderer(JRMEntities.trainBogie, TrainBogieEntityRenderer::new);
        event.registerEntityRenderer(JRMEntities.trainSeat, TrainSeatEntityRenderer::new);
        event.registerEntityRenderer(JRMEntities.trainDriver, TrainDriverEntityRenderer::new);
    }

    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(TrainModelRegistry.instance);
        event.registerReloadListener(RailModelRegistry.instance);
        event.registerReloadListener(ObjBlockModelRegistry.instance);
    }

    @SubscribeEvent
    public static void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(JRMMenus.speedLimitSign, SpeedLimitSignScreen::new);
        event.register(JRMMenus.stationSignOverlay, StationSignOverlayScreen::new);
        event.register(JRMMenus.railwaySignOverlay, RailwaySignOverlayScreen::new);
        event.register(JRMMenus.railwayPids, RailwayPidsScreen::new);
    }

    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.SCOREBOARD_SIDEBAR,
                ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "train_hud"),
                (guiGraphics, tickDelta) -> {
                    TrainDrivingHud.render(guiGraphics);
                    TrainManualScheduleHud.render(guiGraphics);
                    ScenarioEditorHud.render(guiGraphics);
                    SelectionHintHud.render(guiGraphics);
                });
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        TrainDriverInput.register(event);
        ScenarioEditorInput.register(event);
        TrainCollisionBoxViewerInput.register(event);
    }
}
