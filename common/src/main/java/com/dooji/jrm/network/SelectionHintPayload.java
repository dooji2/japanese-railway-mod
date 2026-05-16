package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SelectionHintPayload(String messageKey) implements CustomPacketPayload {
    public static final Type<SelectionHintPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "selection_hint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SelectionHintPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeUtf(payload.messageKey(), 128),
            buffer -> new SelectionHintPayload(buffer.readUtf(128))
    );

    public static SelectionHintPayload clear() {
        return new SelectionHintPayload("");
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
