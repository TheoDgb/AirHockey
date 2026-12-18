package com.airhockey.game;

/**
 * Physique 2D du air hockey, totalement indépendante de Minecraft.
 *
 * <p>Repère : origine au centre de la table, x dans la longueur, y dans la largeur, en blocs.
 * Le camp 0 défend x négatif, le camp 1 défend x positif. Voir {@link TableSpec} pour les places.
 */
public final class HockeySim {
    // ---- Réglages de sensation : c'est ici qu'il faut jouer ! (tailles et vitesse du palet : TableSpec) ----
    /** Vitesse maximale d'un mallet, en blocs/seconde. */
    public static final double MALLET_MAX_SPEED = 14.0;
    /** Frottement : plus c'est grand, plus le palet ralentit vite. */
    public static final double FRICTION = 0.22;
    /** Énergie conservée sur une bande (1 = rebond parfait). */
    public static final double WALL_BOUNCE = 0.90;
    /** Énergie conservée sur un mallet. */
    public static final double MALLET_BOUNCE = 0.80;

    // ---- Effets des bonus ----
    public static final double SHRINK_FACTOR = 0.55;
    public static final double GIANT_FACTOR = 1.6;
    public static final double FIRE_SPEED = 1.5;
    private static final double FIRE_FRICTION = 0.05;
    private static final double FIRE_BOUNCE = 0.98;

    private static final double MAX_STEP = 0.0025;
    public static final int MAX_PUCKS = 2;

    /** Un palet, et ce qui lui est arrivé pendant le dernier appel à advance(). */
    public static final class Puck {
        public double x, y, vx, vy;
        public boolean active;
        /** Dernier camp à l'avoir touché, ou -1. */
        public int lastTeam = -1;

        /** Violence du plus gros rebond sur une bande (0 = aucun). */
        public double wallHit;
        /** Violence du plus gros choc avec chaque mallet (0 = aucun). */
        public final double[] malletHit = new double[TableSpec.MAX_SEATS];
        /** Camp qui vient d'ENCAISSER un but avec ce palet, ou -1. Le palet quitte alors le jeu. */
        public int goalAgainst = -1;

        public double speed() {
            return Math.hypot(vx, vy);
        }

        public double hardestHit() {
            double max = 0;
            for (double hit : malletHit) max = Math.max(max, hit);
            return max;
        }

        private void clearEvents() {
            wallHit = 0;
            java.util.Arrays.fill(malletHit, 0);
            goalAgainst = -1;
        }
    }

    public final TableSpec spec;
    private final int seats;
    private final double halfLength, halfWidth, puckR;
    private final double[] goalHalf = new double[2];
    private final double[] malletR = new double[2];
    private boolean fire;

    public final Puck[] pucks = {new Puck(), new Puck()};
    public final double[] malletX = new double[TableSpec.MAX_SEATS];
    public final double[] malletY = new double[TableSpec.MAX_SEATS];
    public final double[] targetX = new double[TableSpec.MAX_SEATS];
    public final double[] targetY = new double[TableSpec.MAX_SEATS];

    /**
     * Lissage (en secondes) de la vitesse transmise au palet. 0 côté serveur, où un pas dure un tick
     * entier ; utile côté client, où la souris avance par à-coups d'une image à l'autre.
     */
    public double contactSmoothing;
    private final double[] contactVx = new double[TableSpec.MAX_SEATS];
    private final double[] contactVy = new double[TableSpec.MAX_SEATS];

    public HockeySim(TableSpec spec) {
        this.spec = spec;
        seats = spec.seats();
        halfLength = spec.halfLength();
        halfWidth = spec.halfWidth();
        puckR = spec.puckRadius();
        applyEffects(new int[Bonuses.EFFECTS]);
        resetMallets();
        placePuck(-1);
    }

    public void resetMallets() {
        for (int s = 0; s < seats; s++) {
            malletX[s] = targetX[s] = spec.homeX(s);
            malletY[s] = targetY[s] = spec.homeY(s);
        }
    }

    /** Remet un seul palet, immobile : au centre (side = -1) ou devant le camp donné. */
    public void placePuck(int side) {
        Puck puck = pucks[0];
        puck.x = side < 0 ? 0 : spec.homeX(side) * 0.45;
        puck.y = puck.vx = puck.vy = 0;
        puck.active = true;
        puck.lastTeam = -1;
        pucks[1].active = false;
    }

    /** Ajoute un palet s'il reste de la place. */
    public void addPuck(double x, double y, double vx, double vy, int team) {
        for (Puck puck : pucks) {
            if (puck.active) continue;
            puck.x = x;
            puck.y = y;
            puck.vx = vx;
            puck.vy = vy;
            puck.lastTeam = team;
            puck.active = true;
            puck.clearEvents();
            return;
        }
    }

    public int activePucks() {
        return (pucks[0].active ? 1 : 0) + (pucks[1].active ? 1 : 0);
    }

