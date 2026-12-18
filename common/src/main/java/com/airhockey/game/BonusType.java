package com.airhockey.game;

/** Bonus d'arcade. Durées en ticks (20 = une seconde). */
public enum BonusType {
    /** Le but de l'équipe qui le ramasse rétrécit. */
    SHRINK("shrink", 240),
    /** Les mallets de l'équipe qui le ramasse grossissent. */
    GIANT("giant", 240),
    /** Palet ultra rapide, pour tout le monde. */
    FIRE("fire", 160),
    /** Un deuxième palet, jusqu'au prochain but. */
    DOUBLE("double", 0);

    public final String name;
    public final int duration;

    BonusType(String name, int duration) {
        this.name = name;
        this.duration = duration;
    }
}
