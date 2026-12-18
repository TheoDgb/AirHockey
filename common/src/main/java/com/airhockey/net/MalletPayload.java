package com.airhockey.net;

import com.airhockey.AirHockey;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client vers serveur : où le joueur veut placer son mallet. */
public record MalletPayload(BlockPos pos, int seq, float x, float y) implements CustomPacketPayload {
    public static final Type<MalletPayload> TYPE = new Type<>(AirHockey.id("mallet"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MalletPayload> CODEC =
            StreamCodec.of((buf, p) -> p.write(buf), MalletPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeVarInt(seq);
        buf.writeFloat(x);
        buf.writeFloat(y);
    }

    private static MalletPayload read(RegistryFriendlyByteBuf buf) {
        return new MalletPayload(buf.readBlockPos(), buf.readVarInt(), buf.readFloat(), buf.readFloat());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
