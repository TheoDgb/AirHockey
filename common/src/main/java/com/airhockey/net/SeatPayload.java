package com.airhockey.net;

import com.airhockey.AirHockey;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Serveur vers client : « tu joues à cette place » (0 à 3), ou « tu n'es plus à table » (-1). */
public record SeatPayload(BlockPos pos, int seat) implements CustomPacketPayload {
    public static final Type<SeatPayload> TYPE = new Type<>(AirHockey.id("seat"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SeatPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBlockPos(p.pos);
                buf.writeByte(p.seat);
            },
            buf -> new SeatPayload(buf.readBlockPos(), buf.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
