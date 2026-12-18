package com.airhockey.client;

import com.airhockey.AirHockey;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.minecraft.client.Minecraft;

/** Préférences propres à ce joueur, gardées dans config/airhockey-client.properties. */
public final class ClientOptions {
    private static final String PUCK_EFFECTS = "puckEffects";
    private static final String AIR_SOUND = "airSound";
    private static boolean puckEffects = true;
    private static boolean airSound = true;

    static {
        Path file = file();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                Properties properties = new Properties();
                properties.load(reader);
                puckEffects = Boolean.parseBoolean(properties.getProperty(PUCK_EFFECTS, "true"));
                airSound = Boolean.parseBoolean(properties.getProperty(AIR_SOUND, "true"));
            } catch (IOException | IllegalArgumentException e) {
                AirHockey.LOG.warn("Préférences illisibles, valeurs par défaut utilisées", e);
            }
        }
    }

    private ClientOptions() {}

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("airhockey-client.properties");
    }

    /** Traînée du palet et étincelles. */
    public static boolean puckEffects() {
        return puckEffects;
    }

    public static void togglePuckEffects() {
        puckEffects = !puckEffects;
        save();
    }

    /** Souffle de la table pendant la partie. */
    public static boolean airSound() {
        return airSound;
    }

    public static void toggleAirSound() {
        airSound = !airSound;
        save();
    }

    private static void save() {
        Properties properties = new Properties();
        properties.setProperty(PUCK_EFFECTS, Boolean.toString(puckEffects));
        properties.setProperty(AIR_SOUND, Boolean.toString(airSound));
        try {
            Files.createDirectories(file().getParent());
            try (Writer writer = Files.newBufferedWriter(file())) {
                properties.store(writer, "Air Hockey");
            }
        } catch (IOException e) {
            AirHockey.LOG.warn("Impossible d'enregistrer les préférences", e);
        }
    }
}
