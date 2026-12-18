package com.airhockey.game;

/**
 * Photo de la partie envoyée aux clients.
 *
 * @param timer ticks restants de la phase en cours
 * @param names nom à chaque place, vide si la place est libre
 * @param playerIds identifiant d'entité du joueur à chaque place, -1 sans vrai joueur
 * @param acks numéro du dernier mouvement de mallet pris en compte pour chaque place
 * @param scores score des deux camps
 * @param mallets x0, y0, x1, y1, ...
 * @param pucks x, y, vx, vy pour chaque palet
 * @param activePucks un bit par palet en jeu
 * @param lastTeams pour chaque palet, dernier camp à l'avoir touché, ou -1
 * @param sparks pour chaque palet, étincelles à afficher (0 = aucune)
 * @param botLevel numéro du {@link BotLevel} choisi pour la table
 * @param bonusesOn bonus d'arcade autorisés sur la table
 * @param bonus numéro du {@link BonusType} posé sur la table, ou -1
 * @param effects ticks restants de chaque effet, voir {@link Bonuses#effects}
 * @param styles numéro du {@link MalletStyle} à chaque place
 * @param wins victoires du joueur à chaque place, pour les mallets à débloquer
 */
public record TableState(int phase, int timer, String[] names, int[] playerIds, int[] scores, int[] acks, float[] mallets, float[] pucks,
        int activePucks, int[] lastTeams, int[] sparks, int botLevel, boolean bonusesOn, int bonus, float bonusX, float bonusY,
        int[] effects, int[] styles, int[] wins) {
    public static final int WAITING = 0;
    public static final int COUNTDOWN = 1;
    public static final int PLAYING = 2;
    public static final int GOAL = 3;
    public static final int FINISHED = 4;

    public static final int WIN_SCORE = 7;

    public static TableState empty(TableSpec spec) {
        int seats = spec.seats();
        String[] names = new String[seats];
        java.util.Arrays.fill(names, "");
        float[] mallets = new float[seats * 2];
        for (int s = 0; s < seats; s++) {
            mallets[s * 2] = (float) spec.homeX(s);
            mallets[s * 2 + 1] = (float) spec.homeY(s);
        }
        int[] playerIds = new int[seats];
        java.util.Arrays.fill(playerIds, -1);
        return new TableState(WAITING, 0, names, playerIds, new int[2], new int[seats], mallets,
                new float[HockeySim.MAX_PUCKS * 4], 1, new int[] {-1, -1}, new int[HockeySim.MAX_PUCKS],
                BotLevel.NORMAL.ordinal(), false, -1, 0, 0, new int[Bonuses.EFFECTS], new int[seats], new int[seats]);
    }

    /** Camp qui peut gagner au prochain but. */
    public boolean matchPoint(int team) {
        return scores[team] == WIN_SCORE - 1 && (phase == PLAYING || phase == GOAL);
    }

    public int seats() {
        return names.length;
    }
}
