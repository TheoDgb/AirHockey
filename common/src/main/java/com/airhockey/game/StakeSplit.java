package com.airhockey.game;

/** Partage des mises en fin de partie. */
public final class StakeSplit {
    private StakeSplit() {}

    /**
     * Chaque gagnant récupère sa propre mise ; celles des perdants et des absents sont réparties
     * à tour de rôle entre les gagnants présents.
     *
     * @param hasStake places qui ont misé
     * @param present places occupées par un vrai joueur à la fin de la partie
     * @param winner camp gagnant
     * @return pour chaque place, celle qui reçoit sa mise ; -1 s'il n'y a pas de mise. Sans gagnant présent,
     *     chaque mise revient à sa propre place.
     */
    public static int[] split(boolean[] hasStake, boolean[] present, int winner) {
        int seats = hasStake.length;
        int[] receivers = new int[seats];
        int winners = 0;
        for (int s = winner; s < seats; s += 2) {
            if (present[s]) winners++;
        }
        int turn = 0;
        for (int s = 0; s < seats; s++) {
            if (!hasStake[s]) {
                receivers[s] = -1;
            } else if (winners == 0 || (TableSpec.team(s) == winner && present[s])) {
                receivers[s] = s;
            } else {
                int skip = turn++ % winners;
                for (int w = winner; w < seats; w += 2) {
                    if (present[w] && skip-- == 0) {
                        receivers[s] = w;
                        break;
                    }
                }
            }
        }
        return receivers;
    }
}
