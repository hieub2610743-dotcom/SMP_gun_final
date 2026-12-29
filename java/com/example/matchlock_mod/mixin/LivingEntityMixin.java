package com.example.matchlock_mod.mixin;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.config.MatchlockModConfig;
import com.example.matchlock_mod.util.GunDamageHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin {
    @Inject(method = "tryUseTotem", at = @At("HEAD"), cancellable = true)
    private void matchlockMod$blockTotemWhileHoldingMusket(
        DamageSource source,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if ((Object) this instanceof PlayerEntity player
            && MatchlockModConfig.get().disableOffhandTotem
            && MatchlockMod.isHoldingMusket(player)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "setCurrentHand", at = @At("HEAD"), cancellable = true)
    private void matchlockMod$blockOffhandUseWhileHoldingMusket(Hand hand, CallbackInfo ci) {
        if ((Object) this instanceof PlayerEntity player
            && MatchlockModConfig.get().disableOffhandUse
            && hand == Hand.OFF_HAND
            && player.getMainHandStack().isOf(MatchlockMod.MATCHLOCK_MUSKET)) {
            ci.cancel();
        }
    }

    @Inject(method = "blockedByShield", at = @At("HEAD"), cancellable = true)
    private void matchlockMod$alwaysAllowShieldForGuns(
        DamageSource source,
        CallbackInfoReturnable<Boolean> cir
    ) {
        Entity projectile = source.getSource();
        if (!GunDamageHelper.isGunProjectile(projectile)) {
            return;
        }
        LivingEntity self = (LivingEntity) (Object) this;
        if (source.isIn(DamageTypeTags.BYPASSES_SHIELD) || !self.isBlocking()) {
            cir.setReturnValue(false);
            return;
        }
        Vec3d look = self.getRotationVec(1.0f);
        Vec3d incomingDir;
        if (self.squaredDistanceTo(projectile) < 4.0 && projectile.getVelocity().lengthSquared() > 1.0e-6) {
            Vec3d vel = projectile.getVelocity();
            incomingDir = new Vec3d(vel.x, 0.0, vel.z);
        } else {
            Vec3d sourcePos = source.getPosition();
            if (sourcePos == null) {
                cir.setReturnValue(false);
                return;
            }
            Vec3d delta = sourcePos.relativize(self.getPos());
            incomingDir = new Vec3d(delta.x, 0.0, delta.z);
        }
        if (incomingDir.lengthSquared() < 1.0e-6) {
            cir.setReturnValue(false);
            return;
        }
        cir.setReturnValue(incomingDir.normalize().dotProduct(look) < 0.0);
    }
}
