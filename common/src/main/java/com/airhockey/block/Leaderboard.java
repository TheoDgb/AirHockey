package com.airhockey.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.airhockey.AirHockey;
import com.airhockey.game.PlayerStats;
import com.airhockey.net.LeaderboardPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Résultats de tous les joueurs, enregistrés avec le monde et communs à toutes les tables. */
public final class Leaderboard extends SavedData {
    private record Entry(UUID id, String name, List<Integer> duel, List<Integer> doubles) {}

    private static final Codec<Entry> ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(Entry::id),
            Codec.STRING.fieldOf("name").forGetter(Entry::name),
            Codec.INT.listOf().fieldOf("duel").forGetter(Entry::duel),
            Codec.INT.listOf().fieldOf("doubles").forGetter(Entry::doubles)
    ).apply(instance, Entry::new));

    private static final Codec<Leaderboard> CODEC = ENTRY_CODEC.listOf().xmap(Leaderboard::new, Leaderboard::entries);
    private static final SavedDataType<Leaderboard> TYPE =
            new SavedDataType<>(AirHockey.id("leaderboard"), Leaderboard::new, CODEC, null);

    private final Map<UUID, PlayerStats> duel = new HashMap<>();
    private final Map<UUID, PlayerStats> doubles = new HashMap<>();

    public Leaderboard() {}

    private Leaderboard(List<Entry> entries) {
        for (Entry entry : entries) {
            duel.put(entry.id(), PlayerStats.of(entry.name(), entry.duel()));
            doubles.put(entry.id(), PlayerStats.of(entry.name(), entry.doubles()));
        }
    }

    private List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        duel.forEach((id, stats) -> entries.add(new Entry(id, stats.name(), stats.numbers(), doubles.get(id).numbers())));
        return entries;
    }

    public static Leaderboard get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    /** Victoires du joueur, tous modes confondus. */
    int totalWins(UUID id) {
        return duel.getOrDefault(id, PlayerStats.NONE).wins() + doubles.getOrDefault(id, PlayerStats.NONE).wins();
    }

    /** @return les résultats du joueur dans ce mode, match compris */
    public PlayerStats record(UUID id, String name, boolean isDoubles, boolean won, int goalsFor, int goalsAgainst) {
        // Les deux tableaux ont toujours les mêmes joueurs, avec leur nom le plus récent.
        for (Map<UUID, PlayerStats> stats : List.of(duel, doubles)) {
            stats.put(id, PlayerStats.of(name, stats.getOrDefault(id, PlayerStats.NONE).numbers()));
        }
        Map<UUID, PlayerStats> stats = isDoubles ? doubles : duel;
        PlayerStats updated = stats.get(id).after(name, won, goalsFor, goalsAgainst);
        stats.put(id, updated);
        setDirty();
        return updated;
    }

    /** Les « limit » premiers, et la place du joueur qui demande. */
    public LeaderboardPayload payload(BlockPos pos, boolean isDoubles, int limit, ServerPlayer player) {
        Map<UUID, PlayerStats> stats = isDoubles ? doubles : duel;
        List<PlayerStats> ranked = new ArrayList<>();
        for (PlayerStats s : stats.values()) {
            if (s.games() > 0) ranked.add(s);
        }
        ranked.sort(PlayerStats.RANKING);
        PlayerStats mine = stats.getOrDefault(player.getUUID(), PlayerStats.NONE);
        int rank = mine.games() == 0 ? 0 : ranked.indexOf(mine) + 1;
        return new LeaderboardPayload(pos, isDoubles, List.copyOf(ranked.subList(0, Math.min(limit, ranked.size()))), rank, mine);
    }
}
