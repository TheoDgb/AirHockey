package com.airhockey.game;

import java.util.Comparator;
import java.util.List;

/**
 * Résultats d'un joueur dans un mode de jeu.
 *
 * @param streak victoires d'affilée en cours
 * @param best meilleure série
 */
public record PlayerStats(String name, int wins, int losses, int scored, int conceded, int streak, int best) {
    public static final PlayerStats NONE = new PlayerStats("", 0, 0, 0, 0, 0, 0);

    /** Plus de victoires d'abord, puis meilleur pourcentage, puis meilleure différence de buts. */
    public static final Comparator<PlayerStats> RANKING = Comparator.comparingInt(PlayerStats::wins).reversed()
            .thenComparing(Comparator.comparingDouble(PlayerStats::winRate).reversed())
            .thenComparing(Comparator.comparingInt((PlayerStats s) -> s.scored - s.conceded).reversed())
            .thenComparing(PlayerStats::name);

    public int games() {
        return wins + losses;
    }

    public double winRate() {
        return games() == 0 ? 0 : (double) wins / games();
    }

    public int winPercent() {
        return (int) Math.round(winRate() * 100);
    }

    public PlayerStats after(String currentName, boolean won, int goalsFor, int goalsAgainst) {
        int newStreak = won ? streak + 1 : 0;
        return new PlayerStats(currentName, wins + (won ? 1 : 0), losses + (won ? 0 : 1),
                scored + goalsFor, conceded + goalsAgainst, newStreak, Math.max(best, newStreak));
    }

    public List<Integer> numbers() {
        return List.of(wins, losses, scored, conceded, streak, best);
    }

    public static PlayerStats of(String name, List<Integer> n) {
        return n.size() < 6 ? new PlayerStats(name, 0, 0, 0, 0, 0, 0)
                : new PlayerStats(name, n.get(0), n.get(1), n.get(2), n.get(3), n.get(4), n.get(5));
    }
}
