package com.airhockey.client;

import com.airhockey.AirHockey;
import com.airhockey.block.AirHockeyBlockEntity;
import com.airhockey.game.TableState;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Souffle de la table : la turbine démarre au compte à rebours et ralentit à la fin du match. */
final class AirHum extends AbstractTickableSoundInstance {
    private static final SoundEvent AIR = SoundEvent.createVariableRangeEvent(AirHockey.id("air"));
    private static final float VOLUME = 0.03F;
    /** Sans nouvelles du serveur pendant ce temps (joueur parti trop loin), on coupe. En ticks. */
    private static final int SILENCE = 40;

    private static final Map<BlockPos, AirHum> RUNNING = new HashMap<>();

    private final AirHockeyBlockEntity table;
    private final double startedAt = AirHockeyClient.now();
    private int sinceState;
    /** Régime de la turbine, de 0 à 1. */
    private float speed;

    private AirHum(AirHockeyBlockEntity table) {
        super(AIR, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.table = table;
        Vec3 center = table.center();
        x = center.x;
        y = center.y;
        z = center.z;
        looping = true;
        delay = 0;
        apply();
    }

    /** À chaque état reçu du serveur. */
    static void onState(AirHockeyBlockEntity table) {
        BlockPos pos = table.getBlockPos();
        AirHum hum = RUNNING.get(pos);
        // Le moteur de son a pu tout arrêter de son côté (changement de périphérique, rechargement...).
        if (hum != null && (hum.isStopped() || hum.table != table || AirHockeyClient.now() - hum.startedAt > 2
                && !Minecraft.getInstance().getSoundManager().isActive(hum))) {
            hum.stop();
            RUNNING.remove(pos);
            hum = null;
        }
        if (hum == null && blowing(table)) {
            hum = new AirHum(table);
            RUNNING.put(pos, hum);
            Minecraft.getInstance().getSoundManager().play(hum);
        }
        if (hum != null) hum.sinceState = 0;
    }

    private static boolean blowing(AirHockeyBlockEntity table) {
        int phase = table.client().state().phase();
        return ClientOptions.airSound()
                && (phase == TableState.COUNTDOWN || phase == TableState.PLAYING || phase == TableState.GOAL);
    }

    @Override
    public void tick() {
        boolean on = !table.isRemoved() && ++sinceState < SILENCE && blowing(table);
        speed = on ? Math.min(1, speed + 0.03F) : Math.max(0, speed - 0.04F);
        apply();
        if (!on && speed <= 0) {
            stop();
            RUNNING.remove(table.getBlockPos(), this);
        }
    }

    private void apply() {
        volume = VOLUME * speed;
        pitch = 0.55F + 0.45F * speed;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }
}
