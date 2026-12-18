package com.airhockey.game;

/**
 * Joueur automatique : adversaire d'entraînement, ou coéquipier pour compléter une équipe.
 * À deux, chacun s'occupe de sa moitié de camp et couvre le but quand le palet est chez l'autre.
 * Les réglages de chaque niveau sont dans {@link BotLevel}.
 */
public final class HockeyBot {
    private HockeyBot() {}

    public static void think(HockeySim sim, int seat, double dt, int tick, BotLevel level) {
        TableSpec spec = sim.spec;
        double scale = spec.puckMaxSpeed() / TableSpec.DUEL.puckMaxSpeed();
        // On raisonne comme si le bot défendait toujours x positif.
        double sign = TableSpec.team(seat) == 1 ? 1 : -1;
        HockeySim.Puck puck = mostUrgent(sim, seat, sign);
        double px = puck.x * sign;
        double vx = puck.vx * sign;
        double mx = sim.malletX[seat] * sign;
        double my = sim.malletY[seat];

        boolean alone = spec.teamSize() == 1;
        boolean myLane = alone || (seat < 2 ? puck.y <= 0 : puck.y > 0);

        double goal = sim.goalHalf(TableSpec.team(seat));
        double goalX = spec.halfLength() * 0.80;
        double defendY = puck.y;
        if (level.anticipates && vx > 0.8 && px < goalX) {
            defendY = arrivalY(spec, puck.y, puck.vy, (goalX - px) / vx) * 1.4;
        }
        double goalY = HockeySim.clamp(defendY * 0.55, -goal, goal);
        double speed = level.speed * scale;

        if (!myLane) {
            // Le palet est chez le coéquipier : on garde l'autre moitié du but.
            goalX = spec.halfLength() * 0.86;
            goalY = spec.homeY(seat) * 0.5;
        } else if (px > mx - 0.02 && px > 0) {
            // Le palet est passé derrière : on se replie en le contournant.
            goalX = spec.halfLength();
            goalY = puck.y > 0 ? puck.y - 0.35 : puck.y + 0.35;
        } else if (px > 0.08 && vx < 1.5) {
            // Palet jouable dans notre camp : on frappe, à fond.
            goalX = px - 0.10;
            goalY = puck.y;
            speed = level.strikeSpeed * scale;
        }

        // Petite imprécision « humaine » : sans elle, il renvoie tout parfaitement droit.
        goalY += level.wobble * (0.09 * Math.sin(tick * 0.31 + seat * 2) + 0.05 * Math.sin(tick * 0.83));

        double dx = goalX - mx;
        double dy = goalY - my;
        double d = Math.hypot(dx, dy);
        double max = speed * dt;
        if (d > max) {
            dx *= max / d;
            dy *= max / d;
        }
        sim.setTarget(seat, (mx + dx) * sign, my + dy);
    }

    /** Le palet le plus menaçant : proche de notre but ou lancé vers lui, et de préférence dans notre couloir. */
    private static HockeySim.Puck mostUrgent(HockeySim sim, int seat, double sign) {
        HockeySim.Puck best = sim.pucks[0];
        double bestScore = Double.NEGATIVE_INFINITY;
        for (HockeySim.Puck puck : sim.pucks) {
            if (!puck.active) continue;
            double score = puck.x * sign + 0.3 * puck.vx * sign;
            if (sim.spec.teamSize() > 1 && (seat < 2) == (puck.y <= 0)) score += 1;
            if (score > bestScore) {
                bestScore = score;
                best = puck;
            }
        }
        return best;
    }

    /** Position en y du palet dans « time » secondes, en repliant la trajectoire sur les bandes. */
    private static double arrivalY(TableSpec spec, double y, double vy, double time) {
        double limit = spec.halfWidth() - spec.puckRadius();
        double span = 4 * limit;
        double folded = y + vy * time + limit;
        folded -= span * Math.floor(folded / span);
        return (folded <= 2 * limit ? folded : span - folded) - limit;
    }
}
