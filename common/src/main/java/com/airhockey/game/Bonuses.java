package com.airhockey.game;

import java.util.Arrays;
import java.util.Random;

/** Règles des bonus : apparition, ramassage, durée. Ne tourne que côté serveur. */
public final class Bonuses {
    // ---- Réglages, en ticks ----
    private static final int FIRST_DELAY = 100;
    private static final int MIN_DELAY = 120;
    private static final int MAX_DELAY = 240;
    private static final int LIFETIME = 300;

    /** Cases du tableau d'effets : ticks restants. */
    public static final int SHRINK_0 = 0;
    public static final int GIANT_0 = 2;
    public static final int FIRE = 4;
    public static final int EFFECTS = 5;

    /** Bonus posé sur la table, ou null. */
    public BonusType type;
    public double x, y;
    public final int[] effects = new int[EFFECTS];

    private final Random random;
    private final double[] lastX = new double[HockeySim.MAX_PUCKS];
    private final double[] lastY = new double[HockeySim.MAX_PUCKS];
    private final boolean[] known = new boolean[HockeySim.MAX_PUCKS];
    private int timer = FIRST_DELAY;

    public Bonuses(Random random) {
        this.random = random;
    }

    public static double radius(TableSpec spec) {
        return spec.puckRadius() * 1.5;
    }

    public void clear(HockeySim sim) {
        type = null;
        timer = FIRST_DELAY;
        Arrays.fill(effects, 0);
        Arrays.fill(known, false);
        sim.applyEffects(effects);
    }

    /** Après un but, le feu s'éteint ; les avantages d'équipe continuent. */
    public void onGoal(HockeySim sim) {
        effects[FIRE] = 0;
        Arrays.fill(known, false);
        sim.applyEffects(effects);
    }

    /**
     * À appeler après chaque tick de physique.
     *
     * @return le bonus qui vient d'être ramassé, ou null
     */
    public BonusType tick(HockeySim sim) {
        for (int i = 0; i < EFFECTS; i++) {
            if (effects[i] > 0) effects[i]--;
        }

        BonusType picked = null;
        if (type == null) {
            if (--timer <= 0) spawn(sim);
        } else {
            for (int p = 0; p < HockeySim.MAX_PUCKS && picked == null; p++) {
                HockeySim.Puck puck = sim.pucks[p];
                // Un palet que personne n'a encore touché ne ramasse rien.
                if (puck.active && puck.lastTeam >= 0 && passedOver(p, puck, sim.spec)) {
                    picked = type;
                    activate(sim, puck);
                }
            }
            if (picked != null || --timer <= 0) {
                type = null;
                timer = MIN_DELAY + random.nextInt(MAX_DELAY - MIN_DELAY);
            }
        }

        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) {
            known[p] = sim.pucks[p].active;
            lastX[p] = sim.pucks[p].x;
            lastY[p] = sim.pucks[p].y;
        }
        sim.applyEffects(effects);
        return picked;
    }

    private void spawn(HockeySim sim) {
        BonusType[] all = BonusType.values();
        do {
            type = all[random.nextInt(all.length)];
        } while (type == BonusType.DOUBLE && sim.activePucks() > 1);
        // Plutôt vers le milieu, pour qu'aucun camp ne soit avantagé.
        x = (random.nextDouble() * 2 - 1) * sim.spec.halfLength() * 0.35;
        y = (random.nextDouble() * 2 - 1) * sim.spec.halfWidth() * 0.70;
        timer = LIFETIME;
    }

    /** Teste tout le trajet du tick, sinon un palet rapide sauterait par-dessus. */
    private boolean passedOver(int p, HockeySim.Puck puck, TableSpec spec) {
        double ax = known[p] ? lastX[p] : puck.x;
        double ay = known[p] ? lastY[p] : puck.y;
        double dx = puck.x - ax;
        double dy = puck.y - ay;
        double len2 = dx * dx + dy * dy;
        double t = len2 < 1e-9 ? 0 : HockeySim.clamp(((x - ax) * dx + (y - ay) * dy) / len2, 0, 1);
        return Math.hypot(ax + dx * t - x, ay + dy * t - y) < radius(spec) + spec.puckRadius();
    }

    private void activate(HockeySim sim, HockeySim.Puck puck) {
        switch (type) {
            case SHRINK -> effects[SHRINK_0 + puck.lastTeam] = type.duration;
            case GIANT -> effects[GIANT_0 + puck.lastTeam] = type.duration;
            case FIRE -> {
                effects[FIRE] = type.duration;
                puck.vx *= 1.5;
                puck.vy *= 1.5;
            }
            case DOUBLE -> sim.addPuck(x, y, -puck.vx, puck.vy, puck.lastTeam);
        }
    }
}
