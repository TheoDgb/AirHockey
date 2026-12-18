package com.airhockey.net;

import com.airhockey.AirHockey;
import com.airhockey.game.Bonuses;
import com.airhockey.game.HockeySim;
import com.airhockey.game.TableSpec;
import com.airhockey.game.TableState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Serveur vers client, 20 fois par seconde : l'état complet de la partie. */
public record StatePayload(BlockPos pos, TableState state) implements CustomPacketPayload {
    public static final Type<StatePayload> TYPE = new Type<>(AirHockey.id("state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StatePayload> CODEC =
            StreamCodec.of((buf, p) -> p.write(buf), StatePayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeByte(state.phase());
        buf.writeVarInt(state.timer());
        buf.writeByte(state.scores()[0]);
        buf.writeByte(state.scores()[1]);
        buf.writeByte(state.seats());
        for (int s = 0; s < state.seats(); s++) {
            buf.writeUtf(state.names()[s], 32);
            buf.writeInt(state.playerIds()[s]);
            buf.writeVarInt(state.acks()[s]);
            buf.writeFloat(state.mallets()[s * 2]);
            buf.writeFloat(state.mallets()[s * 2 + 1]);
            buf.writeByte(state.styles()[s]);
            buf.writeVarInt(state.wins()[s]);
        }
        buf.writeByte(state.activePucks());
        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) {
            for (int i = 0; i < 4; i++) buf.writeFloat(state.pucks()[p * 4 + i]);
            buf.writeByte(state.lastTeams()[p]);
            buf.writeByte(state.sparks()[p]);
        }
        buf.writeByte(state.botLevel());
        buf.writeBoolean(state.bonusesOn());
        buf.writeByte(state.bonus());
        buf.writeFloat(state.bonusX());
        buf.writeFloat(state.bonusY());
        for (int i = 0; i < Bonuses.EFFECTS; i++) buf.writeVarInt(state.effects()[i]);
    }

    private static StatePayload read(RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int phase = buf.readByte();
        int timer = buf.readVarInt();
        int[] scores = {buf.readByte(), buf.readByte()};
        int seats = buf.readByte();
        if (seats < 2 || seats > TableSpec.MAX_SEATS) throw new IllegalArgumentException("Nombre de places invalide : " + seats);
        String[] names = new String[seats];
        int[] playerIds = new int[seats];
        int[] acks = new int[seats];
        float[] mallets = new float[seats * 2];
        int[] styles = new int[seats];
        int[] wins = new int[seats];
        for (int s = 0; s < seats; s++) {
            names[s] = buf.readUtf(32);
            playerIds[s] = buf.readInt();
            acks[s] = buf.readVarInt();
            mallets[s * 2] = buf.readFloat();
            mallets[s * 2 + 1] = buf.readFloat();
            styles[s] = buf.readByte();
            wins[s] = buf.readVarInt();
        }
        int activePucks = buf.readByte();
        float[] pucks = new float[HockeySim.MAX_PUCKS * 4];
        int[] lastTeams = new int[HockeySim.MAX_PUCKS];
        int[] sparks = new int[HockeySim.MAX_PUCKS];
        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) {
            for (int i = 0; i < 4; i++) pucks[p * 4 + i] = buf.readFloat();
            lastTeams[p] = buf.readByte();
            sparks[p] = buf.readByte();
        }
        int botLevel = buf.readByte();
        boolean bonusesOn = buf.readBoolean();
        int bonus = buf.readByte();
        float bonusX = buf.readFloat();
        float bonusY = buf.readFloat();
        int[] effects = new int[Bonuses.EFFECTS];
        for (int i = 0; i < Bonuses.EFFECTS; i++) effects[i] = buf.readVarInt();
        return new StatePayload(pos, new TableState(phase, timer, names, playerIds, scores, acks, mallets, pucks, activePucks,
                lastTeams, sparks, botLevel, bonusesOn, bonus, bonusX, bonusY, effects, styles, wins));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
