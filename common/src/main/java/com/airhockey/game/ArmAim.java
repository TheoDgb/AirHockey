package com.airhockey.game;

/** Rotation du bras droit d'un joueur pour qu'il pointe vers un endroit du monde. */
public final class ArmAim {
    // Épaule du modèle de joueur, une fois à l'échelle du jeu (0,9375).
    private static final double SHOULDER_HEIGHT = 22 / 16.0 * 0.9375;
    private static final double SHOULDER_SIDE = 5 / 16.0 * 0.9375;
    /** Un bras ne passe pas dans le dos. */
    private static final double MAX_TURN = Math.toRadians(80);

    private ArmAim() {}

    /**
     * @param x,y,z pieds du joueur
     * @param bodyYaw orientation du corps, en degrés
     * @return {xRot, yRot} en radians, comme les attend le modèle
     */
    public static float[] aim(double x, double y, double z, double bodyYaw, double targetX, double targetY, double targetZ) {
        double yaw = Math.toRadians(bodyYaw);
        double forwardX = -Math.sin(yaw), forwardZ = Math.cos(yaw);
        double rightX = -Math.cos(yaw), rightZ = -Math.sin(yaw);
        double dx = targetX - x - rightX * SHOULDER_SIDE;
        double dy = targetY - y - SHOULDER_HEIGHT;
        double dz = targetZ - z - rightZ * SHOULDER_SIDE;
        double forward = dx * forwardX + dz * forwardZ;
        double right = dx * rightX + dz * rightZ;
        double turn = HockeySim.clamp(Math.atan2(right, forward), -MAX_TURN, MAX_TURN);
        double down = Math.atan2(-dy, Math.hypot(forward, right));
        return new float[] {(float) (-Math.PI / 2 + down), (float) turn};
    }
}
