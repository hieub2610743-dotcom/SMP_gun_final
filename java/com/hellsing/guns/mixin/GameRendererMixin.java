package com.hellsing.guns.mixin;

import com.hellsing.guns.HellsingGunsClient;
import com.hellsing.guns.client.HellsingAnimationUtil;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stamps the render frame and applies smooth camera recoil at GameRenderer.renderWorld HEAD (v9),
 * strictly BEFORE camera.update(), world rendering, and first-person hand rendering so camera,
 * gun viewmodel, and pentagram stay phase-aligned on the exact same 60 FPS frame.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderWorld(FJLnet/minecraft/client/util/math/MatrixStack;)V", at = @At("HEAD"))
    private void hellsingGuns$beginRenderFrame(
        float tickDelta, long limitTime, MatrixStack matrices, CallbackInfo ci
    ) {
        long now = System.nanoTime();
        HellsingAnimationUtil.beginFrame(now);
        HellsingGunsClient.updateSmoothRecoil(now);
    }
}
