package com.airhockey.net;

import com.airhockey.AirHockey;
import com.airhockey.game.PlayerStats;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Serveur vers client : meilleurs joueurs d'un mode, pour un panneau ou pour l'écran de la table située en pos.
 *
 * @param myRank place du joueur qui reçoit, 0 s'il n'a pas encore joué
 */
public record LeaderboardPayload(BlockPos pos, boolean doubles, List<PlayerStats> rows, int myRank, PlayerStats mine)
        implements CustomPacketPayload {
    private static final int MAX_ROWS = 20;

    public static final Type<LeaderboardPayload> TYPE = new Type<>(AirHockey.id("leaderboard"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LeaderboardPayload> CODEC =
            StreamCodec.of((buf, p) -> p.write(buf), LeaderboardPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeBoolean(doubles);
        buf.writeByte(rows.size());
        for (PlayerStats row : rows) writeRow(buf, row);
        buf.writeVarInt(myRank);
        writeRow(buf, mine);
    }

    private static LeaderboardPayload read(RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        boolean doubles = buf.readBoolean();
        int count = buf.readByte();
        if (count < 0 || count > MAX_ROWS) throw new IllegalArgumentException("Classement invalide : " + count);
        List<PlayerStats> rows = new ArrayList<>();
        for (int i = 0; i < count; i++) rows.add(readRow(buf));
        return new LeaderboardPayload(pos, doubles, rows, buf.readVarInt(), readRow(buf));
    }

    private static void writeRow(RegistryFriendlyByteBuf buf, PlayerStats row) {
        buf.writeUtf(row.name(), 64);
        for (int value : row.numbers()) buf.writeVarInt(value);
    }

    private static PlayerStats readRow(RegistryFriendlyByteBuf buf) {
        String name = buf.readUtf(64);
        List<Integer> numbers = new ArrayList<>();
        for (int i = 0; i < 6; i++) numbers.add(buf.readVarInt());
        return PlayerStats.of(name, numbers);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
