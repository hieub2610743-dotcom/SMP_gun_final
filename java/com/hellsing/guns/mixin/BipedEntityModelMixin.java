package com.hellsing.guns.mixin;

import com.hellsing.guns.HellsingGunsMod;
import com.hellsing.guns.client.HellsingAnimationUtil;
import com.hellsing.guns.item.HellsingGunItem;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-person arm & head pose for Hellsing guns (v17):
 * - Smooth per-entity staggered Inverted Cross reload matching HellsingGunRenderer.
 * - "Alucard - The Crimson Ritual" (9.0s) inspect:
 *   * Head gently bows slightly in Phase 1 (0-1s) and lifts regally at the end of Phase 6 (8-9s).
 *   * Phased arm showcase for Casull Inspection (P2), Jackal Inspection (P3), Dual Spin (P4),
 *     exact Inverted Cross lock (P5), and smooth idle return (P6).
 */
@Mixin(BipedEntityModel.class)
public abstract class BipedEntityModelMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void hellsingGuns$poseArmsThirdPerson(
        T entity, float limbAngle, float limbDistance,
        float animationProgress, float headYaw, float headPitch, CallbackInfo ci
    ) {
        ItemStack mainStack = entity.getMainHandStack();
        ItemStack offStack = entity.getOffHandStack();
        boolean mainIsGun = HellsingGunsMod.isHellsingGun(mainStack);
        boolean offIsGun = HellsingGunsMod.isHellsingGun(offStack);
        if (!mainIsGun && !offIsGun) {
            return;
        }

        boolean rightMain = entity.getMainArm() == Arm.RIGHT;
        ItemStack rightStack = rightMain ? mainStack : offStack;
        ItemStack leftStack = rightMain ? offStack : mainStack;
        boolean raiseRight = !rightStack.isEmpty() && HellsingGunsMod.isHellsingGun(rightStack);
        boolean raiseLeft = !leftStack.isEmpty() && HellsingGunsMod.isHellsingGun(leftStack);

        boolean dualReload = (raiseRight && HellsingGunItem.isDualReloading(rightStack))
            || (raiseLeft && HellsingGunItem.isDualReloading(leftStack));

        float pitchRad = MathHelper.clamp(this.head.pitch, -1.22f, 1.22f);
        float yawRad = MathHelper.clamp(this.head.yaw, -0.78f, 0.78f);
        float idleBreath = MathHelper.sin(animationProgress * 0.067f) * 0.022f;

        // Subtle head bow (Phase 1) and proud lift (Phase 6) during Inspect
        float headInspectOffset = 0.0f;
        if (!dualReload) {
            Arm iArm = null;
            ItemStack iStack = ItemStack.EMPTY;
            if (mainIsGun && HellsingGunItem.isInspecting(mainStack)) {
                iStack = mainStack;
                iArm = rightMain ? Arm.RIGHT : Arm.LEFT;
            } else if (offIsGun && HellsingGunItem.isInspecting(offStack)) {
                iStack = offStack;
                iArm = rightMain ? Arm.LEFT : Arm.RIGHT;
            }
            if (!iStack.isEmpty() && iArm != null) {
                float ip = HellsingAnimationUtil.getSmoothThirdPersonInspectProgress(entity, iArm, iStack);
                headInspectOffset = HellsingAnimationUtil.computeHeadPitchOffset(ip);
            }
        }
        if (Math.abs(headInspectOffset) > 0.001f) {
            this.head.pitch = MathHelper.clamp(this.head.pitch + headInspectOffset, -1.45f, 1.45f);
        }

        if (raiseRight) {
            boolean rightJackal = ((HellsingGunItem) rightStack.getItem()).getGunType().isJackal;
            float pR = HellsingAnimationUtil.getSmoothThirdPersonProgress(entity, Arm.RIGHT, rightStack);
            float blendR = HellsingAnimationUtil.computeCrossBlend(pR, rightJackal, dualReload);
            float arcR = MathHelper.sin(blendR * MathHelper.PI);
            float tgtPitch = rightJackal ? -1.697f : -1.508f;
            float tgtYaw   = rightJackal ? -0.801f : -0.359f;

            float basePitch = MathHelper.lerp(blendR, -1.52f + pitchRad + idleBreath, tgtPitch + pitchRad * 0.15f);
            float baseYaw   = MathHelper.lerp(blendR, -0.06f + yawRad, tgtYaw + yawRad * 0.15f);
            float baseRoll  = -0.12f * arcR;

            if (blendR <= 0.001f) {
                float ip = HellsingAnimationUtil.getSmoothThirdPersonInspectProgress(entity, Arm.RIGHT, rightStack);
                float ib = HellsingAnimationUtil.computeInspectBlend(ip);
                if (ib > 0.001f) {
                    float ic = HellsingAnimationUtil.computeInspectCrossBlend(ip);
                    float wave = MathHelper.sin(ip * MathHelper.PI * 5.0f) * 0.06f;
                    float iPitch = MathHelper.lerp(ic, -1.32f + wave, tgtPitch);
                    float iYaw   = MathHelper.lerp(ic, -0.22f, tgtYaw);
                    float iRoll  = MathHelper.lerp(ic, -0.14f, -0.05f);
                    basePitch = MathHelper.lerp(ib, basePitch, iPitch + pitchRad * 0.20f);
                    baseYaw   = MathHelper.lerp(ib, baseYaw, iYaw + yawRad * 0.20f);
                    baseRoll  = MathHelper.lerp(ib, baseRoll, iRoll);
                }
            }

            this.rightArm.pitch = basePitch;
            this.rightArm.yaw   = baseYaw;
            this.rightArm.roll  = baseRoll;
        }
        if (raiseLeft) {
            boolean leftJackal = ((HellsingGunItem) leftStack.getItem()).getGunType().isJackal;
            float pL = HellsingAnimationUtil.getSmoothThirdPersonProgress(entity, Arm.LEFT, leftStack);
            float blendL = HellsingAnimationUtil.computeCrossBlend(pL, leftJackal, dualReload);
            float arcL = MathHelper.sin(blendL * MathHelper.PI);
            float tgtPitch = leftJackal ? -1.697f : -1.508f;
            float tgtYaw   = leftJackal ?  0.801f :  0.359f;

            float basePitch = MathHelper.lerp(blendL, -1.52f + pitchRad + idleBreath * 0.9f, tgtPitch + pitchRad * 0.15f);
            float baseYaw   = MathHelper.lerp(blendL,  0.06f + yawRad, tgtYaw + yawRad * 0.15f);
            float baseRoll  =  0.12f * arcL;

            if (blendL <= 0.001f) {
                float ip = HellsingAnimationUtil.getSmoothThirdPersonInspectProgress(entity, Arm.LEFT, leftStack);
                float ib = HellsingAnimationUtil.computeInspectBlend(ip);
                if (ib > 0.001f) {
                    float ic = HellsingAnimationUtil.computeInspectCrossBlend(ip);
                    float wave = MathHelper.sin(ip * MathHelper.PI * 5.0f + 0.45f) * 0.06f;
                    float iPitch = MathHelper.lerp(ic, -1.36f + wave, tgtPitch);
                    float iYaw   = MathHelper.lerp(ic,  0.22f, tgtYaw);
                    float iRoll  = MathHelper.lerp(ic,  0.14f, 0.05f);
                    basePitch = MathHelper.lerp(ib, basePitch, iPitch + pitchRad * 0.20f);
                    baseYaw   = MathHelper.lerp(ib, baseYaw, iYaw + yawRad * 0.20f);
                    baseRoll  = MathHelper.lerp(ib, baseRoll, iRoll);
                }
            }

            this.leftArm.pitch = basePitch;
            this.leftArm.yaw   = baseYaw;
            this.leftArm.roll  = baseRoll;
        }
    }
}
