package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioMarkerData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record ScenarioMarkersSyncPayload(List<ScenarioMarkerData> markers) implements CustomPacketPayload {
    public static final Type<ScenarioMarkersSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_markers_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioMarkersSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.markers().size());
                for (ScenarioMarkerData marker : payload.markers()) {
                    ScenarioMarkerUpdatePayload.writeMarker(buffer, marker);
                }
            },
            buffer -> {
                int markerCount = buffer.readVarInt();
                List<ScenarioMarkerData> markers = new ArrayList<>(markerCount);
                for (int markerIndex = 0; markerIndex < markerCount; markerIndex++) {
                    markers.add(ScenarioMarkerUpdatePayload.readMarker(buffer));
                }

                return new ScenarioMarkersSyncPayload(markers);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
