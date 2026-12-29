package com.hellsing.guns.client;

import com.hellsing.guns.HellsingGunsMod;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Third-person piercing crimson eye glow feature rendered over any player's head bone
 * during the finale flash of "Alucard - The Crimson Ritual" (Phase 6, 8.48-8.91s, v17).
 */
public class HellsingEyeGlowFeatureRenderer
    extends FeatureRenderer<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> {

    private static final Identifier EYE_TEX =
        new Identifier(HellsingGunsMod.MOD_ID, "textures/misc/hellsing_eyes_red.png");

    public HellsingEyeGlowFeatureRenderer(
        FeatureRendererContext<AbstractClientPlayerEntity, PlayerEntityModel<AbstractClientPlayerEntity>> context
    ) {
        super(context);
    }

    @Override
    public void render(
        MatrixStack matrices,
        VertexConsumerProvider vertexConsumers,
        int light,
        AbstractClientPlayerEntity player,
        float limbAngle,
        float limbDistance,
        float tickDelta,
        float animationProgress,
        float headYaw,
        float headPitch
    ) {
        if (player.isInvisible()) {
            return;
        }
        float p = HellsingVfxRenderer.getSmoothInspectProgress(player, tickDelta, false);
        if (p <= 0.940f || p >= 0.992f) {
            return;
        }
        float flash = HellsingAnimationUtil.computeEyeFlash(p);
        int alpha = MathHelper.clamp((int) (flash * 255.0f), 0, 255);
        if (alpha <= 4) {
            return;
        }

        matrices.push();
        this.getContextModel().head.rotate(matrices);

        // Front face of player head sits at z = -0.25 (hat outer layer ~ -0.28125).
        // Rendering slightly proud at z = -0.286 lets Alucard's red eyes pierce glasses/bangs.
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f posMat = entry.getPositionMatrix();
        Matrix3f nrmMat = entry.getNormalMatrix();
        VertexConsumer vc = vertexConsumers.getBuffer(RenderLayer.getEntityTranslucent(EYE_TEX));
        int fullBright = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        float halfW = 0.23f;
        float yTop = -0.32f;
        float yBot = -0.14f;
        float z = -0.286f;

        // Front-facing (-Z normal)
        vc.vertex(posMat, -halfW, yTop, z).color(255, 255, 255, alpha).texture(0.0f, 0.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, -1.0f).next();
        vc.vertex(posMat, -halfW, yBot, z).color(255, 255, 255, alpha).texture(0.0f, 1.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, -1.0f).next();
        vc.vertex(posMat,  halfW, yBot, z).color(255, 255, 255, alpha).texture(1.0f, 1.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, -1.0f).next();
        vc.vertex(posMat,  halfW, yTop, z).color(255, 255, 255, alpha).texture(1.0f, 0.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, -1.0f).next();

        matrices.pop();
    }
}
