package com.hellsing.guns.mixin;

import com.example.matchlock_mod.MatchlockMod;
import com.hellsing.guns.HellsingGunsClient;
import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import com.hellsing.guns.HellsingGunsMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {
    @Shadow
    @Nullable
    public ClientPlayerEntity player;

    @Shadow
    @Nullable
    public ClientWorld world;

    @Shadow
    @Nullable
    public HitResult crosshairTarget;

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void hellsingGuns$leftClickShoot(CallbackInfoReturnable<Boolean> cir) {
        if (this.player != null && HellsingGunsMod.isHoldingGunInMainHand(this.player)) {
            HellsingGunsClient.triggerShot(this.player);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void hellsingGuns$disableBlockBreaking(boolean breaking, CallbackInfo ci) {
        if (this.player != null && HellsingGunsMod.isHoldingGunInMainHand(this.player)) {
            ci.cancel();
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void hellsingGuns$disableRightClickUse(CallbackInfo ci) {
        if (this.player != null && HellsingGunsMod.isHoldingAnyGun(this.player)) {
            if (this.world != null
                && !this.player.shouldCancelInteraction()
                && this.crosshairTarget instanceof BlockHitResult blockHit) {
                BlockState target = this.world.getBlockState(blockHit.getBlockPos());
                if (target.isOf(MatchlockMod.GUNSMITH_WORKBENCH_BLOCK)
                    || target.isOf(MatchlockMod.GUNSMITH_WORKBENCH_PART_BLOCK)) {
                    return;
                }
            }
            ci.cancel();
        }
    }
}
