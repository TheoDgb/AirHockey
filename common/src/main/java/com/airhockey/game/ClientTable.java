package com.airhockey.game;

/**
 * Vue de la partie chez un client. Le serveur n'envoie que 20 états par seconde : entre deux,
 * on rejoue la même physique à chaque image. Le mallet local répond donc immédiatement,
 * et les écarts avec le serveur sont rattrapés en douceur.
 */
public final class ClientTable {
    private static final double MAX_LEAD = 0.25;
    private static final double LEAD_FULL = 0.7;
    private static final double LEAD_NONE = 1.7;
    private static final double HIT_PATIENCE = 0.5;
    /** Vitesse de rattrapage d'un écart avec le serveur. Plus haut = plus précis, mais plus saccadé avec du ping. */
    private static final double CATCH_UP = 9;
    /** Au-delà de cet écart, en blocs, on téléporte au lieu de faire glisser. */
    private static final double MAX_GLIDE = 4;

    private final TableSpec spec;
    private final int seats;
    private final HockeySim sim;
    private final HockeySim scratch;
    private TableState state;

    /** Place du joueur local, ou -1 s'il est simple spectateur. */
    private int localSeat = -1;
    private int nextSeq = 1;
    private final double[] sentAt = new double[64];
    private double roundTrip = 0.05;

    private final PuckView[] views = {new PuckView(), new PuckView()};

    // ---- Traînée : dernières positions affichées de chaque palet, la plus récente en tête ----
    public static final int TRAIL_POINTS = 18;
    private static final double TRAIL_TIME = 0.16;
    private static final double TRAIL_MIN_SPEED = 2.0;
    private static final double TRAIL_FULL_SPEED = 5.0;

    /** Ce qu'il faut en plus de la physique pour afficher un palet proprement. */
    private static final class PuckView {
        /** Mouvement de mallet avec lequel on l'a frappé, tant que le serveur ne l'a pas traité. */
        int pendingHitSeq = -1;
        double pendingHitTime;
        /** Écart encore à rattraper entre la position affichée et la position calculée. */
        double errX, errY;
        final double[] trailX = new double[TRAIL_POINTS];
        final double[] trailY = new double[TRAIL_POINTS];
        final double[] trailTime = new double[TRAIL_POINTS];
        final double[] trailWidth = new double[TRAIL_POINTS];
        int trailSize;
    }

    private double lastFrame = Double.NaN;

    public ClientTable(TableSpec spec) {
        this.spec = spec;
        seats = spec.seats();
        sim = new HockeySim(spec);
        scratch = new HockeySim(spec);
        state = TableState.empty(spec);
        sim.contactSmoothing = 0.03;
    }

    public TableState state() {
        return state;
    }

    public int localSeat() {
        return localSeat;
    }

    public void sit(int seat) {
        localSeat = seat;
        for (PuckView view : views) view.pendingHitSeq = -1;
        nextSeq = 1;
        java.util.Arrays.fill(sentAt, 0);
        roundTrip = 0.05;
    }

    public void leave() {
        localSeat = -1;
    }

    public void aimLocal(double x, double y) {
        if (localSeat >= 0) sim.setTarget(localSeat, x, y);
    }

    public double localTargetX() {
        return sim.targetX[Math.max(0, localSeat)];
    }

    public double localTargetY() {
        return sim.targetY[Math.max(0, localSeat)];
    }

    /** Numérote le mouvement qui part au serveur. */
    public int nextSequence(double now) {
        sentAt[nextSeq & 63] = now;
        return nextSeq++;
    }

