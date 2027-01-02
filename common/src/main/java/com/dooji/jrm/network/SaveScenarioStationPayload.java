package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.StationDefinition;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SaveScenarioStationPayload(StationDefinition station) implements CustomPacketPayload {
    public static final Type<SaveScenarioStationPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "save_scenario_station"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveScenarioStationPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> ScenarioNetworkSyncPayload.writeStation(buffer, payload.station()),
            buffer -> new SaveScenarioStationPayload(ScenarioNetworkSyncPayload.readStation(buffer))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
