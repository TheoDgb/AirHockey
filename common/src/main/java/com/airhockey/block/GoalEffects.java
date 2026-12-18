package com.airhockey.block;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Feu d'artifice de particules au moment du but, différent pour chaque skin. */
final class GoalEffects {
    private GoalEffects() {}

    static void burst(ServerLevel level, TableSkin skin, Vec3 at) {
        switch (skin) {
            case CLASSIC -> send(level, ParticleTypes.FIREWORK, at, 25, 0.10, 0.08);
            case NEON -> {
                send(level, ParticleTypes.ELECTRIC_SPARK, at, 45, 0.15, 0.6);
                send(level, ParticleTypes.END_ROD, at, 15, 0.10, 0.10);
            }
            case TAVERN -> {
                send(level, ParticleTypes.NOTE, at.add(0, 0.3, 0), 8, 0.35, 1.0);
                send(level, ParticleTypes.HAPPY_VILLAGER, at, 15, 0.30, 0.0);
            }
            case NETHER -> {
                send(level, ParticleTypes.FLAME, at, 35, 0.12, 0.08);
                send(level, ParticleTypes.LAVA, at, 8, 0.10, 0.0);
            }
            case CHERRY -> send(level, ParticleTypes.CHERRY_LEAVES, at.add(0, 0.9, 0), 40, 0.45, 0.0);
            case END -> {
                send(level, ParticleTypes.REVERSE_PORTAL, at, 60, 0.10, 0.12);
                send(level, ParticleTypes.END_ROD, at, 10, 0.10, 0.06);
            }
        }
    }

    private static void send(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
        level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, speed);
    }
}
