package com.airhockey.client;

import com.airhockey.game.BonusType;

/** Petites formes générées par le code. Chaque face est émise en sens direct vue de l'extérieur. */
public final class Shapes3D {
    @FunctionalInterface
    public interface Sink {
        void vertex(float x, float y, float z, float nx, float ny, float nz, int color);
    }

    private static final int SEGMENTS = 24;
    private static final float[] COS = new float[SEGMENTS + 1];
    private static final float[] SIN = new float[SEGMENTS + 1];

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            COS[i] = (float) Math.cos(2 * Math.PI * i / SEGMENTS);
            SIN[i] = (float) Math.sin(2 * Math.PI * i / SEGMENTS);
        }
    }

    private Shapes3D() {}

    /** Tronc de cône vertical fermé sur le dessus : rayon r0 en y0, r1 en y1. */
    public static void cone(Sink out, float cx, float cz, float r0, float y0, float r1, float y1, int color) {
        float slope = (r0 - r1) / Math.max(1e-4F, y1 - y0);
        float len = (float) Math.sqrt(1 + slope * slope);
        for (int i = 0; i < SEGMENTS; i++) {
            int j = i + 1;
            side(out, cx, cz, r0, y0, i, slope, len, color);
            side(out, cx, cz, r1, y1, i, slope, len, color);
            side(out, cx, cz, r1, y1, j, slope, len, color);
            side(out, cx, cz, r0, y0, j, slope, len, color);
        }
        // Dessus : un quadrilatère pour deux segments.
        for (int i = 0; i < SEGMENTS; i += 2) {
            out.vertex(cx, y1, cz, 0, 1, 0, color);
            top(out, cx, cz, r1, y1, i + 2, color);
            top(out, cx, cz, r1, y1, i + 1, color);
            top(out, cx, cz, r1, y1, i, color);
        }
    }

    /** Couleur selon la position autour de l'axe, de 0 à 1. */
    @FunctionalInterface
    public interface Paint {
        int at(float turn);
    }

    /** Flanc d'un tronc de cône, peint segment par segment. Sans dessus. */
    public static void painted(Sink out, float cx, float cz, float r0, float y0, float r1, float y1, Paint paint) {
        float slope = (r0 - r1) / Math.max(1e-4F, y1 - y0);
        float len = (float) Math.sqrt(1 + slope * slope);
        for (int i = 0; i < SEGMENTS; i++) {
            int color = paint.at((i + 0.5F) / SEGMENTS);
            side(out, cx, cz, r0, y0, i, slope, len, color);
            side(out, cx, cz, r1, y1, i, slope, len, color);
            side(out, cx, cz, r1, y1, i + 1, slope, len, color);
            side(out, cx, cz, r0, y0, i + 1, slope, len, color);
        }
    }

    private static void side(Sink out, float cx, float cz, float r, float y, int i, float slope, float len, int color) {
        out.vertex(cx + r * COS[i], y, cz + r * SIN[i], COS[i] / len, slope / len, SIN[i] / len, color);
    }

    private static void top(Sink out, float cx, float cz, float r, float y, int i, int color) {
        out.vertex(cx + r * COS[i], y, cz + r * SIN[i], 0, 1, 0, color);
    }

    /**
     * Ruban plat posé sur la table. Points par triplets x, z, demi-largeur ; toutes les faces regardent vers le haut.
     */
    public static void ribbon(Sink out, float[] points, int count, float y, int color) {
        for (int i = 0; i + 1 < count; i++) {
            float x0 = points[i * 3], z0 = points[i * 3 + 1], w0 = points[i * 3 + 2];
            float x1 = points[i * 3 + 3], z1 = points[i * 3 + 4], w1 = points[i * 3 + 5];
            float dx = x1 - x0;
            float dz = z1 - z0;
            float len = (float) Math.sqrt(dx * dx + dz * dz);
            if (len < 1e-4F || w0 + w1 < 1e-4F) continue;
            float px = -dz / len;
            float pz = dx / len;
            out.vertex(x0 - px * w0, y, z0 - pz * w0, 0, 1, 0, color);
            out.vertex(x0 + px * w0, y, z0 + pz * w0, 0, 1, 0, color);
            out.vertex(x1 + px * w1, y, z1 + pz * w1, 0, 1, 0, color);
            out.vertex(x1 - px * w1, y, z1 - pz * w1, 0, 1, 0, color);
        }
    }

    /** Pavé droit. Le dessous n'est pas dessiné : il est toujours posé sur la table. */
    public static void box(Sink out, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        quad(out, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, c);
        quad(out, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, c);
        quad(out, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, c);
        quad(out, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, c);
        quad(out, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, c);
    }

    private static void quad(Sink out, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
            float dx, float dy, float dz, float nx, float ny, float nz, int color) {
        out.vertex(ax, ay, az, nx, ny, nz, color);
        out.vertex(bx, by, bz, nx, ny, nz, color);
        out.vertex(cx, cy, cz, nx, ny, nz, color);
        out.vertex(dx, dy, dz, nx, ny, nz, color);
    }

    /** Pastille de bonus : un disque lumineux et un petit symbole en relief. */
    public static void bonus(Sink out, BonusType type, float x, float z, float radius, float time) {
        int color = switch (type) {
            case SHRINK -> 0xFF3FD873;
            case GIANT -> 0xFFB066FF;
            case FIRE -> 0xFFFF7A1A;
            case DOUBLE -> 0xFF35C8FF;
        };
        float pulse = 1 + 0.08F * (float) Math.sin(time * 5);
        float u = radius / 0.135F;
        cone(out, x, z, radius * pulse, 0.002F, radius * pulse, 0.008F, color);
        cone(out, x, z, radius * 0.82F, 0.008F, radius * 0.82F, 0.010F, 0xFF14161C);
        float lift = 0.012F + 0.010F * u * (1 + (float) Math.sin(time * 3));
        switch (type) {
            // Deux blocs qui se resserrent
            case SHRINK -> {
                float gap = (0.030F + 0.012F * (float) Math.sin(time * 4)) * u;
                box(out, x - gap - 0.035F * u, lift, z - 0.05F * u, x - gap, lift + 0.06F * u, z + 0.05F * u, color);
                box(out, x + gap, lift, z - 0.05F * u, x + gap + 0.035F * u, lift + 0.06F * u, z + 0.05F * u, color);
            }
            // Un mallet miniature
            case GIANT -> {
                cone(out, x, z, 0.075F * u, lift, 0.075F * u, lift + 0.028F * u, color);
                cone(out, x, z, 0.032F * u, lift + 0.028F * u, 0.024F * u, lift + 0.085F * u, 0xFFE2C8FF);
            }
            // Une flamme
            case FIRE -> {
                cone(out, x, z, 0.035F * u, lift, 0.060F * u, lift + 0.030F * u, color);
                cone(out, x, z, 0.060F * u, lift + 0.030F * u, 0.005F * u, lift + 0.120F * u, 0xFFFFC83A);
            }
            // Deux palets
            case DOUBLE -> {
                cone(out, x - 0.042F * u, z, 0.038F * u, lift, 0.038F * u, lift + 0.022F * u, color);
                cone(out, x + 0.042F * u, z, 0.038F * u, lift, 0.038F * u, lift + 0.022F * u, 0xFFFFFFFF);
            }
        }
    }

    /** Le socle est dessiné dans out, le décor (épaule et poignée) dans decor, qui peut être lumineux. */
    public static void mallet(Sink out, Sink decor, float x, float z, float radius, int base, int knob, Paint shoulder) {
        float h = radius / 0.13F;
        cone(out, x, z, radius, 0.004F, radius, 0.045F * h, base);
        // Couronne plate au pied de la poignée, puis l'épaule peinte par-dessus.
        cone(out, x, z, radius * 0.50F, 0.045F * h, radius * 0.50F, 0.065F * h, base);
        painted(decor, x, z, radius * 0.88F, 0.045F * h, radius * 0.50F, 0.065F * h, shoulder);
        cone(decor, x, z, radius * 0.42F, 0.065F * h, radius * 0.36F, 0.13F * h, knob);
        cone(decor, x, z, radius * 0.36F, 0.13F * h, radius * 0.20F, 0.15F * h, knob);
    }

    public static void puck(Sink out, float x, float z, float radius, int edge, int top) {
        cone(out, x, z, radius, 0.004F, radius, 0.030F, edge);
        cone(out, x, z, radius * 0.72F, 0.030F, radius * 0.72F, 0.034F, top);
    }
}
