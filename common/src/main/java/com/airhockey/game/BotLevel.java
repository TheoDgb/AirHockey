package com.airhockey.game;

/**
 * Niveau des bots. Vitesses en blocs/seconde sur la petite table.
 */
public enum BotLevel {
    EASY("easy", 0.9, 2.0, 1.7, false),
    NORMAL("normal", 1.5, 3.6, 1.0, false),
    HARD("hard", 2.0, 4.4, 1.1, true);

    public final String name;
    /** Vitesse en défense. */
    final double speed;
    /** Vitesse en frappe. */
    final double strikeSpeed;
    /** Imprécision : plus c'est grand, plus il vise mal. */
    final double wobble;
    /** Calcule où le palet va arriver, rebonds compris, au lieu de le suivre. */
    final boolean anticipates;

    BotLevel(String name, double speed, double strikeSpeed, double wobble, boolean anticipates) {
        this.name = name;
        this.speed = speed;
        this.strikeSpeed = strikeSpeed;
        this.wobble = wobble;
        this.anticipates = anticipates;
    }

    public BotLevel next() {
        return byId(ordinal() + 1);
    }

    public static BotLevel byId(int id) {
        return values()[Math.floorMod(id, values().length)];
    }
}
