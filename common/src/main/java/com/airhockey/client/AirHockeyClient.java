package com.airhockey.client;

import com.airhockey.block.AirHockeyBlockEntity;
import com.airhockey.block.ScoreboardBlockEntity;
import com.airhockey.game.HockeySim;
import com.airhockey.game.TableState;
import com.airhockey.net.LeaderboardPayload;
import com.airhockey.net.SeatPayload;
import com.airhockey.net.StakesPayload;
import com.airhockey.net.StatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Réception des paquets côté client, commune aux deux loaders. */
public final class AirHockeyClient {
    private AirHockeyClient() {}

    public static double now() {
        return System.nanoTime() * 1e-9;
    }

    static @Nullable AirHockeyBlockEntity table(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return null;
        return minecraft.level.getBlockEntity(pos) instanceof AirHockeyBlockEntity table ? table : null;
    }

    public static void onState(StatePayload payload) {
        AirHockeyBlockEntity table = table(payload.pos());
        if (table == null) return;
        table.client().receive(payload.state(), now());
        AirHum.onState(table);
        if (!ClientOptions.puckEffects()) return;
        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) sparks(table, payload.state(), p);
    }

    /** Étincelles d'un gros choc. Créées ici plutôt que par le serveur, pour que chacun puisse les couper. */
    private static void sparks(AirHockeyBlockEntity table, TableState state, int p) {
        Level level = table.getLevel();
        if (level == null) return;
        Vec3 at = table.toWorld(state.pucks()[p * 4], state.pucks()[p * 4 + 1], 0.06);
        for (int i = 0; i < state.sparks()[p]; i++) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z,
                    level.getRandom().nextGaussian() * 0.15,
                    level.getRandom().nextGaussian() * 0.15,
                    level.getRandom().nextGaussian() * 0.15);
        }
    }

    public static void onStakes(StakesPayload payload) {
        if (Minecraft.getInstance().gui.screen() instanceof AirHockeyScreen screen && screen.isFor(payload.pos())) {
            screen.setStakes(payload.items(), payload.ready());
        }
    }

    /** Pour un panneau mural ou pour la table où l'on est assis, selon le bloc visé. */
    public static void onLeaderboard(LeaderboardPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() instanceof AirHockeyScreen screen && screen.isFor(payload.pos())) {
            screen.setLeaderboard(payload);
        } else if (minecraft.level != null && minecraft.level.getBlockEntity(payload.pos()) instanceof ScoreboardBlockEntity board) {
            board.receive(payload);
        }
    }

    public static void onSeat(SeatPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (payload.seat() >= 0) {
            AirHockeyBlockEntity table = table(payload.pos());
            if (table != null) minecraft.gui.setScreen(new AirHockeyScreen(table, payload.seat()));
        } else if (minecraft.gui.screen() instanceof AirHockeyScreen screen && screen.isFor(payload.pos())) {
            minecraft.gui.setScreen(null);
        }
    }
}
