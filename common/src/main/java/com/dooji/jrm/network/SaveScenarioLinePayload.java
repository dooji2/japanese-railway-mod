package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioNetworkRegistry.LineDefinition;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SaveScenarioLinePayload(LineDefinition line) implements CustomPacketPayload {
    public static final Type<SaveScenarioLinePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "save_scenario_line"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SaveScenarioLinePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> ScenarioNetworkSyncPayload.writeLine(buffer, payload.line()),
            buffer -> new SaveScenarioLinePayload(ScenarioNetworkSyncPayload.readLine(buffer))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