    /** Nouvel état reçu du serveur. Les temps sont en secondes. */
    public void receive(TableState next, double now) {
        if (next.seats() != seats) return;
        frame(now);
        TableState previous = state;
        state = next;
        sim.applyEffects(next.effects());
        scratch.applyEffects(next.effects());

        for (int s = 0; s < seats; s++) {
            if (s != localSeat) sim.setTarget(s, next.mallets()[s * 2], next.mallets()[s * 2 + 1]);
        }
        if (localSeat >= 0) {
            int ack = next.acks()[localSeat];
            if (ack > 0 && nextSeq - ack < 64 && ack < nextSeq) {
                double measured = HockeySim.clamp(now - sentAt[ack & 63], 0, 1);
                roundTrip += (measured - roundTrip) * 0.15;
            }
        }
        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) receivePuck(p, next, previous.phase() != next.phase(), now);
    }

    private void receivePuck(int p, TableState next, boolean newPhase, double now) {
        HockeySim.Puck puck = sim.pucks[p];
        PuckView view = views[p];
        boolean playing = next.phase() == TableState.PLAYING;
        boolean appears = !puck.active;

        if ((next.activePucks() >> p & 1) == 0) {
            puck.active = false;
            view.pendingHitSeq = -1;
            return;
        }

        float px = next.pucks()[p * 4];
        float py = next.pucks()[p * 4 + 1];
        double lead = 0;
        if (localSeat >= 0) {
            // Anticiper n'est utile que si le palet est à notre portée. Loin de nous, on l'affiche tel que
            // le serveur l'annonce : les frappes des autres joueurs ne provoquent alors aucun saut.
            double distance = Math.hypot(px - sim.malletX[localSeat], py - sim.malletY[localSeat]);
            double near = HockeySim.clamp((LEAD_NONE - distance) / (LEAD_NONE - LEAD_FULL), 0, 1);
            lead = Math.min(roundTrip, MAX_LEAD) * near;

            // On vient de le frapper : le serveur ne le sait pas encore, sa position est périmée.
            boolean waiting = view.pendingHitSeq > next.acks()[localSeat] && now - view.pendingHitTime < HIT_PATIENCE;
            if (waiting && playing) return;
            view.pendingHitSeq = -1;
        }

        double oldX = puckX(p);
        double oldY = puckY(p);
        HockeySim.Puck source = scratch.pucks[p];
        source.x = px;
        source.y = py;
        source.vx = next.pucks()[p * 4 + 2];
        source.vy = next.pucks()[p * 4 + 3];
        source.lastTeam = next.lastTeams()[p];
        source.active = true;
        if (playing && lead > 0) {
            // On avance le palet du temps de trajet réseau, pour le voir là où notre coup le trouvera.
            scratch.pucks[1 - p].active = false;
            for (int s = 0; s < seats; s++) {
                boolean local = s == localSeat;
                scratch.malletX[s] = scratch.targetX[s] = local ? sim.malletX[s] : next.mallets()[s * 2];
                scratch.malletY[s] = scratch.targetY[s] = local ? sim.malletY[s] : next.mallets()[s * 2 + 1];
            }
            scratch.advance(lead, true);
        }
        puck.x = source.x;
        puck.y = source.y;
        puck.vx = source.vx;
        puck.vy = source.vy;
        puck.lastTeam = source.lastTeam;
        puck.active = source.active;

        view.errX = oldX - puck.x;
        view.errY = oldY - puck.y;
        if (appears || newPhase || Math.hypot(view.errX, view.errY) > MAX_GLIDE) view.errX = view.errY = 0;
        if (appears) view.trailSize = 0;
    }

    /** À appeler à chaque image ; sans effet si elle a déjà été calculée. */
    public void frame(double now) {
        if (Double.isNaN(lastFrame) || now < lastFrame) lastFrame = now;
        double dt = Math.min(now - lastFrame, 0.1);
        if (dt <= 0) return;
        lastFrame = now;

        boolean playing = state.phase() == TableState.PLAYING;

        // Les mallets des autres glissent vers leur dernière position connue au lieu de sauter.
        double[] keepX = sim.targetX.clone();
        double[] keepY = sim.targetY.clone();
        double ease = 1 - Math.exp(-28 * dt);
        for (int s = 0; s < seats; s++) {
            if (s == localSeat) continue;
            sim.targetX[s] = sim.malletX[s] + (keepX[s] - sim.malletX[s]) * ease;
            sim.targetY[s] = sim.malletY[s] + (keepY[s] - sim.malletY[s]) * ease;
        }
        sim.advance(dt, playing);
        for (int s = 0; s < seats; s++) {
            sim.targetX[s] = keepX[s];
            sim.targetY[s] = keepY[s];
        }

        double decay = Math.exp(-CATCH_UP * dt);
        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) {
            PuckView view = views[p];
            if (playing && localSeat >= 0 && sim.pucks[p].malletHit[localSeat] > 0.05) {
                view.pendingHitSeq = nextSeq;
                view.pendingHitTime = now;
            }
            view.errX *= decay;
            view.errY *= decay;
            updateTrail(p, now, playing && sim.pucks[p].active);
        }
    }

    private void updateTrail(int p, double now, boolean moving) {
        PuckView v = views[p];
        if (!moving) {
            v.trailSize = 0;
            return;
        }
        double x = puckX(p);
        double y = puckY(p);
        // Un saut (remise en jeu, correction réseau) ne doit pas dessiner de trait à travers la table.
        if (v.trailSize > 0 && Math.hypot(x - v.trailX[0], y - v.trailY[0]) > 0.9) v.trailSize = 0;
        while (v.trailSize > 0 && now - v.trailTime[v.trailSize - 1] > TRAIL_TIME) v.trailSize--;
        if (v.trailSize > 0 && now - v.trailTime[0] < TRAIL_TIME / (TRAIL_POINTS - 2)) return;

        int keep = Math.min(v.trailSize, TRAIL_POINTS - 1);
        for (double[] values : new double[][] {v.trailX, v.trailY, v.trailTime, v.trailWidth}) {
            System.arraycopy(values, 0, values, 1, keep);
        }
        v.trailX[0] = x;
        v.trailY[0] = y;
        v.trailTime[0] = now;
        v.trailWidth[0] = HockeySim.clamp((sim.pucks[p].speed() - TRAIL_MIN_SPEED) / (TRAIL_FULL_SPEED - TRAIL_MIN_SPEED), 0, 1);
        v.trailSize = keep + 1;
    }

    /**
     * Copie la traînée d'un palet dans out, par triplets x, y, demi-largeur (0 à 1), en partant du palet.
     *
     * @return nombre de points
     */
    public int copyTrail(int p, float[] out) {
        PuckView v = views[p];
        if (v.trailSize < 2) return 0;
        for (int i = 0; i < v.trailSize; i++) {
            double age = HockeySim.clamp((lastFrame - v.trailTime[i]) / TRAIL_TIME, 0, 1);
            // Le premier point suit exactement le palet affiché.
            out[i * 3] = (float) (i == 0 ? puckX(p) : v.trailX[i]);
            out[i * 3 + 1] = (float) (i == 0 ? puckY(p) : v.trailY[i]);
            out[i * 3 + 2] = (float) (v.trailWidth[i] * (1 - age));
        }
        return v.trailSize;
    }

    /** Dernier camp à avoir touché ce palet, ou -1. */
    public int lastTeam(int p) {
        return sim.pucks[p].lastTeam;
    }

    public boolean puckVisible(int p) {
        return sim.pucks[p].active && state.phase() != TableState.GOAL;
    }

    public double puckX(int p) {
        return sim.pucks[p].x + views[p].errX;
    }

    public double puckY(int p) {
        double limit = spec.halfWidth() - spec.puckRadius();
        return HockeySim.clamp(sim.pucks[p].y + views[p].errY, -limit, limit);
    }

    public double malletRadius(int seat) {
        return sim.malletRadius(seat);
    }

    public double malletX(int seat) {
        return sim.malletX[seat];
    }

    public double malletY(int seat) {
        return sim.malletY[seat];
    }
}
