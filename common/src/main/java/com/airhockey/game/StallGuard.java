package com.airhockey.game;

/**
 * Repère un palet qui ne va plus nulle part : arrêté hors de portée, ou bloqué entre deux mallets.
 * Seul le déplacement compte, pas les contacts.
 */
public final class StallGuard {
    private static final double SAME_PLACE = 0.25;
    /** 7 secondes, comme dans les règles officielles. */
    private static final int LIMIT = 140;

    private final double[] x = new double[HockeySim.MAX_PUCKS];
    private final double[] y = new double[HockeySim.MAX_PUCKS];
    private final int[] ticks = new int[HockeySim.MAX_PUCKS];

    public void reset() {
        java.util.Arrays.fill(ticks, 0);
    }

    /** À appeler à chaque tick de jeu : remet le palet en jeu si besoin. */
    public void tick(HockeySim sim) {
        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) {
            HockeySim.Puck puck = sim.pucks[p];
            if (!puck.active || Math.hypot(puck.x - x[p], puck.y - y[p]) > SAME_PLACE) {
                x[p] = puck.x;
                y[p] = puck.y;
                ticks[p] = 0;
            } else if (++ticks[p] > LIMIT) {
                ticks[p] = 0;
                if (sim.activePucks() > 1) puck.active = false;
                // Au camp qui n'avait pas le palet, pour ne pas récompenser celui qui le garde.
                else sim.placePuck(puck.x < 0 ? 1 : 0);
                return;
            }
        }
    }
}
