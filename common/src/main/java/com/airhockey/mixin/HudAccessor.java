package com.airhockey.mixin;

import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Permet de masquer la barre d'objets et la main pendant la partie, comme avec F1. */
@Mixin(Hud.class)
public interface HudAccessor {
    @Accessor("isHidden")
    boolean airhockey$isHidden();

    @Accessor("isHidden")
    void airhockey$setHidden(boolean hidden);
}
