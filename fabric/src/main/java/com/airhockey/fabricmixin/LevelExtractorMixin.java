package com.airhockey.fabricmixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.airhockey.client.AirHockeyScreen;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Minecraft ne dessine pas le joueur local quand la caméra est ailleurs que sur lui. On lève cette règle
 * à la table. NeoForge le fait déjà de lui-même.
 */
@Mixin(LevelExtractor.class)
public abstract class LevelExtractorMixin {
    // require = 0 : si Minecraft change ce code, on perd seulement cet affichage, le jeu se lance quand même.
    @WrapOperation(
            method = "extractVisibleEntities",
            at = @At(value = "CONSTANT", args = "classValue=net/minecraft/client/player/LocalPlayer"),
            require = 0)
    private boolean airhockey$showSelfAtTable(Object entity, Operation<Boolean> isLocalPlayer) {
        return isLocalPlayer.call(entity) && !AirHockeyScreen.isOpen();
    }
}
