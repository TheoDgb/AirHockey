package com.airhockey.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.airhockey.AirHockey;
import com.airhockey.game.MalletStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Victoires et mallet choisi de chaque joueur, enregistrés avec le monde. */
public final class MalletCollection extends SavedData {
    private record Entry(UUID id, int wins, String style) {}

    private static final Codec<Entry> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Entry::id),
            Codec.INT.fieldOf("wins").forGetter(Entry::wins),
            Codec.STRING.fieldOf("style").forGetter(Entry::style)
    ).apply(instance, Entry::new));

    private static final Codec<MalletCollection> CODEC =
            ENTRY_CODEC.listOf().xmap(MalletCollection::new, MalletCollection::entries);
    private static final SavedDataType<MalletCollection> TYPE =
            new SavedDataType<>(AirHockey.id("mallets"), MalletCollection::new, CODEC, null);

    private final Map<UUID, Entry> players = new HashMap<>();

    public MalletCollection() {}

    private MalletCollection(List<Entry> entries) {
        for (Entry entry : entries) players.put(entry.id(), entry);
    }

    private List<Entry> entries() {
        return new ArrayList<>(players.values());
    }

    static MalletCollection get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    /** À la première visite, on reprend les victoires déjà inscrites au classement. */
    void welcome(MinecraftServer server, UUID id) {
        if (players.containsKey(id)) return;
        players.put(id, new Entry(id, Leaderboard.get(server).totalWins(id), MalletStyle.CLASSIC.name));
        setDirty();
    }

    private Entry of(UUID id) {
        return players.getOrDefault(id, new Entry(id, 0, MalletStyle.CLASSIC.name));
    }

    int wins(UUID id) {
        return of(id).wins();
    }

    MalletStyle style(UUID id) {
        return MalletStyle.byName(of(id).style());
    }

    void addWin(UUID id) {
        Entry entry = of(id);
        players.put(id, new Entry(id, entry.wins() + 1, entry.style()));
        setDirty();
    }

    void nextStyle(UUID id, boolean everything) {
        Entry entry = of(id);
        players.put(id, new Entry(id, entry.wins(), style(id).next(entry.wins(), everything).name));
        setDirty();
    }
}
