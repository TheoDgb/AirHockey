package com.airhockey.mixin;

import com.airhockey.client.ArmTargets;
import com.airhockey.game.ArmAim;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tend le bras des joueurs assis vers leur mallet. Le modèle commun sert aussi à l'armure, qui suit donc. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    // require = 0 : si Minecraft change ce code, on perd seulement l'animation, le jeu se lance quand même.
    @Inject(
            method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
            at = @At("TAIL"),
            require = 0)
    private void airhockey$holdMallet(HumanoidRenderState state, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState player)) return;
        Vec3 mallet = ArmTargets.get(player.id);
        if (mallet == null) return;
        float[] rotation = ArmAim.aim(state.x, state.y, state.z, state.bodyRot, mallet.x, mallet.y, mallet.z);
        HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
        model.rightArm.xRot = rotation[0];
        model.rightArm.yRot = rotation[1];
        model.rightArm.zRot = 0;
    }
}
