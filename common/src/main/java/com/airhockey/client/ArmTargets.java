package com.airhockey.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Mallet que tient chaque joueur assis, rempli par le rendu des tables et lu par celui des joueurs. */
public final class ArmTargets {
    /** Sans nouvelles de la table pendant ce temps, en secondes, le bras retombe. */
    private static final double TIMEOUT = 0.25;

    private record Target(Vec3 position, double time) {}

    private static final Map<Integer, Target> TARGETS = new HashMap<>();

    private ArmTargets() {}

    static void hold(int playerId, Vec3 mallet) {
        TARGETS.put(playerId, new Target(mallet, AirHockeyClient.now()));
    }

    public static @Nullable Vec3 get(int playerId) {
        if (TARGETS.isEmpty()) return null;
        Target target = TARGETS.get(playerId);
        if (target == null) return null;
        if (AirHockeyClient.now() - target.time() > TIMEOUT) {
            TARGETS.remove(playerId);
            return null;
        }
        return target.position();
    }
}
