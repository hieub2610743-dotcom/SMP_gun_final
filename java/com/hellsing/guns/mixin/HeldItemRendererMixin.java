package com.hellsing.guns.mixin;

import com.hellsing.guns.HellsingGunsMod;
import com.hellsing.guns.client.HellsingAnimationUtil;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders the glowing crimson Inverted 5-Pointed Star in first-person
 * BEHIND the crossed Jackal (z=-1.10) and Casull (z=-0.98) guns at z=-1.24,
 * driven by HellsingAnimationUtil for smooth 60/144/240 FPS bloom/pulse/fade (v9).
 */
@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin {
    @Unique
    private static final Identifier PENTAGRAM_TEX =
        new Identifier(HellsingGunsMod.MOD_ID, "textures/misc/hellsing_pentagram_red.png");

    @Inject(method = "renderFirstPersonItem", at = @At("TAIL"))
    private void hellsingGuns$renderInvertedPentagram(
        AbstractClientPlayerEntity player,
        float tickDelta,
        float pitch,
        Hand hand,
        float swingProgress,
        ItemStack item,
        float equipProgress,
        MatrixStack matrices,
        VertexConsumerProvider vertexConsumers,
        int light,
        CallbackInfo ci
    ) {
        if (hand != Hand.MAIN_HAND || !HellsingGunsMod.isHellsingGun(item)) {
            return;
        }
        boolean isLeftModel = player.getMainArm() == Arm.LEFT;
        float progress = HellsingAnimationUtil.getSmoothFirstPersonProgress(isLeftModel, item);
        HellsingAnimationUtil.PentagramState ps = HellsingAnimationUtil.computePentagramState(progress, false);
        if (ps == null) {
            return;
        }

        int alpha = MathHelper.clamp((int) (ps.alpha * 255.0f), 0, 255);
        if (alpha <= 2) {
            return;
        }

        matrices.push();
        // Placed at z = -1.24 so both Jackal (z=-1.10) and Casull (z=-0.98) sit crisply IN FRONT
        matrices.translate(0.0f, -0.09f, -1.24f);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(ps.swayDeg));
        matrices.scale(ps.scale, ps.scale, ps.scale);

        MatrixStack.Entry entry = matrices.peek();
        Matrix4f posMat = entry.getPositionMatrix();
        Matrix3f nrmMat = entry.getNormalMatrix();

        VertexConsumer vc = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(PENTAGRAM_TEX));
        int fullBright = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        // V=0 at top, V=1 at bottom (keeps inverted pentagram vertex pointing straight DOWN)
        vc.vertex(posMat, -0.5f, -0.5f, 0.0f).color(255, 255, 255, alpha).texture(0.0f, 1.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, 1.0f).next();
        vc.vertex(posMat,  0.5f, -0.5f, 0.0f).color(255, 255, 255, alpha).texture(1.0f, 1.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, 1.0f).next();
        vc.vertex(posMat,  0.5f,  0.5f, 0.0f).color(255, 255, 255, alpha).texture(1.0f, 0.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, 1.0f).next();
        vc.vertex(posMat, -0.5f,  0.5f, 0.0f).color(255, 255, 255, alpha).texture(0.0f, 0.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, 1.0f).next();

        matrices.pop();
    }
}
