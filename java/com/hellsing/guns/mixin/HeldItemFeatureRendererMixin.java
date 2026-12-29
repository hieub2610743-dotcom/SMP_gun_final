package com.hellsing.guns.mixin;

import com.hellsing.guns.HellsingGunsMod;
import com.hellsing.guns.client.HellsingGunRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures the entity's un-rotated body-space matrix before HeldItemFeatureRenderer applies
 * arm transforms, enabling exact chest-level Inverted Cross alignment in 3rd-person (F5 & MP).
 */
@Mixin(HeldItemFeatureRenderer.class)
public abstract class HeldItemFeatureRendererMixin {
    @Inject(method = "renderItem", at = @At("HEAD"))
    private void hellsingGuns$captureBodyMatrix(
        LivingEntity entity,
        ItemStack stack,
        ModelTransformationMode transformationMode,
        Arm arm,
        MatrixStack matrices,
        VertexConsumerProvider vertexConsumers,
        int light,
        CallbackInfo ci
    ) {
        if (!stack.isEmpty() && HellsingGunsMod.isHellsingGun(stack)) {
            HellsingGunRenderer.setThirdPersonContext(
                entity,
                arm,
                matrices.peek().getPositionMatrix(),
                matrices.peek().getNormalMatrix()
            );
        }
    }

    @Inject(method = "renderItem", at = @At("RETURN"))
    private void hellsingGuns$clearBodyMatrix(
        LivingEntity entity,
        ItemStack stack,
        ModelTransformationMode transformationMode,
        Arm arm,
        MatrixStack matrices,
        VertexConsumerProvider vertexConsumers,
        int light,
        CallbackInfo ci
    ) {
        if (!stack.isEmpty() && HellsingGunsMod.isHellsingGun(stack)) {
            HellsingGunRenderer.clearThirdPersonContext();
        }
    }
}
