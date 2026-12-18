package com.airhockey.block;

import com.airhockey.AirHockey;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;

/** Succès donnés par les tables. Chaque fichier de data/airhockey/advancement a un seul critère, « done ». */
final class Awards {
    static final String ROOT = "root";
    static final String FIRST_GOAL = "first_goal";
    static final String FIRST_WIN = "first_win";
    static final String CLEAN_SHEET = "clean_sheet";
    static final String COMEBACK = "comeback";
    static final String ROBOT_SLAYER = "robot_slayer";
    static final String ARCADE_KING = "arcade_king";

    static final int KING_STREAK = 10;
    static final int COMEBACK_GAP = 5;

    private Awards() {}

    static void give(ServerPlayer player, String name) {
        AdvancementHolder advancement = player.level().getServer().getAdvancements().get(AirHockey.id(name));
        // Absent si un datapack l'a retiré.
        if (advancement != null) player.getAdvancements().award(advancement, "done");
    }
}