    /** Applique les bonus en cours, au format de {@link Bonuses#effects}. */
    public void applyEffects(int[] effects) {
        for (int team = 0; team < 2; team++) {
            goalHalf[team] = spec.goalHalf() * (effects[Bonuses.SHRINK_0 + team] > 0 ? SHRINK_FACTOR : 1);
            malletR[team] = spec.malletRadius() * (effects[Bonuses.GIANT_0 + team] > 0 ? GIANT_FACTOR : 1);
        }
        fire = effects[Bonuses.FIRE] > 0;
    }

    public double goalHalf(int team) {
        return goalHalf[team];
    }

    public double malletRadius(int seat) {
        return malletR[TableSpec.team(seat)];
    }

    public double clampMalletX(int seat, double x) {
        double radius = malletRadius(seat);
        double far = halfLength - radius;
        return TableSpec.team(seat) == 0 ? clamp(x, -far, -radius) : clamp(x, radius, far);
    }

    public double clampMalletY(int seat, double y) {
        double far = halfWidth - malletRadius(seat);
        return clamp(y, -far, far);
    }

    public void setTarget(int seat, double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) return;
        targetX[seat] = clampMalletX(seat, x);
        targetY[seat] = clampMalletY(seat, y);
    }

    /**
     * Avance la simulation de dt secondes. Chaque mallet rejoint sa cible à vitesse constante
     * pendant dt : c'est cette vitesse qui est transmise au palet.
     *
     * @param pucksMove faux pour ne bouger que les mallets
     */
    public void advance(double dt, boolean pucksMove) {
        for (Puck puck : pucks) puck.clearEvents();
        if (dt <= 0) return;

        double[] vx = new double[TableSpec.MAX_SEATS];
        double[] vy = new double[TableSpec.MAX_SEATS];
        for (int s = 0; s < seats; s++) {
            // La cible est recadrée ici car la taille du mallet a pu changer depuis.
            double dx = clampMalletX(s, targetX[s]) - malletX[s];
            double dy = clampMalletY(s, targetY[s]) - malletY[s];
            double speed = Math.hypot(dx, dy) / dt;
            double k = speed > MALLET_MAX_SPEED ? MALLET_MAX_SPEED / speed : 1;
            vx[s] = dx / dt * k;
            vy[s] = dy / dt * k;
            double blend = contactSmoothing <= 0 ? 1 : 1 - Math.exp(-dt / contactSmoothing);
            contactVx[s] += (vx[s] - contactVx[s]) * blend;
            contactVy[s] += (vy[s] - contactVy[s]) * blend;
        }

        int steps = Math.max(1, (int) Math.ceil(dt / MAX_STEP));
        double h = dt / steps;
        double drag = Math.exp(-(fire ? FIRE_FRICTION : FRICTION) * h);
        for (int i = 0; i < steps; i++) {
            for (int s = 0; s < seats; s++) {
                malletX[s] = clampMalletX(s, malletX[s] + vx[s] * h);
                malletY[s] = clampMalletY(s, malletY[s] + vy[s] * h);
            }
            if (seats > 2) {
                // Plusieurs passes, utiles quand l'un des deux est contre une bande.
                for (int pass = 0; pass < 3; pass++) {
                    separateMates(0);
                    separateMates(1);
                }
            }
            if (!pucksMove) continue;
            if (pucks[0].active && pucks[1].active) collidePucks();
            for (Puck puck : pucks) {
                if (puck.active) movePuck(puck, h, drag);
            }
        }
    }

    private void movePuck(Puck puck, double h, double drag) {
        puck.x += puck.vx * h;
        puck.y += puck.vy * h;
        puck.vx *= drag;
        puck.vy *= drag;

        // Quelques passes pour régler les cas coincés entre un mallet et une bande.
        for (int pass = 0; pass < 4; pass++) {
            boolean touched = false;
            for (int s = 0; s < seats; s++) touched |= collideMallet(puck, s, contactVx[s], contactVy[s]);
            touched |= collideWalls(puck);
            if (!touched) break;
        }
        for (int s = 0; s < seats; s++) blockMallet(puck, s);
        limitSpeed(puck);

        if (puck.x < -halfLength - puckR) puck.goalAgainst = 0;
        else if (puck.x > halfLength + puckR) puck.goalAgainst = 1;
        if (puck.goalAgainst >= 0) puck.active = false;
    }

    /** Choc élastique entre deux palets de même masse : ils échangent leur vitesse selon l'axe du choc. */
    private void collidePucks() {
        Puck a = pucks[0];
        Puck b = pucks[1];
        double dx = b.x - a.x;
        double dy = b.y - a.y;
        double d = Math.hypot(dx, dy);
        if (d >= 2 * puckR) return;
        if (d < 1e-6) {
            dx = 0;
            dy = d = 1e-6;
        }
        double nx = dx / d;
        double ny = dy / d;
        double push = (2 * puckR - d) / 2;
        a.x -= nx * push;
        a.y -= ny * push;
        b.x += nx * push;
        b.y += ny * push;
        double approach = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny;
        if (approach < 0) {
            a.vx += approach * nx;
            a.vy += approach * ny;
            b.vx -= approach * nx;
            b.vy -= approach * ny;
            a.wallHit = Math.max(a.wallHit, -approach);
        }
    }

    private boolean collideMallet(Puck puck, int s, double mvx, double mvy) {
        double dx = puck.x - malletX[s];
        double dy = puck.y - malletY[s];
        double min = puckR + malletRadius(s);
        double d2 = dx * dx + dy * dy;
        if (d2 >= min * min) return false;
        double d = Math.sqrt(d2);
        double nx, ny;
        if (d < 1e-6) {
            nx = TableSpec.team(s) == 0 ? 1 : -1;
            ny = 0;
        } else {
            nx = dx / d;
            ny = dy / d;
        }
        puck.x = malletX[s] + nx * (min + 1e-6);
        puck.y = malletY[s] + ny * (min + 1e-6);
        puck.lastTeam = TableSpec.team(s);

        // Le mallet est tenu par une main : on le traite comme une masse infinie.
        double approach = (puck.vx - mvx) * nx + (puck.vy - mvy) * ny;
        if (approach < 0) {
            puck.vx -= (1 + MALLET_BOUNCE) * approach * nx;
            puck.vy -= (1 + MALLET_BOUNCE) * approach * ny;
            puck.malletHit[s] = Math.max(puck.malletHit[s], -approach);
        }
        return true;
    }

    /** Deux coéquipiers se partagent tout leur camp, mais leurs mallets se repoussent. */
    private void separateMates(int a) {
        int b = a + 2;
        double dx = malletX[b] - malletX[a];
        double dy = malletY[b] - malletY[a];
        double min = 2 * malletRadius(a);
        double d = Math.hypot(dx, dy);
        if (d >= min) return;
        if (d < 1e-6) {
            dx = 0;
            dy = d = 1;
            min += 1;
        }
        double push = (min - d) / 2 / d;
        malletX[a] = clampMalletX(a, malletX[a] - dx * push);
        malletY[a] = clampMalletY(a, malletY[a] - dy * push);
        malletX[b] = clampMalletX(b, malletX[b] + dx * push);
        malletY[b] = clampMalletY(b, malletY[b] + dy * push);
    }

    /** Palet coincé contre une bande : c'est le mallet qui bute dessus, il ne le traverse pas. */
    private void blockMallet(Puck puck, int s) {
        double dx = malletX[s] - puck.x;
        double dy = malletY[s] - puck.y;
        double min = puckR + malletRadius(s);
        double d = Math.hypot(dx, dy);
        if (d >= min || d < 1e-6) return;
        malletX[s] = clampMalletX(s, puck.x + dx / d * min);
        malletY[s] = clampMalletY(s, puck.y + dy / d * min);
    }

    private boolean collideWalls(Puck puck) {
        boolean touched = false;
        double bounce = fire ? FIRE_BOUNCE : WALL_BOUNCE;

        // Grandes bandes
        double limY = halfWidth - puckR;
        if (Math.abs(puck.y) > limY) {
            double side = Math.signum(puck.y);
            puck.y = side * limY;
            if (puck.vy * side > 0) {
                puck.wallHit = Math.max(puck.wallHit, Math.abs(puck.vy));
                puck.vy *= -bounce;
            }
            touched = true;
        }

        double limX = halfLength - puckR;
        if (Math.abs(puck.x) <= limX) return touched;
        double end = Math.signum(puck.x);
        double goal = goalHalf[end < 0 ? 0 : 1];

        if (Math.abs(puck.x) >= halfLength) {
            // Dans la bouche du but : les bords guident le palet.
            double limGoal = goal - puckR;
            if (Math.abs(puck.y) > limGoal) {
                double side = Math.signum(puck.y);
                puck.y = side * limGoal;
                if (puck.vy * side > 0) puck.vy *= -bounce;
                touched = true;
            }
        } else if (Math.abs(puck.y) >= goal) {
            // Petite bande, à côté du but
            puck.x = end * limX;
            if (puck.vx * end > 0) {
                puck.wallHit = Math.max(puck.wallHit, Math.abs(puck.vx));
                puck.vx *= -bounce;
            }
            touched = true;
        } else {
            // Devant l'ouverture : seuls les deux coins (poteaux) peuvent toucher le palet.
            double postY = Math.signum(puck.y) * goal;
            double dx = puck.x - end * halfLength;
            double dy = puck.y - postY;
            double d = Math.hypot(dx, dy);
            if (d < puckR && d > 1e-9) {
                double nx = dx / d;
                double ny = dy / d;
                puck.x += nx * (puckR - d);
                puck.y += ny * (puckR - d);
                double vn = puck.vx * nx + puck.vy * ny;
                if (vn < 0) {
                    puck.vx -= (1 + bounce) * vn * nx;
                    puck.vy -= (1 + bounce) * vn * ny;
                    puck.wallHit = Math.max(puck.wallHit, -vn);
                }
                touched = true;
            }
        }
        return touched;
    }

    private void limitSpeed(Puck puck) {
        double max = spec.puckMaxSpeed() * (fire ? FIRE_SPEED : 1);
        double speed = puck.speed();
        if (speed > max) {
            puck.vx *= max / speed;
            puck.vy *= max / speed;
        }
    }

    public static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : Math.min(v, hi);
    }
}
