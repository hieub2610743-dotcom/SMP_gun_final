package com.hellsing.guns.client;

import com.hellsing.guns.HellsingGunsMod;
import com.hellsing.guns.item.HellsingGunItem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Client-side VFX for "Alucard - The Crimson Ritual" (9.0s Inspect, v17):
 * - Ground Inverted 5-Pointed Star circle (radius = 3.0 blocks!) beneath player's feet in Phase 5.
 * - Phased client particles (0 in Phase 1; Casull glint in Phase 2; Jackal red sparks in Phase 3;
 *   short-lived crimson spin trails in Phase 4; dark smoke & red aura in Phase 5; strictly OFF after 7.70s).
 * - First-person subtle HUD crimson vignette (Phase 5) & brief vampire eye-flash pulse (Phase 6).
 */
public final class HellsingVfxRenderer {
    private static final Identifier PENTAGRAM_TEX =
        new Identifier(HellsingGunsMod.MOD_ID, "textures/misc/hellsing_pentagram_red.png");

    private static final float GROUND_PENTAGRAM_RADIUS = 3.0f;

    private static final DustParticleEffect RED_TRAIL_DUST =
        new DustParticleEffect(new Vector3f(0.95f, 0.06f, 0.10f), 0.62f);
    private static final DustParticleEffect RED_AURA_DUST =
        new DustParticleEffect(new Vector3f(0.95f, 0.04f, 0.08f), 0.96f);
    private static final DustParticleEffect BLACK_SMOKE_DUST =
        new DustParticleEffect(new Vector3f(0.06f, 0.02f, 0.03f), 1.38f);
    private static final DustParticleEffect SILVER_GLINT_DUST =
        new DustParticleEffect(new Vector3f(0.98f, 0.96f, 0.92f), 0.55f);

    private HellsingVfxRenderer() {}

    /** Returns active inspect progress [0..1] for player's main/offhand gun, or -1 if none. */
    public static float getPlayerInspectProgress(AbstractClientPlayerEntity player, float tickDelta) {
        ItemStack main = player.getMainHandStack();
        if (HellsingGunsMod.isHellsingGun(main) && HellsingGunItem.isInspecting(main)) {
            return HellsingGunItem.getInspectProgress(main, tickDelta);
        }
        ItemStack off = player.getOffHandStack();
        if (HellsingGunsMod.isHellsingGun(off) && HellsingGunItem.isInspecting(off)) {
            return HellsingGunItem.getInspectProgress(off, tickDelta);
        }
        return -1.0f;
    }

    /** Frame-smoothed inspect progress [0..1] synced to 60/144/240 FPS gun & arm animation states. */
    public static float getSmoothInspectProgress(AbstractClientPlayerEntity player, float tickDelta, boolean firstPerson) {
        ItemStack main = player.getMainHandStack();
        boolean mainIsLeft = (player.getMainArm() == Arm.LEFT);
        if (HellsingGunsMod.isHellsingGun(main) && HellsingGunItem.isInspecting(main)) {
            return firstPerson
                ? HellsingAnimationUtil.getSmoothFirstPersonInspectProgress(mainIsLeft, main)
                : HellsingAnimationUtil.getSmoothThirdPersonInspectProgress(player, mainIsLeft ? Arm.LEFT : Arm.RIGHT, main);
        }
        ItemStack off = player.getOffHandStack();
        if (HellsingGunsMod.isHellsingGun(off) && HellsingGunItem.isInspecting(off)) {
            return firstPerson
                ? HellsingAnimationUtil.getSmoothFirstPersonInspectProgress(!mainIsLeft, off)
                : HellsingAnimationUtil.getSmoothThirdPersonInspectProgress(player, mainIsLeft ? Arm.RIGHT : Arm.LEFT, off);
        }
        return -1.0f;
    }

    /** Renders the 3.0-block-radius crimson Inverted Pentagram flat under inspecting players. */
    public static void renderGroundPentagram(WorldRenderContext context) {
        ClientWorld world = context.world();
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (world == null || matrices == null || consumers == null || context.camera() == null) {
            return;
        }

        Vec3d camPos = context.camera().getPos();
        float tickDelta = context.tickDelta();
        MinecraftClient client = MinecraftClient.getInstance();
        VertexConsumer vc = null;
        int fullBright = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        for (AbstractClientPlayerEntity player : world.getPlayers()) {
            if (player.isSpectator()) {
                continue;
            }
            boolean isLocalFp = (player == client.player && client.options.getPerspective().isFirstPerson());
            float p = getSmoothInspectProgress(player, tickDelta, isLocalFp);
            if (p <= HellsingAnimationUtil.P_SPIN_END || p >= HellsingAnimationUtil.INSPECT_PARTICLE_END) {
                continue;
            }

            float alphaF = HellsingAnimationUtil.computeGroundPentagramAlpha(p);
            float scaleF = HellsingAnimationUtil.computeGroundPentagramScale(p);
            int alpha = MathHelper.clamp((int) (alphaF * 255.0f), 0, 255);
            if (alpha <= 2 || scaleF <= 0.05f) {
                continue;
            }

            if (vc == null) {
                vc = consumers.getBuffer(RenderLayer.getEntityTranslucent(PENTAGRAM_TEX));
            }

            double px = MathHelper.lerp(tickDelta, player.prevX, player.getX()) - camPos.x;
            double py = MathHelper.lerp(tickDelta, player.prevY, player.getY()) - camPos.y + 0.045;
            double pz = MathHelper.lerp(tickDelta, player.prevZ, player.getZ()) - camPos.z;
            float r = GROUND_PENTAGRAM_RADIUS * scaleF;
            float spinDeg = (p - HellsingAnimationUtil.P_SPIN_END) * 195.0f;

            matrices.push();
            matrices.translate(px, py, pz);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-player.getYaw() + spinDeg));

