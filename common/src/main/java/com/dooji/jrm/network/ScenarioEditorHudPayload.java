package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioEditorHudPayload(boolean visible, boolean routeMode, boolean playerTrain, int startSeconds) implements CustomPacketPayload {
    public static final Type<ScenarioEditorHudPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_editor_hud"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioEditorHudPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeBoolean(payload.visible());
                buffer.writeBoolean(payload.routeMode());
                buffer.writeBoolean(payload.playerTrain());
                buffer.writeVarInt(payload.startSeconds());
            },
            buffer -> new ScenarioEditorHudPayload(buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(), buffer.readVarInt())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
