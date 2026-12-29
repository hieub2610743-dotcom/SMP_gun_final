package com.example.matchlock_mod.mixin;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.MatchlockModClient;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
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
    private void matchlockMod$leftClickShootOnly(CallbackInfoReturnable<Boolean> cir) {
        if (this.player == null) {
            return;
        }
        if (MatchlockMod.isHoldingMusket(this.player)) {
            MatchlockModClient.handleLeftClickShoot(this.player);
            cir.setReturnValue(false);
        } else if (MatchlockMod.isHoldingFlintlockActive(this.player)) {
            MatchlockModClient.triggerFlintlockShot(this.player);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void matchlockMod$disableBlockBreaking(boolean breaking, CallbackInfo ci) {
        if (this.player != null && MatchlockMod.isHoldingAnyGun(this.player)) {
            ci.cancel();
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void matchlockMod$disableRightClickBlockPlace(CallbackInfo ci) {
        if (this.player != null && MatchlockMod.isHoldingAnyGun(this.player)) {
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
