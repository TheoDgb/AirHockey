package com.airhockey.game;

/**
 * Décor d'un mallet, débloqué par les victoires. Le socle garde toujours la couleur du camp,
 * pour qu'on sache d'un coup d'œil à qui est chaque mallet.
 */
public enum MalletStyle {
    CLASSIC("classic", 0, false),
    RING("ring", 1, false),
    CHECKER("checker", 3, false),
    SWIRL("swirl", 5, false),
    GOLD("gold", 10, false),
    FLAME("flame", 20, true),
    DIAMOND("diamond", 35, true),
    RAINBOW("rainbow", 50, true);

    public final String name;
    /** Victoires nécessaires. */
    public final int wins;
    /** Décor visible dans le noir. */
    public final boolean glows;

    MalletStyle(String name, int wins, boolean glows) {
        this.name = name;
        this.wins = wins;
        this.glows = glows;
    }

    public static MalletStyle byId(int id) {
        return id >= 0 && id < values().length ? values()[id] : CLASSIC;
    }

    public static MalletStyle byName(String name) {
        for (MalletStyle style : values()) {
            if (style.name.equals(name)) return style;
        }
        return CLASSIC;
    }

    /** Décor suivant parmi ceux que le joueur possède. */
    public MalletStyle next(int playerWins, boolean everything) {
        MalletStyle next = byId(ordinal() + 1);
        return everything || playerWins >= next.wins ? next : CLASSIC;
    }

    /** Prochain décor à débloquer, ou null quand tout est obtenu. */
    public static MalletStyle nextLocked(int playerWins) {
        for (MalletStyle style : values()) {
            if (style.wins > playerWins) return style;
        }
        return null;
    }

    /** Meilleur décor déjà obtenu avec ce nombre de victoires. */
    public static MalletStyle best(int playerWins) {
        MalletStyle best = CLASSIC;
        for (MalletStyle style : values()) {
            if (style.wins <= playerWins) best = style;
        }
        return best;
    }

    /**
     * Couleur de l'épaule du mallet.
     *
     * @param turn position autour du mallet, de 0 à 1
     * @param time en secondes
     */
    public int shoulder(float turn, int team, float time) {
        return switch (this) {
            case CLASSIC -> team;
            case RING -> 0xFFF4F7FA;
            case CHECKER -> (int) (turn * 12) % 2 == 0 ? 0xFFF4F7FA : 0xFF15181C;
            case SWIRL -> (int) (wrap(turn + time * 0.35F) * 6) % 2 == 0 ? 0xFFF4F7FA : team;
            case GOLD -> (int) (turn * 12) % 2 == 0 ? 0xFFFFCF40 : 0xFFE0A020;
            case FLAME -> blend(0xFFFF4A10, 0xFFFFD84A,
                    0.5F + 0.5F * wave(turn * 3 + time * 0.9F) * wave(turn * 2 - time * 0.6F));
            case DIAMOND -> blend(0xFF2CC8D8, 0xFFE8FFFF, Math.max(0, wave(turn * 4 - time * 0.4F)));
            case RAINBOW -> hue(turn + time * 0.25F);
        };
    }

    /** Couleur de la poignée. */
    public int knob(int teamKnob, float time) {
        return switch (this) {
            case CLASSIC, RING, SWIRL -> teamKnob;
            case CHECKER -> 0xFF15181C;
            case GOLD -> 0xFFFFDF70;
            case FLAME -> 0xFFFFB020;
            case DIAMOND -> 0xFF9AF4F4;
            case RAINBOW -> hue(time * 0.25F + 0.5F);
        };
    }

    private static float wrap(float t) {
        return t - (float) Math.floor(t);
    }

    private static float wave(float turns) {
        return (float) Math.sin(turns * 2 * Math.PI);
    }

    private static int blend(int from, int to, float t) {
        int color = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 0xFF;
            int b = to >> shift & 0xFF;
            color = color << 8 | Math.round(a + (b - a) * t);
        }
        return color;
    }

    private static int hue(float turn) {
        float h = wrap(turn) * 6;
        return 0xFF000000 | channel(h + 5) << 16 | channel(h + 3) << 8 | channel(h + 1);
    }

    private static int channel(float h) {
        float k = h % 6;
        return Math.round(255 * (1 - 0.8F * Math.clamp(Math.min(k, 4 - k), 0F, 1F)));
    }
}
