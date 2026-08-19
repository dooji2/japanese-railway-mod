package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.GantryConnection;
import com.dooji.jrm.scenario.ScenarioGantryMarkerRegistry.WireType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ScenarioGantryConnectionPayload(int markerId, GantryConnection connection) implements CustomPacketPayload {
    public static final Type<ScenarioGantryConnectionPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_gantry_connection"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioGantryConnectionPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.markerId());
                writeConnection(buffer, payload.connection());
            },
            buffer -> new ScenarioGantryConnectionPayload(buffer.readVarInt(), readConnection(buffer))
    );

    static void writeConnection(RegistryFriendlyByteBuf buffer, GantryConnection connection) {
        buffer.writeEnum(connection.type());
        buffer.writeVarInt(connection.otherMarkerId());
        buffer.writeUtf(connection.firstPart(), 128);
        buffer.writeUtf(connection.secondPart(), 128);
        buffer.writeUtf(connection.otherFirstPart(), 128);
        buffer.writeUtf(connection.otherSecondPart(), 128);
    }

    static GantryConnection readConnection(RegistryFriendlyByteBuf buffer) {
        return new GantryConnection(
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
