package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryConnectionSelection;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.WireType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioGantryConnectionPayload(int markerId, GantryConnectionSelection selection, int trackIndex, int otherTrackIndex) implements CustomPacketPayload {
    public static final Type<ScenarioGantryConnectionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_gantry_connection"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioGantryConnectionPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.markerId());
                writeSelection(buffer, payload.selection());
                buffer.writeVarInt(payload.trackIndex());
                buffer.writeVarInt(payload.otherTrackIndex());
            },
            buffer -> {
                int markerId = buffer.readVarInt();
                GantryConnectionSelection selection = readSelection(buffer);
                return new ScenarioGantryConnectionPayload(markerId, selection, buffer.readVarInt(), buffer.readVarInt());
            }
    );

    static void writeSelection(RegistryFriendlyByteBuf buffer, GantryConnectionSelection selection) {
        buffer.writeEnum(selection.type());
        buffer.writeVarInt(selection.otherMarkerId());
        buffer.writeUtf(selection.firstPart(), 128);
        buffer.writeUtf(selection.secondPart(), 128);
        buffer.writeUtf(selection.otherFirstPart(), 128);
        buffer.writeUtf(selection.otherSecondPart(), 128);
    }

    static GantryConnectionSelection readSelection(RegistryFriendlyByteBuf buffer) {
        return new GantryConnectionSelection(
                buffer.readEnum(WireType.class),
                buffer.readVarInt(),
                buffer.readUtf(128),
                buffer.readUtf(128),
                buffer.readUtf(128),
                buffer.readUtf(128)
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
