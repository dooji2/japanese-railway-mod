package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SelectionHintPayload(Source source, String messageKey) implements CustomPacketPayload {
    public enum Source {
        RAIL_LINK,
        COUPLING
    }

    public static final Type<SelectionHintPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "selection_hint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SelectionHintPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeEnum(payload.source());
                buffer.writeUtf(payload.messageKey(), 128);
            },
            buffer -> new SelectionHintPayload(buffer.readEnum(Source.class), buffer.readUtf(128))
    );

    public static SelectionHintPayload clear(Source source) {
        return new SelectionHintPayload(source, "");
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