            MatrixStack.Entry entry = matrices.peek();
            Matrix4f posMat = entry.getPositionMatrix();
            Matrix3f nrmMat = entry.getNormalMatrix();

            // Top-facing XZ quad (normal +Y)
            vc.vertex(posMat, -r, 0.0f, -r).color(255, 255, 255, alpha).texture(0.0f, 0.0f)
                .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 1.0f, 0.0f).next();
            vc.vertex(posMat, -r, 0.0f,  r).color(255, 255, 255, alpha).texture(0.0f, 1.0f)
                .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 1.0f, 0.0f).next();
            vc.vertex(posMat,  r, 0.0f,  r).color(255, 255, 255, alpha).texture(1.0f, 1.0f)
                .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 1.0f, 0.0f).next();
            vc.vertex(posMat,  r, 0.0f, -r).color(255, 255, 255, alpha).texture(1.0f, 0.0f)
                .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 1.0f, 0.0f).next();

            // Bottom-facing XZ quad (normal -Y) for clean visibility on uneven surfaces
            vc.vertex(posMat, -r, 0.0f,  r).color(255, 255, 255, alpha).texture(0.0f, 1.0f)
                .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, -1.0f, 0.0f).next();
            vc.vertex(posMat, -r, 0.0f, -r).color(255, 255, 255, alpha).texture(0.0f, 0.0f)
                .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, -1.0f, 0.0f).next();
            vc.vertex(posMat,  r, 0.0f, -r).color(255, 255, 255, alpha).texture(1.0f, 0.0f)
                .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, -1.0f, 0.0f).next();
            vc.vertex(posMat,  r, 0.0f,  r).color(255, 255, 255, alpha).texture(1.0f, 1.0f)
                .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, -1.0f, 0.0f).next();

            matrices.pop();
        }
    }

    /** First-person subtle HUD crimson aura (Phase 5) & brief red eye-flash pulse (Phase 6). */
    public static void renderHudOverlay(DrawContext drawContext, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = client.player;
        if (player == null || client.options.hudHidden || !client.options.getPerspective().isFirstPerson()) {
            return;
        }
        float p = getSmoothInspectProgress(player, tickDelta, true);
        if (p <= 0.0f || p >= 1.0f) {
            return;
        }

        int w = drawContext.getScaledWindowWidth();
        int h = drawContext.getScaledWindowHeight();

        // Phase 5 subtle atmospheric crimson edge glow
        float crossGlow = HellsingAnimationUtil.computeCrossGlow(p);
        if (crossGlow > 0.02f) {
            int edgeAlpha = MathHelper.clamp((int) (crossGlow * 34.0f), 0, 255);
            int topColor = (edgeAlpha << 24) | 0x008A0814;
            int bandH = Math.max(18, h / 5);
            drawContext.fillGradient(0, 0, w, bandH, topColor, 0x008A0814);
            drawContext.fillGradient(0, h - bandH, w, h, 0x008A0814, topColor);
        }

        // Phase 6 very brief crimson vampire eye-flash pulse (8.48-8.91s, 0.00 at 9.0s)
        float eyeFlash = HellsingAnimationUtil.computeEyeFlash(p);
        if (eyeFlash > 0.02f) {
            int flashAlpha = MathHelper.clamp((int) (eyeFlash * 62.0f), 0, 255);
            int flashColor = (flashAlpha << 24) | 0x00D80C1C;
            drawContext.fillGradient(0, 0, w, h, flashColor, (MathHelper.clamp((int) (eyeFlash * 28.0f), 0, 255) << 24) | 0x0090040E);
        }
    }

    /** Spawns phase-locked particles (strictly stops at p=0.855 / 7.70s so end is completely clean). */
    public static void tickParticles(MinecraftClient client) {
        ClientWorld world = client.world;
        AbstractClientPlayerEntity local = client.player;
        if (world == null || local == null || client.isPaused()) {
            return;
        }

        for (AbstractClientPlayerEntity p : world.getPlayers()) {
            if (p != local && p.squaredDistanceTo(local) > 32.0 * 32.0) {
                continue;
            }
            float prog = getPlayerInspectProgress(p, 0.0f);
            if (prog <= 0.0f || prog >= HellsingAnimationUtil.INSPECT_PARTICLE_END) {
                continue;
            }

            Vec3d look = p.getRotationVec(1.0f).normalize();
            Vec3d right = look.crossProduct(new Vec3d(0.0, 1.0, 0.0));
            if (right.lengthSquared() < 1.0e-6) {
                right = Vec3d.fromPolar(0.0f, p.getYaw() + 90.0f);
            } else {
                right = right.normalize();
            }
            Vec3d up = right.crossProduct(look).normalize();
            Vec3d eye = p.getEyePos();

            // Phase 1 (0.0-1.0s): no particles required.
            if (prog < HellsingAnimationUtil.P_ENTRANCE_END) {
                continue;
            }

            // Phase 2 (1.0-2.5s): subtle highlight glint gliding along Casull
            if (prog >= 0.165f && prog <= 0.255f && p.age % 2 == 0) {
                Vec3d glint = eye.add(look.multiply(0.95)).add(right.multiply(0.08)).add(up.multiply(-0.08));
                world.addParticle(
                    SILVER_GLINT_DUST,
                    glint.x + (world.random.nextDouble() - 0.5) * 0.18,
                    glint.y + (world.random.nextDouble() - 0.5) * 0.08,
                    glint.z + (world.random.nextDouble() - 0.5) * 0.18,
                    0.0, 0.01, 0.0
                );
                continue;
            }

            // Phase 3 (2.5-4.0s): brief red glint on Jackal near end of spin
            if (prog >= 0.392f && prog <= 0.442f) {
                Vec3d spark = eye.add(look.multiply(0.94)).add(right.multiply(-0.10)).add(up.multiply(-0.07));
                world.addParticle(
                    RED_TRAIL_DUST,
                    spark.x + (world.random.nextDouble() - 0.5) * 0.20,
                    spark.y + (world.random.nextDouble() - 0.5) * 0.12,
                    spark.z + (world.random.nextDouble() - 0.5) * 0.20,
                    0.0, 0.015, 0.0
                );
                continue;
            }

            // Phase 4 (4.0-5.5s): faint short-lived crimson arc trails around opposite-spinning guns
            if (prog >= 0.467f && prog <= 0.580f) {
                double u = (prog - 0.467) / 0.113;
                double angCW = -u * Math.PI * 2.0;
                double angCCW = u * Math.PI * 2.0;
                double rad = 0.20;

                Vec3d rCenter = eye.add(look.multiply(1.02)).add(right.multiply(0.35)).add(up.multiply(-0.17));
                Vec3d lCenter = eye.add(look.multiply(1.02)).add(right.multiply(-0.35)).add(up.multiply(-0.17));

                Vec3d rArc = rCenter.add(right.multiply(Math.cos(angCW) * rad * 0.4)).add(up.multiply(Math.sin(angCW) * rad));
                Vec3d lArc = lCenter.add(right.multiply(Math.cos(angCCW) * rad * 0.4)).add(up.multiply(Math.sin(angCCW) * rad));

                world.addParticle(RED_TRAIL_DUST, rArc.x, rArc.y, rArc.z, 0.0, 0.0, 0.0);
                world.addParticle(RED_TRAIL_DUST, lArc.x, lArc.y, lArc.z, 0.0, 0.0, 0.0);
                continue;
            }

            // Phase 5 (5.5-7.5s): black smoke & crimson aura concentrated around Reverse Cross + ground rim
            if (prog >= 0.640f && prog <= 0.815f) {
                Vec3d hub = eye.add(look.multiply(1.06)).add(up.multiply(-0.20));
                for (int i = 0; i < 2; i++) {
                    double ox = (world.random.nextDouble() - 0.5) * 0.56;
                    double oy = (world.random.nextDouble() - 0.5) * 0.52;
                    double oz = (world.random.nextDouble() - 0.5) * 0.30;
                    Vec3d sp = hub.add(right.multiply(ox)).add(up.multiply(oy)).add(look.multiply(oz));
                    world.addParticle(i == 0 ? BLACK_SMOKE_DUST : RED_AURA_DUST, sp.x, sp.y, sp.z, 0.0, 0.02, 0.0);
                }
                if (p.age % 2 == 0) {
                    Vec3d sm = hub.add(right.multiply((world.random.nextDouble() - 0.5) * 0.55))
                        .add(up.multiply((world.random.nextDouble() - 0.5) * 0.40));
                    world.addParticle(ParticleTypes.SMOKE, sm.x, sm.y, sm.z, 0.0, 0.025, 0.0);
                }
                // Delicate red wisps rising from the 3-block-radius ground pentagram rim
                double theta = world.random.nextDouble() * Math.PI * 2.0;
                double gx = p.getX() + Math.cos(theta) * GROUND_PENTAGRAM_RADIUS;
                double gz = p.getZ() + Math.sin(theta) * GROUND_PENTAGRAM_RADIUS;
                world.addParticle(RED_TRAIL_DUST, gx, p.getY() + 0.08, gz, 0.0, 0.045, 0.0);
            }
        }
    }
}
