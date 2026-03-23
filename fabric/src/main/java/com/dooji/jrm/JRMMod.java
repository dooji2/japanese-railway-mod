package com.dooji.jrm;

import com.dooji.jrm.network.ApplyModelOptionPayload;
import com.dooji.jrm.network.JRMNetworking;
import com.dooji.jrm.network.OpenModelPickerScreenPayload;
import com.dooji.jrm.network.ScenarioNetworkRequestPayload;
import com.dooji.jrm.network.ScenarioNetworkSyncPayload;
import com.dooji.jrm.network.ScenarioPlatformMarkerDeletePayload;
import com.dooji.jrm.network.ScenarioPlatformMarkerRenamePayload;
import com.dooji.jrm.network.ScenarioPlatformMarkersCreatePayload;
import com.dooji.jrm.network.ScenarioPlatformMarkersRequestPayload;
import com.dooji.jrm.network.ScenarioPlatformMarkersSyncPayload;
import com.dooji.jrm.network.ScenarioRouteDeletePayload;
import com.dooji.jrm.network.SaveScenarioRoutePayload;
import com.dooji.jrm.network.SaveScenarioTrainRoutePayload;
import com.dooji.jrm.network.ScenarioSelectedTrainSyncPayload;
import com.dooji.jrm.network.ScenarioStationDeletePayload;
import com.dooji.jrm.network.SaveScenarioStationPayload;
import com.dooji.jrm.network.ScenarioTrainDriverLoopPayload;
import com.dooji.jrm.network.ScenarioTrainDriverTogglePayload;
import com.dooji.jrm.network.ScenarioTrainSelectionModePayload;
import com.dooji.jrm.network.SpeedLimitSignPayload;
import com.dooji.jrm.network.TrainAtsAckPayload;
import com.dooji.jrm.network.TrainDoorPayload;
import com.dooji.jrm.network.TrainHornClientPayload;
import com.dooji.jrm.network.TrainHornPayload;
import com.dooji.jrm.network.TrainInteriorLightsPayload;
import com.dooji.jrm.network.TrainReverserPayload;
import com.dooji.jrm.network.TrainTakeLeadPayload;
import com.dooji.jrm.network.TrainThrottlePayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

public class JRMMod implements ModInitializer {
    @Override
    public void onInitialize() {
        CommonClass.init();
        JRMFabricRegistries.init();
        PayloadTypeRegistry.playC2S().register(TrainThrottlePayload.TYPE, TrainThrottlePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainHornPayload.TYPE, TrainHornPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainReverserPayload.TYPE, TrainReverserPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainDoorPayload.TYPE, TrainDoorPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SpeedLimitSignPayload.TYPE, SpeedLimitSignPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainAtsAckPayload.TYPE, TrainAtsAckPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainInteriorLightsPayload.TYPE, TrainInteriorLightsPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(TrainTakeLeadPayload.TYPE, TrainTakeLeadPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(TrainHornClientPayload.TYPE, TrainHornClientPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(OpenModelPickerScreenPayload.TYPE, OpenModelPickerScreenPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(OpenModelPickerScreenPayload.TYPE, OpenModelPickerScreenPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ApplyModelOptionPayload.TYPE, ApplyModelOptionPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioPlatformMarkersRequestPayload.TYPE, ScenarioPlatformMarkersRequestPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioPlatformMarkersCreatePayload.TYPE, ScenarioPlatformMarkersCreatePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioPlatformMarkerRenamePayload.TYPE, ScenarioPlatformMarkerRenamePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioPlatformMarkerDeletePayload.TYPE, ScenarioPlatformMarkerDeletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioNetworkRequestPayload.TYPE, ScenarioNetworkRequestPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SaveScenarioStationPayload.TYPE, SaveScenarioStationPayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioStationDeletePayload.TYPE, ScenarioStationDeletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SaveScenarioRoutePayload.TYPE, SaveScenarioRoutePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioRouteDeletePayload.TYPE, ScenarioRouteDeletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioTrainSelectionModePayload.TYPE, ScenarioTrainSelectionModePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(SaveScenarioTrainRoutePayload.TYPE, SaveScenarioTrainRoutePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioTrainDriverTogglePayload.TYPE, ScenarioTrainDriverTogglePayload.STREAM_CODEC);
        PayloadTypeRegistry.playC2S().register(ScenarioTrainDriverLoopPayload.TYPE, ScenarioTrainDriverLoopPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioPlatformMarkersCreatePayload.TYPE, ScenarioPlatformMarkersCreatePayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioPlatformMarkersSyncPayload.TYPE, ScenarioPlatformMarkersSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioPlatformMarkerRenamePayload.TYPE, ScenarioPlatformMarkerRenamePayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioPlatformMarkerDeletePayload.TYPE, ScenarioPlatformMarkerDeletePayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioNetworkSyncPayload.TYPE, ScenarioNetworkSyncPayload.STREAM_CODEC);
        PayloadTypeRegistry.playS2C().register(ScenarioSelectedTrainSyncPayload.TYPE, ScenarioSelectedTrainSyncPayload.STREAM_CODEC);
        JRMNetworking.register();
    }
}
