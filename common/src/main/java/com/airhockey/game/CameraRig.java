package com.airhockey.game;

/**
 * Place la caméra au-dessus du camp du joueur et convertit la souris en position sur la table.
 * Coordonnées relatives au centre de la surface de jeu, axes du monde (y vers le haut).
 */
public final class CameraRig {
    /** Inclinaison vers le bas, en degrés (90 = vue de dessus). */
    public static final double PITCH = 58;
    /** Part de l'écran occupée par la table. */
    private static final double FILL = 0.86;

    public final double x, y, z;
    public final float yaw, pitch;
    private final double[] f, r, u;
    private final double tanY, tanX;

    /**
     * @param spec table regardée
     * @param fx,fz direction horizontale dans laquelle regarde le joueur (unitaire)
     * @param fovDegrees champ de vision vertical
     * @param aspect largeur / hauteur de l'écran
     */
    public CameraRig(TableSpec spec, double fx, double fz, double fovDegrees, double aspect) {
        double p = Math.toRadians(PITCH);
        f = new double[] {fx * Math.cos(p), -Math.sin(p), fz * Math.cos(p)};
        r = new double[] {-fz, 0, fx};
        u = cross(r, f);
        tanY = Math.tan(Math.toRadians(fovDegrees) / 2);
        tanX = tanY * aspect;
        yaw = (float) Math.toDegrees(Math.atan2(-fx, fz));
        pitch = (float) PITCH;

        // Recule juste assez pour que toute la table tienne à l'écran, quel que soit le FOV.
        double halfL = spec.halfLength() + 0.125;
        double halfW = spec.halfWidth() + 0.125;
        double dist = 0;
        for (int i = 0; i < 4; i++) {
            double l = (i & 1) == 0 ? halfL : -halfL;
            double w = (i & 2) == 0 ? halfW : -halfW;
            double[] c = {fx * l - fz * w, 0.12, fz * l + fx * w};
            double depth = dot(c, f);
            dist = Math.max(dist, Math.abs(dot(c, r)) / (tanX * FILL) - depth);
            dist = Math.max(dist, Math.abs(dot(c, u)) / (tanY * FILL) - depth);
        }
        x = -f[0] * dist;
        y = -f[1] * dist;
        z = -f[2] * dist;
    }

    /** Point de la surface visé par la souris : {dx, dz}, ou null si le rayon part vers le ciel. */
    public double[] unproject(double mouseX, double mouseY, double width, double height) {
        double nx = (2 * mouseX / width - 1) * tanX;
        double ny = (1 - 2 * mouseY / height) * tanY;
        double dy = f[1] + r[1] * nx + u[1] * ny;
        if (dy > -1e-3) return null;
        double t = -y / dy;
        return new double[] {
            x + t * (f[0] + r[0] * nx + u[0] * ny),
            z + t * (f[2] + r[2] * nx + u[2] * ny)
        };
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
}
