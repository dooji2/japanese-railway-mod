package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import com.dooji.jrm.scenario.ScenarioPlatformMarkerRegistry.PlatformMarker;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record ScenarioPlatformMarkersSyncPayload(List<PlatformMarker> markers) implements CustomPacketPayload {
    public static final Type<ScenarioPlatformMarkersSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_platform_markers_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioPlatformMarkersSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.markers().size());
                for (PlatformMarker marker : payload.markers()) {
                    ScenarioPlatformMarkerUpdatePayload.writeMarker(buffer, marker);
                }
            },
            buffer -> {
                int markerCount = buffer.readVarInt();
                List<PlatformMarker> markers = new ArrayList<>(markerCount);
                for (int markerIndex = 0; markerIndex < markerCount; markerIndex++) {
                    markers.add(ScenarioPlatformMarkerUpdatePayload.readMarker(buffer));
                }

                return new ScenarioPlatformMarkersSyncPayload(markers);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
