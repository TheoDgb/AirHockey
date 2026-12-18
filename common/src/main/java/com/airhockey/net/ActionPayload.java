package com.airhockey.net;

import com.airhockey.AirHockey;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client vers serveur : quitter, jouer contre le bot, revanche, difficulté, bonus, mise. */
public record ActionPayload(BlockPos pos, int action) implements CustomPacketPayload {
    public static final int LEAVE = 0;
    public static final int PLAY_BOT = 1;
    public static final int REMATCH = 2;
    public static final int NEXT_BOT_LEVEL = 3;
    public static final int TOGGLE_BONUSES = 4;
    public static final int UNSTAKE = 5;
    public static final int READY = 6;
    public static final int LEADERBOARD = 7;
    public static final int NEXT_MALLET = 8;
    /** Miser la case 0 à 8 de la barre d'objets : STAKE_SLOT + case. */
    public static final int STAKE_SLOT = 10;

    public static final Type<ActionPayload> TYPE = new Type<>(AirHockey.id("action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBlockPos(p.pos);
                buf.writeVarInt(p.action);
            },
            buf -> new ActionPayload(buf.readBlockPos(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
