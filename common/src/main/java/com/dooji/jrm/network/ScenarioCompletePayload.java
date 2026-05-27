package com.dooji.jrm.network;

import com.dooji.jrm.Constants;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record ScenarioCompletePayload(int score, double distance, long averageDelayMillis, long worstDelayMillis, int bonus, int penalty, List<StopResult> stops) implements CustomPacketPayload {
    public static final Type<ScenarioCompletePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "scenario_complete"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScenarioCompletePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.score());
                buffer.writeDouble(payload.distance());
                buffer.writeLong(payload.averageDelayMillis());
                buffer.writeLong(payload.worstDelayMillis());
                buffer.writeVarInt(payload.bonus());
                buffer.writeVarInt(payload.penalty());
                buffer.writeVarInt(payload.stops().size());
                for (StopResult stop : payload.stops()) {
                    buffer.writeUtf(stop.station(), 128);
                    buffer.writeLong(stop.scheduledMillis());
                    buffer.writeLong(stop.actualMillis());
                    buffer.writeLong(stop.delayMillis());
                    buffer.writeLong(stop.earlyMillis());
                    buffer.writeDouble(stop.stopError());
                }
            },
            buffer -> {
                int score = buffer.readVarInt();
                double distance = buffer.readDouble();
                long averageDelayMillis = buffer.readLong();
                long worstDelayMillis = buffer.readLong();
                int bonus = buffer.readVarInt();
                int penalty = buffer.readVarInt();
                int count = buffer.readVarInt();
                List<StopResult> stops = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    stops.add(new StopResult(
                            buffer.readUtf(128),
                            buffer.readLong(),
                            buffer.readLong(),
                            buffer.readLong(),
                            buffer.readLong(),
                            buffer.readDouble()
                    ));
                }

                return new ScenarioCompletePayload(score, distance, averageDelayMillis, worstDelayMillis, bonus, penalty, stops);
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record StopResult(String station, long scheduledMillis, long actualMillis, long delayMillis, long earlyMillis, double stopError) {
    }
}
