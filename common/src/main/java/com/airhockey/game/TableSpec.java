package com.airhockey.game;

/**
 * Tout ce qui différencie les deux tables.
 *
 * <p>Places : la place i appartient au camp {@code i % 2} (0 = rouge, 1 = bleu).
 * À quatre, les places 0 et 2 jouent donc ensemble contre 1 et 3.
 *
 * @param along longueur en blocs
 * @param across largeur en blocs
 * @param teamSize joueurs par camp
 * @param halfLength demi-longueur de la surface de jeu
 * @param halfWidth demi-largeur de la surface de jeu
 * @param goalHalf demi-largeur des buts
 * @param puckRadius rayon du palet
 * @param malletRadius rayon des mallets
 * @param puckMaxSpeed vitesse maximale du palet, en blocs/seconde
 */
public record TableSpec(int along, int across, int teamSize, double halfLength, double halfWidth, double goalHalf,
        double puckRadius, double malletRadius, double puckMaxSpeed) {
    public static final TableSpec DUEL = new TableSpec(3, 2, 1, 1.375, 0.875, 0.3125, 0.09, 0.13, 6.0);
    public static final TableSpec DOUBLES = new TableSpec(5, 3, 2, 2.375, 1.375, 0.5, 0.11, 0.16, 8.0);

    public static final int MAX_SEATS = 4;

    public int seats() {
        return teamSize * 2;
    }

    public static int team(int seat) {
        return seat & 1;
    }

    /** Position de départ du mallet de cette place. */
    public double homeX(int seat) {
        return (team(seat) == 0 ? -0.72 : 0.72) * halfLength;
    }

    public double homeY(int seat) {
        if (teamSize == 1) return 0;
        return (seat < 2 ? -0.45 : 0.45) * halfWidth;
    }

    /** Morceau central de la table : c'est lui qui contient la partie. */
    public int mainAlong() {
        return along / 2;
    }

    public int mainAcross() {
        return (across - 1) / 2;
    }

    /** Décalage latéral entre le bloc central et le vrai centre de la table. */
    public double centerOffset() {
        return (across - 1) / 2.0 - mainAcross();
    }
}
