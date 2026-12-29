package com.hellsing.guns.client;

import com.hellsing.guns.HellsingGunsMod;
import com.hellsing.guns.item.HellsingGunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.PlayerModelPart;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * GeckoLib 4 Item Renderer for .454 Casull and 13mm Jackal (v17).
 * - First-person & third-person Reload: exact Inverted Cross matrices with real player arms.
 * - Inspect (G key, 9.0s "Alucard - The Crimson Ritual"):
 *   * Phase 1: Lift both guns smoothly to chest level.
 *   * Phase 2: Casull rotates 180 deg front-center with silver-white highlight sheen.
 *   * Phase 3: Jackal lifts to face height, spins 360 deg around wrist with brief crimson flash.
 *   * Phase 4: Dual opposite spins (Casull CW, Jackal CCW) with balanced catch.
 *   * Phase 5: Blends directly into exact proven Inverted Cross matrices + red aura glow.
 *   * Phase 6: Separates & returns cleanly onto exact true idle coordinates.
 */
public class HellsingGunRenderer extends GeoItemRenderer<HellsingGunItem> {
    private static final Identifier PENTAGRAM_TEX =
        new Identifier(HellsingGunsMod.MOD_ID, "textures/misc/hellsing_pentagram_red.png");

    // First-person real arm attachment point (matching grip_center)
    private static final float GRIP_PIV_X = 0.0f;
    private static final float GRIP_PIV_Y = 1.65f / 16.0f;
    private static final float GRIP_PIV_Z = 4.30f / 16.0f;

    // Balance-point pivots in GeckoLib local block coordinates (verified from geo.json bounds)
    private static final float CASULL_BAL_Y = 0.161f;
    private static final float CASULL_BAL_Z = -0.296f;
    private static final float JACKAL_BAL_Y = 0.163f;
    private static final float JACKAL_BAL_Z = -0.372f;

    private static final float ARM_ROT_Y_IDLE = 14.0f;
    private static final float ARM_ROT_X_IDLE = -72.0f;
    private static final float ARM_SCALE_W = 0.92f;
    private static final float ARM_SCALE_L_IDLE = 1.15f;

    // Vanilla player arm box runs along local +Y from -0.125 (elbow/shoulder) to +0.625 (wrist)
    private static final float PLAYER_ARM_LEN = 0.75f;
    private static final float INSPECT_ARM_W = 0.56f;

    private static final ThreadLocal<ThirdPersonCtx> TP_CTX = ThreadLocal.withInitial(ThirdPersonCtx::new);
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

    private static final class ThirdPersonCtx {
        boolean active = false;
        LivingEntity entity = null;
        Arm arm = null;
        final Matrix4f bodyPos = new Matrix4f();
        final Matrix3f bodyNrm = new Matrix3f();

        void set(LivingEntity entity, Arm arm, Matrix4f bodyPos, Matrix3f bodyNrm) {
            this.entity = entity;
            this.arm = arm;
            this.bodyPos.set(bodyPos);
            this.bodyNrm.set(bodyNrm);
            this.active = true;
        }

        void clear() {
            this.active = false;
            this.entity = null;
            this.arm = null;
        }
    }

    private static final class Scratch {
        final Matrix4f target = new Matrix4f();
        final Matrix4f crossTarget = new Matrix4f();
        final Matrix4f local = new Matrix4f();
        final Matrix4f rot = new Matrix4f();
        final Matrix4f blended = new Matrix4f();
        final Matrix4f armTarget = new Matrix4f();
        final Vector3f t0 = new Vector3f();
        final Vector3f t1 = new Vector3f();
        final Vector3f s0 = new Vector3f();
        final Vector3f s1 = new Vector3f();
        final Quaternionf q0 = new Quaternionf();
        final Quaternionf q1 = new Quaternionf();
        final Quaternionf auxQ = new Quaternionf();
        final Quaternionf auxQ2 = new Quaternionf();
        final Vector3f gripLocal = new Vector3f();
        final Vector3f palmFv = new Vector3f();
        final Vector3f barrelFv = new Vector3f();
        final Vector3f upFv = new Vector3f();
        final Vector3f palmM = new Vector3f();
        final Vector3f xAx = new Vector3f();
        final Vector3f yAx = new Vector3f();
        final Vector3f zAx = new Vector3f();
        final Vector3f zHint = new Vector3f();
        final Vector3f wrist = new Vector3f();
        final Vector3f elbow = new Vector3f();
        final Vector3f gripWorld = new Vector3f();
        final Vector3f baseW = new Vector3f();
        final Vector3f hidePos = new Vector3f();
        final Vector3f auxV = new Vector3f();
        final Vector3f scaledGrip = new Vector3f();
        final Vector3f originM = new Vector3f();
        final MatrixStack starStack = new MatrixStack();
        final MatrixStack armStack = new MatrixStack();
        final HellsingAnimationUtil.InspectPose inspectPose = new HellsingAnimationUtil.InspectPose();
        final HellsingAnimationUtil.InspectPose armGunPose = new HellsingAnimationUtil.InspectPose();
    }

    public static void setThirdPersonContext(LivingEntity entity, Arm arm, Matrix4f bodyPos, Matrix3f bodyNrm) {
        TP_CTX.get().set(entity, arm, bodyPos, bodyNrm);
    }

    public static void clearThirdPersonContext() {
        TP_CTX.get().clear();
    }

    private ModelTransformationMode currentMode = ModelTransformationMode.NONE;
    private boolean currentReloading = false;
    private boolean currentDualReload = false;
    private float currentReloadProgress = -1.0f;
    private boolean currentInspecting = false;
    private boolean currentDualInspect = false;
    private float currentInspectProgress = -1.0f;
    private float currentInspectBlend = 0.0f;
    private float currentInspectCrossBlend = 0.0f;
    private boolean currentIsCasullRole = false;
    private boolean currentUseJackalCrossPose = false;
    private boolean currentIsJackal = false;
    private float currentCrossBlend = 0.0f;
    private boolean capturedFrame = false;
    private float tintR = 1.0f;
    private float tintG = 1.0f;
    private float tintB = 1.0f;
    private boolean boostFullBright = false;
    private final Matrix4f framePos = new Matrix4f();
    private final Matrix3f frameNrm = new Matrix3f();

    public HellsingGunRenderer() {
        super(new HellsingGunGeoModel());
    }

    @Override
    public void render(
        ItemStack stack,
        ModelTransformationMode transformType,
        MatrixStack poseStack,
        VertexConsumerProvider bufferSource,
        int packedLight,
        int packedOverlay
    ) {
        this.currentMode = transformType;
        this.currentReloading = HellsingGunItem.isReloading(stack);
        this.currentDualReload = HellsingGunItem.isDualReloading(stack);
        this.currentInspecting = !this.currentReloading && HellsingGunItem.isInspecting(stack);
        this.currentDualInspect = this.currentInspecting && HellsingGunItem.isDualInspecting(stack);
        this.currentIsJackal = (stack.getItem() instanceof HellsingGunItem g) && g.getGunType().isJackal;
        this.capturedFrame = false;
        this.tintR = 1.0f;
        this.tintG = 1.0f;
        this.tintB = 1.0f;
        this.boostFullBright = false;

        boolean fpRight = (transformType == ModelTransformationMode.FIRST_PERSON_RIGHT_HAND);
        boolean fpLeft = (transformType == ModelTransformationMode.FIRST_PERSON_LEFT_HAND);
        boolean tpRight = (transformType == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND);
        boolean tpLeft = (transformType == ModelTransformationMode.THIRD_PERSON_LEFT_HAND);
        ThirdPersonCtx tpCtx = TP_CTX.get();
        boolean hasTpCtx = tpCtx.active;

        if (fpRight || fpLeft) {
            this.currentReloadProgress = HellsingAnimationUtil.getSmoothFirstPersonProgress(fpLeft, stack);
            this.currentInspectProgress = this.currentReloading
                ? -1.0f
                : HellsingAnimationUtil.getSmoothFirstPersonInspectProgress(fpLeft, stack);
        } else if ((tpRight || tpLeft) && hasTpCtx) {
            this.currentReloadProgress = HellsingAnimationUtil.getSmoothThirdPersonProgress(tpCtx.entity, tpCtx.arm, stack);
            this.currentInspectProgress = this.currentReloading
                ? -1.0f
                : HellsingAnimationUtil.getSmoothThirdPersonInspectProgress(tpCtx.entity, tpCtx.arm, stack);
        } else {
            float td = MinecraftClient.getInstance().getTickDelta();
            this.currentReloadProgress = HellsingGunItem.getReloadProgress(stack, td);
            this.currentInspectProgress = this.currentReloading ? -1.0f : HellsingGunItem.getInspectProgress(stack, td);
        }

        // Canonical Alucard setup: Casull on VISUAL RIGHT (+X), Jackal on VISUAL LEFT (-X).
        // If player swaps hands (or carries duplicate guns), mirrorX keeps Casull CW & Jackal CCW.
        boolean isCasullRole = !this.currentIsJackal;
        boolean casullStartsLeft = fpLeft;
        if (this.currentDualInspect) {
            if (fpRight || fpLeft) {
                AbstractClientPlayerEntity player = MinecraftClient.getInstance().player;
                if (player != null) {
                    ItemStack main = player.getMainHandStack();
                    ItemStack off = player.getOffHandStack();
                    boolean mainJ = (main.getItem() instanceof HellsingGunItem mg) && mg.getGunType().isJackal;
                    boolean offJ = (off.getItem() instanceof HellsingGunItem og) && og.getGunType().isJackal;
                    boolean mainIsVisualLeft = (player.getMainArm() == Arm.LEFT);
                    if (mainJ != offJ) {
                        isCasullRole = !this.currentIsJackal;
                        casullStartsLeft = mainJ ? !mainIsVisualLeft : mainIsVisualLeft;
                    } else {
                        isCasullRole = fpRight;
                        casullStartsLeft = false;
                    }
                }
            } else if (hasTpCtx) {
                ItemStack main = tpCtx.entity.getMainHandStack();
                ItemStack off = tpCtx.entity.getOffHandStack();
                boolean mainJ = (main.getItem() instanceof HellsingGunItem mg) && mg.getGunType().isJackal;
                boolean offJ = (off.getItem() instanceof HellsingGunItem og) && og.getGunType().isJackal;
                boolean mainIsVisualLeft = (tpCtx.entity.getMainArm() == Arm.LEFT);
                if (mainJ != offJ) {
                    isCasullRole = !this.currentIsJackal;
                    casullStartsLeft = mainJ ? !mainIsVisualLeft : mainIsVisualLeft;
                } else {
                    isCasullRole = (tpCtx.arm == Arm.RIGHT);
                    casullStartsLeft = false;
                }
            }
        } else {
            // Single-wield: use the gun's own role and mirror cleanly to whichever hand holds it
            isCasullRole = !this.currentIsJackal;
            boolean inLeft = fpLeft || (hasTpCtx && tpCtx.arm == Arm.LEFT);
            casullStartsLeft = isCasullRole ? inLeft : !inLeft;
        }
        this.currentIsCasullRole = isCasullRole;
        boolean useJackalCrossPose = this.currentDualInspect ? !isCasullRole : this.currentIsJackal;
        this.currentUseJackalCrossPose = useJackalCrossPose;
        boolean mirrorX = casullStartsLeft;

        float crossBlend = HellsingAnimationUtil.computeCrossBlend(
            this.currentReloadProgress, this.currentIsJackal, this.currentDualReload
        );
        float inspectBlend = (crossBlend <= 0.001f)
            ? HellsingAnimationUtil.computeInspectBlend(this.currentInspectProgress)
            : 0.0f;
        float inspectCrossBlend = (inspectBlend > 0.001f)
            ? HellsingAnimationUtil.computeInspectCrossBlend(this.currentInspectProgress)
            : 0.0f;

        this.currentCrossBlend = crossBlend;
        this.currentInspectBlend = inspectBlend;
        this.currentInspectCrossBlend = inspectCrossBlend;

        // Compute dynamic highlights / crimson glows for Inspect Phases 2, 3, and 5
        int effectiveLight = packedLight;
        if (inspectBlend > 0.05f && (fpRight || fpLeft || tpRight || tpLeft)) {
            float casullHi = isCasullRole ? HellsingAnimationUtil.computeCasullHighlight(this.currentInspectProgress) : 0.0f;
            float jackalFlash = !isCasullRole ? HellsingAnimationUtil.computeJackalRedFlash(this.currentInspectProgress) : 0.0f;
            float crossGlow = HellsingAnimationUtil.computeCrossGlow(this.currentInspectProgress);

            if (jackalFlash > 0.02f) {
                this.tintR = 1.0f;
                this.tintG = MathHelper.lerp(jackalFlash, 1.0f, 0.34f);
                this.tintB = MathHelper.lerp(jackalFlash, 1.0f, 0.34f);
                this.boostFullBright = true;
                effectiveLight = LightmapTextureManager.MAX_LIGHT_COORDINATE;
            } else if (crossGlow > 0.02f) {
                this.tintR = 1.0f;
                this.tintG = MathHelper.lerp(crossGlow, 1.0f, 0.56f);
                this.tintB = MathHelper.lerp(crossGlow, 1.0f, 0.56f);
                this.boostFullBright = true;
                effectiveLight = LightmapTextureManager.MAX_LIGHT_COORDINATE;
            } else if (casullHi > 0.02f) {
                this.tintR = 1.0f;
                this.tintG = 1.0f;
                this.tintB = 1.0f;
                this.boostFullBright = true;
                effectiveLight = LightmapTextureManager.MAX_LIGHT_COORDINATE;
            }
        }

        Scratch sc = SCRATCH.get();

        poseStack.push();
        try {
            if ((fpRight || fpLeft) && crossBlend > 0.001f) {
                buildFirstPersonCrossMatrix(this.currentIsJackal, fpLeft, sc.target);
                blendPoseStackTo(
                    poseStack, sc.target, crossBlend,
                    this.currentReloadProgress, this.currentIsJackal, this.currentDualReload, true, fpLeft, sc
                );
            } else if ((fpRight || fpLeft) && inspectBlend > 0.001f) {
                HellsingAnimationUtil.sampleInspectPose(this.currentInspectProgress, isCasullRole, mirrorX, sc.inspectPose);
                buildFirstPersonInspectMatrix(this.currentIsJackal, sc.inspectPose, sc.target);
                if (inspectCrossBlend > 0.001f) {
                    // Blend smoothly directly into the exact proven Inverted Cross matrix matching role (handles 2x same gun too!)
                    buildFirstPersonCrossMatrix(useJackalCrossPose, fpLeft, sc.crossTarget);
                    blendMatricesSimple(sc.target, sc.crossTarget, inspectCrossBlend, sc, sc.target);
                    // Subtle ominous tremor during Reverse Cross hold
                    float holdWave = MathHelper.sin(this.currentInspectProgress * 26.0f) * 0.0045f * inspectCrossBlend;
                    sc.target.m31(sc.target.m31() + holdWave);
                }
                blendPoseStackSimple(poseStack, sc.target, inspectBlend, sc);
            } else if ((tpRight || tpLeft) && crossBlend > 0.001f && hasTpCtx) {
                boolean isLeftHand = (tpCtx.arm == Arm.LEFT);
                buildThirdPersonCrossMatrix(tpCtx.bodyPos, this.currentIsJackal, this.currentIsJackal, isLeftHand, sc, sc.target);
                blendPoseStackTo(
                    poseStack, sc.target, crossBlend,
                    this.currentReloadProgress, this.currentIsJackal, this.currentDualReload, false, isLeftHand, sc
                );
            } else if ((tpRight || tpLeft) && inspectBlend > 0.001f) {
                boolean isRightHand = hasTpCtx ? (tpCtx.arm == Arm.RIGHT) : tpRight;
                float phaseBlend = hasTpCtx ? inspectBlend * (1.0f - inspectCrossBlend) : inspectBlend;
                if (phaseBlend > 0.001f) {
                    applyThirdPersonInspectTransform(
                        poseStack, this.currentInspectProgress, phaseBlend, isCasullRole, isRightHand, mirrorX, sc
                    );
                }
                if (inspectCrossBlend > 0.001f && hasTpCtx) {
                    boolean isLeftHand = (tpCtx.arm == Arm.LEFT);
                    buildThirdPersonCrossMatrix(tpCtx.bodyPos, useJackalCrossPose, this.currentIsJackal, isLeftHand, sc, sc.target);
                    blendPoseStackSimple(poseStack, sc.target, inspectCrossBlend, sc);
                }
            }

            super.render(stack, transformType, poseStack, bufferSource, effectiveLight, packedOverlay);

            if (fpRight || fpLeft) {
                if (inspectBlend > 0.001f && this.capturedFrame) {
                    if (inspectCrossBlend >= 0.995f) {
                        // Exact proven Inverted Cross arms during Phase 5 hold
                        renderRealPlayerArm(
                            bufferSource, packedLight, fpLeft, useJackalCrossPose,
                            1.0f, this.framePos, this.frameNrm, sc
                        );
                    } else {
                        renderRealPlayerArmInspect(
                            bufferSource, packedLight, fpLeft,
                            this.currentInspectProgress, inspectBlend, inspectCrossBlend,
                            isCasullRole, this.currentIsJackal, useJackalCrossPose, mirrorX,
                            this.framePos, this.frameNrm, sc
                        );
                    }
                    // Single-wield Casull: bring free opposite hand gently into view for barrel stroke (1.45-2.28s)
                    if (!this.currentDualInspect && isCasullRole
                        && this.currentInspectProgress >= 0.155f && this.currentInspectProgress <= 0.270f) {
                        renderSingleWieldStrokeArm(
                            bufferSource, packedLight, !fpLeft, this.currentInspectProgress, sc
                        );
                    }
                } else if (this.capturedFrame) {
                    renderRealPlayerArm(
                        bufferSource, packedLight, fpLeft, this.currentIsJackal,
                        crossBlend, this.framePos, this.frameNrm, sc
                    );
                }
            } else if ((tpRight || tpLeft) && this.currentReloading && hasTpCtx) {
                boolean shouldDrawStar = this.currentIsJackal || !this.currentDualReload;
                if (shouldDrawStar && this.currentReloadProgress >= 0.18f && this.currentReloadProgress <= 0.88f) {
                    renderThirdPersonPentagram(bufferSource, tpCtx, this.currentReloadProgress, sc);
                }
            }
        } finally {
            poseStack.pop();
            this.currentMode = ModelTransformationMode.NONE;
            this.currentReloading = false;
            this.currentDualReload = false;
            this.currentReloadProgress = -1.0f;
            this.currentInspecting = false;
            this.currentDualInspect = false;
            this.currentInspectProgress = -1.0f;
            this.currentInspectBlend = 0.0f;
            this.currentInspectCrossBlend = 0.0f;
            this.currentIsCasullRole = false;
            this.currentUseJackalCrossPose = false;
            this.currentIsJackal = false;
            this.currentCrossBlend = 0.0f;
            this.capturedFrame = false;
            this.tintR = 1.0f;
            this.tintG = 1.0f;
            this.tintB = 1.0f;
            this.boostFullBright = false;
        }
    }

    @Override
    public void renderRecursively(
        MatrixStack poseStack,
        HellsingGunItem animatable,
        GeoBone bone,
        RenderLayer renderType,
        VertexConsumerProvider bufferSource,
        VertexConsumer buffer,
        boolean isReRender,
        float partialTick,
        int packedLight,
        int packedOverlay,
        float red,
        float green,
        float blue,
        float alpha
    ) {
        boolean isFirstPerson = this.currentMode == ModelTransformationMode.FIRST_PERSON_RIGHT_HAND
            || this.currentMode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND;
        boolean isThirdPerson = this.currentMode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND
            || this.currentMode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND;

        float dampBlend = Math.max(this.currentCrossBlend, this.currentInspectCrossBlend);
        boolean dampBone = !isReRender && (isFirstPerson || isThirdPerson) && dampBlend > 0.001f;
        float savedRotX = 0.0f, savedRotY = 0.0f, savedRotZ = 0.0f;
        float savedPosX = 0.0f, savedPosY = 0.0f, savedPosZ = 0.0f;
        float savedScaleX = 1.0f, savedScaleY = 1.0f, savedScaleZ = 1.0f;
        if (dampBone) {
            savedRotX = bone.getRotX();
            savedRotY = bone.getRotY();
            savedRotZ = bone.getRotZ();
            savedPosX = bone.getPosX();
            savedPosY = bone.getPosY();
            savedPosZ = bone.getPosZ();
            savedScaleX = bone.getScaleX();
            savedScaleY = bone.getScaleY();
            savedScaleZ = bone.getScaleZ();

            float keep = MathHelper.clamp(1.0f - dampBlend, 0.0f, 1.0f);
            bone.setRotX(savedRotX * keep);
            bone.setRotY(savedRotY * keep);
            bone.setRotZ(savedRotZ * keep);
            bone.setPosX(savedPosX * keep);
            bone.setPosY(savedPosY * keep);
            bone.setPosZ(savedPosZ * keep);
            bone.setScaleX(MathHelper.lerp(dampBlend, savedScaleX, 1.0f));
            bone.setScaleY(MathHelper.lerp(dampBlend, savedScaleY, 1.0f));
            bone.setScaleZ(MathHelper.lerp(dampBlend, savedScaleZ, 1.0f));
        }

        int useLight = this.boostFullBright ? LightmapTextureManager.MAX_LIGHT_COORDINATE : packedLight;
        float useR = red * this.tintR;
        float useG = green * this.tintG;
        float useB = blue * this.tintB;

        try {
            if (!isReRender && !this.capturedFrame && isFirstPerson && "frame".equals(bone.getName())) {
                MatrixStack.Entry entry = poseStack.peek();
                this.framePos.set(entry.getPositionMatrix());
                this.frameNrm.set(entry.getNormalMatrix());
                this.capturedFrame = true;
            }

            super.renderRecursively(
                poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, useLight, packedOverlay, useR, useG, useB, alpha
            );
        } finally {
            if (dampBone) {
                bone.setRotX(savedRotX);
                bone.setRotY(savedRotY);
                bone.setRotZ(savedRotZ);
                bone.setPosX(savedPosX);
                bone.setPosY(savedPosY);
                bone.setPosZ(savedPosZ);
                bone.setScaleX(savedScaleX);
                bone.setScaleY(savedScaleY);
                bone.setScaleZ(savedScaleZ);
            }
        }
    }

    private static void buildFirstPersonCrossMatrix(boolean isJackal, boolean isLeftHand, Matrix4f out) {
        out.identity();
        if (isJackal) {
            float tx = isLeftHand ? -0.2023f : 0.2023f;
            out.translate(tx, -0.0875f, -1.1000f);
            out.rotateY((float) Math.toRadians(isLeftHand ? 90.0f : -90.0f));
            out.rotateX((float) Math.toRadians(90.0f));
            out.scale(0.56f);
        } else {
            float tx = isLeftHand ? -0.1837f : 0.1837f;
            out.translate(tx, -0.3437f, -0.9800f);
            out.rotateY((float) Math.toRadians(isLeftHand ? -90.0f : 90.0f));
            out.scale(0.62f);
        }
        out.translate(-0.5f, -0.51f, -0.5f);
    }

    private static void buildFirstPersonInspectMatrix(
        boolean isJackal, HellsingAnimationUtil.InspectPose pose, Matrix4f out
    ) {
        float balY = isJackal ? JACKAL_BAL_Y : CASULL_BAL_Y;
        float balZ = isJackal ? JACKAL_BAL_Z : CASULL_BAL_Z;
        out.identity()
            .translate(pose.cx, pose.cy, pose.cz)
            .rotateX((float) Math.toRadians(pose.camTiltXDeg))
            .rotateY((float) Math.toRadians(pose.yawDeg))
            .rotateX((float) Math.toRadians(pose.pitchDeg))
            .rotateZ((float) Math.toRadians(pose.rollDeg))
            .scale(pose.scale)
            .translate(0.0f, -balY, -balZ)
            .translate(-0.5f, -0.51f, -0.5f);
    }

    private static void blendMatricesSimple(
        Matrix4f a, Matrix4f b, float blend, Scratch sc, Matrix4f out
    ) {
        a.getTranslation(sc.t0);
        b.getTranslation(sc.t1);
        a.getScale(sc.s0);
        b.getScale(sc.s1);
        a.getNormalizedRotation(sc.q0).normalize();
        b.getNormalizedRotation(sc.q1).normalize();

        if (sc.q0.dot(sc.q1) < 0.0f) {
            sc.q1.set(-sc.q1.x, -sc.q1.y, -sc.q1.z, -sc.q1.w);
        }
        sc.t0.lerp(sc.t1, blend);
        sc.s0.lerp(sc.s1, blend);
        sc.q0.slerp(sc.q1, blend);
        out.translationRotateScale(sc.t0, sc.q0, sc.s0);
    }

    private static void blendPoseStackSimple(
        MatrixStack poseStack, Matrix4f targetMat, float blend, Scratch sc
    ) {
        MatrixStack.Entry entry = poseStack.peek();
        Matrix4f curMat = entry.getPositionMatrix();
        blendMatricesSimple(curMat, targetMat, blend, sc, sc.blended);
        curMat.set(sc.blended);
        sc.blended.getNormalizedRotation(sc.q0).normalize();
        entry.getNormalMatrix().set(sc.q0);
    }

    private static void applyThirdPersonInspectTransform(
        MatrixStack poseStack, float progress, float blend,
        boolean isCasullRole, boolean isRightHand, boolean mirrorX, Scratch sc
    ) {
        float side = isRightHand ? 1.0f : -1.0f;
        float spinDir = mirrorX ? 1.0f : -1.0f;
        float yawTilt = 0.0f;
        float pitchSpin = 0.0f;

        if (isCasullRole && progress >= HellsingAnimationUtil.P_ENTRANCE_END
            && progress < HellsingAnimationUtil.P_CASULL_END) {
            // Phase 2: Casull rotates 180 deg clearly in 3rd person too
            float u = (progress - HellsingAnimationUtil.P_ENTRANCE_END)
                / (HellsingAnimationUtil.P_CASULL_END - HellsingAnimationUtil.P_ENTRANCE_END);
            yawTilt = MathHelper.sin(u * MathHelper.PI) * 180.0f * side;
        } else if (!isCasullRole && progress >= HellsingAnimationUtil.P_CASULL_END
            && progress < HellsingAnimationUtil.P_JACKAL_END) {
            // Phase 3: Jackal performs deliberate 360 deg wrist spin
            float u = MathHelper.clamp((progress - 0.30f) / 0.11f, 0.0f, 1.0f);
            yawTilt = HellsingAnimationUtil.smootherstep(u) * 360.0f * (-side);
        } else if (progress >= HellsingAnimationUtil.P_JACKAL_END
            && progress < HellsingAnimationUtil.P_SPIN_END) {
            // Phase 4: Dual opposite spins (Casull CW, Jackal CCW) with smooth yaw envelope
            float u = MathHelper.clamp((progress - 0.4667f) / 0.1111f, 0.0f, 1.0f);
            float e = HellsingAnimationUtil.smootherstep(u);
            float envIn = HellsingAnimationUtil.smootherstep((progress - HellsingAnimationUtil.P_JACKAL_END) / 0.0223f);
            float envOut = 1.0f - HellsingAnimationUtil.smootherstep((progress - 0.5778f) / 0.0333f);
            float env = envIn * envOut;
            pitchSpin = (isCasullRole ? -360.0f : 360.0f) * spinDir * e;
            yawTilt = (isCasullRole ? -20.0f : 20.0f) * (-spinDir) * env;
        }

        sc.auxQ.identity()
            .rotateY((float) Math.toRadians(yawTilt * blend))
            .rotateX((float) Math.toRadians(pitchSpin * blend));
        poseStack.translate(0.0f, 0.04f * blend, -0.04f * blend);
        poseStack.multiply(sc.auxQ);
    }

    private static void buildThirdPersonCrossMatrix(
        Matrix4f bodyPos,
        boolean useJackalCrossPose,
        boolean isActualJackal,
        boolean isLeftHand,
        Scratch sc,
        Matrix4f out
    ) {
        float gunScale = useJackalCrossPose ? 0.58f : 0.62f;
        sc.gripLocal.set(0.0f, 1.0f / 16.0f, (isActualJackal ? 3.6f : 3.5f) / 16.0f);

        if (!useJackalCrossPose && !isLeftHand) {
            sc.palmFv.set(-0.185f, -0.159f, 0.540f);
            sc.barrelFv.set(1.0f, 0.0f, 0.0f);
            sc.upFv.set(0.0f, 1.0f, 0.0f);
        } else if (useJackalCrossPose && isLeftHand) {
            sc.palmFv.set(-0.022f, -0.058f, 0.415f);
            sc.barrelFv.set(0.0f, 1.0f, 0.0f);
            sc.upFv.set(1.0f, 0.0f, 0.0f);
        } else if (!useJackalCrossPose) {
            sc.palmFv.set(0.185f, -0.159f, 0.540f);
            sc.barrelFv.set(-1.0f, 0.0f, 0.0f);
            sc.upFv.set(0.0f, 1.0f, 0.0f);
        } else {
            sc.palmFv.set(0.022f, -0.058f, 0.415f);
            sc.barrelFv.set(0.0f, 1.0f, 0.0f);
            sc.upFv.set(-1.0f, 0.0f, 0.0f);
        }

        sc.palmM.set(sc.palmFv.x, -sc.palmFv.y, -sc.palmFv.z);
        sc.zAx.set(-sc.barrelFv.x, sc.barrelFv.y, sc.barrelFv.z).normalize();
        sc.yAx.set(sc.upFv.x, -sc.upFv.y, -sc.upFv.z).normalize();
        sc.xAx.set(sc.yAx).cross(sc.zAx).normalize();
        sc.yAx.set(sc.zAx).cross(sc.xAx).normalize();

        sc.rot.set(
            sc.xAx.x, sc.xAx.y, sc.xAx.z, 0.0f,
            sc.yAx.x, sc.yAx.y, sc.yAx.z, 0.0f,
            sc.zAx.x, sc.zAx.y, sc.zAx.z, 0.0f,
            0.0f,     0.0f,     0.0f,     1.0f
        );

        sc.scaledGrip.set(sc.gripLocal).mul(gunScale);
        sc.rot.transformDirection(sc.scaledGrip);
        sc.originM.set(sc.palmM).sub(sc.scaledGrip);

        sc.local.identity()
            .translate(sc.originM)
            .mul(sc.rot)
            .scale(gunScale)
            .translate(-0.5f, -0.51f, -0.5f);

        out.set(bodyPos).mul(sc.local);
    }

    private static void blendPoseStackTo(
        MatrixStack poseStack,
        Matrix4f targetMat,
        float blend,
        float progress,
        boolean isJackal,
        boolean isDual,
        boolean isFirstPerson,
        boolean isLeftHand,
        Scratch sc
    ) {
        MatrixStack.Entry entry = poseStack.peek();
        Matrix4f idleMat = entry.getPositionMatrix();

        idleMat.getTranslation(sc.t0);
        targetMat.getTranslation(sc.t1);
        idleMat.getScale(sc.s0);
        targetMat.getScale(sc.s1);
        idleMat.getNormalizedRotation(sc.q0).normalize();
        targetMat.getNormalizedRotation(sc.q1).normalize();

        if (sc.q0.dot(sc.q1) < 0.0f) {
            sc.q1.set(-sc.q1.x, -sc.q1.y, -sc.q1.z, -sc.q1.w);
        }

        sc.t0.lerp(sc.t1, blend);
        sc.s0.lerp(sc.s1, blend);
        sc.q0.slerp(sc.q1, blend);

        if (isFirstPerson) {
            float arc = MathHelper.sin(blend * MathHelper.PI);
            float side = isLeftHand ? -1.0f : 1.0f;
            sc.t0.x += arc * side * 0.022f;
            sc.t0.y += arc * (isJackal ? 0.036f : 0.024f);
            sc.t0.z -= arc * 0.032f;
            float twistDeg = (isJackal ? -9.5f : 8.0f) * side * arc;
            sc.q0.rotateZ((float) Math.toRadians(twistDeg));

            float imp = HellsingAnimationUtil.computeLockImpulse(progress, isJackal, isDual);
            if (Math.abs(imp) > 0.0005f) {
                sc.t0.y -= imp * (isJackal ? 0.015f : 0.011f);
                sc.t0.z -= imp * 0.018f;
                sc.q0.rotateX((float) Math.toRadians(imp * (isJackal ? -1.6f : 1.2f)));
            }

            float holdEnv = HellsingAnimationUtil.computeHoldEnvelope(progress);
            if (holdEnv > 0.001f) {
                float phase = progress * 19.0f + (isJackal ? 0.0f : 0.45f);
                sc.t0.y += MathHelper.sin(phase) * 0.0055f * holdEnv;
                sc.t0.z += MathHelper.cos(phase * 0.7f) * 0.0030f * holdEnv;
            }
        } else {
            float arc = MathHelper.sin(blend * MathHelper.PI);
            sc.t0.y -= arc * 0.018f;
            float imp = HellsingAnimationUtil.computeLockImpulse(progress, isJackal, isDual);
            if (Math.abs(imp) > 0.0005f) {
                sc.t0.z += imp * 0.012f;
            }
            float holdEnv = HellsingAnimationUtil.computeHoldEnvelope(progress);
            if (holdEnv > 0.001f) {
                sc.t0.y += MathHelper.sin(progress * 19.0f) * 0.0035f * holdEnv;
            }
        }

        sc.blended.translationRotateScale(sc.t0, sc.q0, sc.s0);
        idleMat.set(sc.blended);
        entry.getNormalMatrix().set(sc.q0);
    }

    private static void computeGripWorld(
        HellsingAnimationUtil.InspectPose pose, boolean isJackal, Scratch sc, Vector3f out
    ) {
        float balY = isJackal ? JACKAL_BAL_Y : CASULL_BAL_Y;
        float balZ = isJackal ? JACKAL_BAL_Z : CASULL_BAL_Z;
        sc.auxQ.identity()
            .rotateX((float) Math.toRadians(pose.camTiltXDeg))
            .rotateY((float) Math.toRadians(pose.yawDeg))
            .rotateX((float) Math.toRadians(pose.pitchDeg))
            .rotateZ((float) Math.toRadians(pose.rollDeg));
        out.set(GRIP_PIV_X, (GRIP_PIV_Y - balY) * pose.scale, (GRIP_PIV_Z - balZ) * pose.scale);
        sc.auxQ.transform(out);
        out.add(pose.cx, pose.cy, pose.cz);
    }

    private static void buildLookAlongArmMatrix(
        Vector3f wrist, Vector3f elbow, Vector3f zHint, float handCX, float armW, Scratch sc, Matrix4f out
    ) {
        sc.yAx.set(wrist).sub(elbow);
        float len = sc.yAx.length();
        if (len < 1.0e-4f) {
            sc.yAx.set(0.0f, 1.0f, 0.0f);
            len = 0.5f;
        } else {
            sc.yAx.mul(1.0f / len);
        }

        sc.xAx.set(sc.yAx).cross(zHint);
        if (sc.xAx.lengthSquared() < 1.0e-5f) {
            sc.xAx.set(sc.yAx).cross(0.0f, 1.0f, 0.0f);
        }
        sc.xAx.normalize();
        sc.zAx.set(sc.xAx).cross(sc.yAx).normalize();

        sc.rot.set(
            sc.xAx.x, sc.xAx.y, sc.xAx.z, 0.0f,
            sc.yAx.x, sc.yAx.y, sc.yAx.z, 0.0f,
            sc.zAx.x, sc.zAx.y, sc.zAx.z, 0.0f,
            0.0f,     0.0f,     0.0f,     1.0f
        );
        float scaleY = MathHelper.clamp(len / PLAYER_ARM_LEN, 0.65f, 1.95f);
        out.identity()
            .translate(wrist)
            .mul(sc.rot)
            .scale(armW, scaleY, armW)
            .translate(-handCX, -0.625f, 0.0f);
    }

    private static void renderRealPlayerArmInspect(
        VertexConsumerProvider bufferSource,
        int packedLight,
        boolean isVisualLeft,
        float progress,
        float inspectBlend,
        float inspectCrossBlend,
        boolean isCasullRole,
        boolean isJackal,
        boolean useJackalCrossPose,
        boolean mirrorX,
        Matrix4f bonePos,
        Matrix3f boneNrm,
        Scratch sc
    ) {
        MinecraftClient client = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        if (!(client.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerEntityRenderer playerRenderer)) {
            return;
        }

        PlayerEntityModel<AbstractClientPlayerEntity> model = playerRenderer.getModel();
        boolean isSlim = "slim".equals(player.getModel());
        Identifier skin = player.getSkinTexture();
        float side = isVisualLeft ? -1.0f : 1.0f;
        float halfPx = isSlim ? 0.03125f : 0.0625f;
        float handCX = isVisualLeft ? halfPx : -halfPx;

        HellsingAnimationUtil.sampleInspectPose(progress, isCasullRole, mirrorX, sc.armGunPose);
        computeGripWorld(sc.armGunPose, isJackal, sc, sc.gripWorld);
        float att = sc.armGunPose.armAttach;

        // When spinning (armAttach < 1), ease wrist gracefully beneath the spinning gun balance point
        float palmX = sc.armGunPose.cx;
        float palmY = Math.min(-0.265f, sc.armGunPose.cy - 0.145f);
        float palmZ = sc.armGunPose.cz + 0.03f;
        sc.wrist.set(
            MathHelper.lerp(att, palmX, sc.gripWorld.x),
            MathHelper.lerp(att, palmY, sc.gripWorld.y),
            MathHelper.lerp(att, palmZ, sc.gripWorld.z)
        );

        sc.elbow.set(side * 0.72f, -0.66f, -0.32f);
        sc.zHint.set(side * 0.22f, 0.16f, -0.96f);

        buildLookAlongArmMatrix(sc.wrist, sc.elbow, sc.zHint, handCX, INSPECT_ARM_W, sc, sc.armTarget);

        // Build idle / cross grip arm matrix attached to bonePos so endpoints AND Phase 5 cross match perfectly
        MatrixStack outStack = sc.armStack;
        boolean blendToBone = (inspectBlend < 0.999f) || (inspectCrossBlend > 0.001f);
        if (blendToBone) {
            float targetRotX = useJackalCrossPose ? -52.0f : -48.0f;
            float targetRotY = useJackalCrossPose ? 12.0f : -20.0f;
            float targetScaleL = useJackalCrossPose ? 1.75f : 1.90f;

            float rotX = MathHelper.lerp(inspectCrossBlend, ARM_ROT_X_IDLE, targetRotX);
            float rotY = MathHelper.lerp(inspectCrossBlend, ARM_ROT_Y_IDLE, targetRotY);
            float scaleL = MathHelper.lerp(inspectCrossBlend, ARM_SCALE_L_IDLE, targetScaleL);

            outStack.peek().getPositionMatrix().set(bonePos);
            outStack.peek().getNormalMatrix().set(boneNrm);
            sc.auxQ.identity().rotateY((float) Math.toRadians(side * rotY));
            sc.auxQ2.identity().rotateX((float) Math.toRadians(rotX));
            outStack.translate(GRIP_PIV_X, GRIP_PIV_Y, GRIP_PIV_Z);
            outStack.multiply(sc.auxQ);
            outStack.multiply(sc.auxQ2);
            outStack.scale(ARM_SCALE_W, scaleL, ARM_SCALE_W);
            outStack.translate(-handCX, -0.625f, 0.0f);

            float wLook = inspectCrossBlend > 0.001f
                ? (1.0f - inspectCrossBlend)
                : inspectBlend;
            blendPoseStackSimple(outStack, sc.armTarget, wLook, sc);
        } else {
            outStack.peek().getPositionMatrix().set(sc.armTarget);
            sc.armTarget.getNormalizedRotation(sc.q0).normalize();
            outStack.peek().getNormalMatrix().set(sc.q0);
        }

        ModelPart arm = isVisualLeft ? model.leftArm : model.rightArm;
        ModelPart sleeve = isVisualLeft ? model.leftSleeve : model.rightSleeve;
        PlayerModelPart sleevePart = isVisualLeft ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE;

        renderCleanPart(arm, outStack, bufferSource.getBuffer(RenderLayer.getEntitySolid(skin)), packedLight);
        if (player.isPartVisible(sleevePart)) {
            renderCleanPart(sleeve, outStack, bufferSource.getBuffer(RenderLayer.getEntityTranslucent(skin)), packedLight);
        }
    }

    /** Free hand gracefully rises from off-screen to stroke along Casull's slide in single-wield Phase 2. */
    private static void renderSingleWieldStrokeArm(
        VertexConsumerProvider bufferSource,
        int packedLight,
        boolean isVisualLeft,
        float progress,
        Scratch sc
    ) {
        MinecraftClient client = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        if (!(client.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerEntityRenderer playerRenderer)) {
            return;
        }
        PlayerEntityModel<AbstractClientPlayerEntity> model = playerRenderer.getModel();
        boolean isSlim = "slim".equals(player.getModel());
        Identifier skin = player.getSkinTexture();
        float side = isVisualLeft ? -1.0f : 1.0f;
        float halfPx = isSlim ? 0.03125f : 0.0625f;
        float handCX = isVisualLeft ? halfPx : -halfPx;

        float u = MathHelper.clamp((progress - 0.155f) / 0.115f, 0.0f, 1.0f);
        float enter = MathHelper.sin(u * MathHelper.PI);
        float sweep = MathHelper.lerp(u, -0.09f, +0.16f);

        sc.hidePos.set(side * 0.56f, -0.88f, -0.54f);
        sc.wrist.set(
            MathHelper.lerp(enter, sc.hidePos.x, sweep * (-side)),
            MathHelper.lerp(enter, sc.hidePos.y, -0.105f),
            MathHelper.lerp(enter, sc.hidePos.z, -0.90f)
        );
        sc.elbow.set(side * 0.72f, -0.66f, -0.32f);
        sc.zHint.set(side * 0.35f, 0.20f, -0.92f);

        buildLookAlongArmMatrix(sc.wrist, sc.elbow, sc.zHint, handCX, INSPECT_ARM_W, sc, sc.armTarget);
        MatrixStack outStack = sc.armStack;
        outStack.peek().getPositionMatrix().set(sc.armTarget);
        sc.armTarget.getNormalizedRotation(sc.q0).normalize();
        outStack.peek().getNormalMatrix().set(sc.q0);

        ModelPart arm = isVisualLeft ? model.leftArm : model.rightArm;
        ModelPart sleeve = isVisualLeft ? model.leftSleeve : model.rightSleeve;
        PlayerModelPart sleevePart = isVisualLeft ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE;

        renderCleanPart(arm, outStack, bufferSource.getBuffer(RenderLayer.getEntitySolid(skin)), packedLight);
        if (player.isPartVisible(sleevePart)) {
            renderCleanPart(sleeve, outStack, bufferSource.getBuffer(RenderLayer.getEntityTranslucent(skin)), packedLight);
        }
    }

    private static void renderRealPlayerArm(
        VertexConsumerProvider bufferSource,
        int packedLight,
        boolean isLeftModel,
        boolean isJackal,
        float crossBlend,
        Matrix4f bonePos,
        Matrix3f boneNrm,
        Scratch sc
    ) {
        MinecraftClient client = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }
        if (!(client.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerEntityRenderer playerRenderer)) {
            return;
        }

        PlayerEntityModel<AbstractClientPlayerEntity> model = playerRenderer.getModel();
        boolean isSlim = "slim".equals(player.getModel());
        Identifier skin = player.getSkinTexture();
        float side = isLeftModel ? -1.0f : 1.0f;

        float targetRotX = isJackal ? -52.0f : -48.0f;
        float targetRotY = isJackal ? 12.0f : -20.0f;
        float targetScaleL = isJackal ? 1.75f : 1.90f;

        float armArc = MathHelper.sin(crossBlend * MathHelper.PI);
        float armRotX = MathHelper.lerp(crossBlend, ARM_ROT_X_IDLE, targetRotX) - armArc * 6.5f;
        float armRotY = MathHelper.lerp(crossBlend, ARM_ROT_Y_IDLE, targetRotY) + armArc * (isJackal ? 5.0f : -4.0f);
        float armScaleL = MathHelper.lerp(crossBlend, ARM_SCALE_L_IDLE, targetScaleL);

        MatrixStack matrices = sc.armStack;
        matrices.peek().getPositionMatrix().set(bonePos);
        matrices.peek().getNormalMatrix().set(boneNrm);

        sc.auxQ.identity().rotateY((float) Math.toRadians(side * armRotY));
        sc.auxQ2.identity().rotateX((float) Math.toRadians(armRotX));

        matrices.translate(GRIP_PIV_X, GRIP_PIV_Y, GRIP_PIV_Z);
        matrices.multiply(sc.auxQ);
        matrices.multiply(sc.auxQ2);
        matrices.scale(ARM_SCALE_W, armScaleL, ARM_SCALE_W);

        float halfPx = isSlim ? 0.03125f : 0.0625f;
        float handCX = isLeftModel ? halfPx : -halfPx;
        matrices.translate(-handCX, -0.625f, 0.0f);

        ModelPart arm = isLeftModel ? model.leftArm : model.rightArm;
        ModelPart sleeve = isLeftModel ? model.leftSleeve : model.rightSleeve;
        PlayerModelPart sleevePart = isLeftModel ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE;

        renderCleanPart(arm, matrices, bufferSource.getBuffer(RenderLayer.getEntitySolid(skin)), packedLight);
        if (player.isPartVisible(sleevePart)) {
            renderCleanPart(sleeve, matrices, bufferSource.getBuffer(RenderLayer.getEntityTranslucent(skin)), packedLight);
        }
    }

    private void renderThirdPersonPentagram(
        VertexConsumerProvider bufferSource,
        ThirdPersonCtx tpCtx,
        float progress,
        Scratch sc
    ) {
        HellsingAnimationUtil.PentagramState ps = HellsingAnimationUtil.computePentagramState(progress, true);
        if (ps == null) {
            return;
        }
        int alpha = MathHelper.clamp((int) (ps.alpha * 255.0f), 0, 255);
        if (alpha <= 2) {
            return;
        }

        boolean swapped = this.currentIsJackal ? (tpCtx.arm == Arm.RIGHT) : (tpCtx.arm == Arm.LEFT);
        float cx = swapped ? -0.135f : 0.135f;
        float cy = -0.009f;
        float cz = -0.285f;
        float h = ps.scale * 0.54f;

        MatrixStack starStack = sc.starStack;
        starStack.peek().getPositionMatrix().set(tpCtx.bodyPos);
        starStack.peek().getNormalMatrix().set(tpCtx.bodyNrm);
        sc.auxQ.identity().rotateZ((float) Math.toRadians(ps.swayDeg));
        starStack.translate(cx, cy, cz);
        starStack.multiply(sc.auxQ);
        cx = 0.0f;
        cy = 0.0f;
        cz = 0.0f;
        Matrix4f posMat = starStack.peek().getPositionMatrix();
        Matrix3f nrmMat = starStack.peek().getNormalMatrix();
        VertexConsumer vc = bufferSource.getBuffer(RenderLayer.getEntityTranslucent(PENTAGRAM_TEX));
        int fullBright = LightmapTextureManager.MAX_LIGHT_COORDINATE;

        vc.vertex(posMat, cx - h, cy + h, cz).color(255, 255, 255, alpha).texture(0.0f, 1.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, -1.0f).next();
        vc.vertex(posMat, cx + h, cy + h, cz).color(255, 255, 255, alpha).texture(1.0f, 1.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, -1.0f).next();
        vc.vertex(posMat, cx + h, cy - h, cz).color(255, 255, 255, alpha).texture(1.0f, 0.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, -1.0f).next();
        vc.vertex(posMat, cx - h, cy - h, cz).color(255, 255, 255, alpha).texture(0.0f, 0.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, -1.0f).next();

        vc.vertex(posMat, cx + h, cy + h, cz).color(255, 255, 255, alpha).texture(1.0f, 1.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, 1.0f).next();
        vc.vertex(posMat, cx - h, cy + h, cz).color(255, 255, 255, alpha).texture(0.0f, 1.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, 1.0f).next();
        vc.vertex(posMat, cx - h, cy - h, cz).color(255, 255, 255, alpha).texture(0.0f, 0.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, 1.0f).next();
        vc.vertex(posMat, cx + h, cy - h, cz).color(255, 255, 255, alpha).texture(1.0f, 0.0f)
            .overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(nrmMat, 0.0f, 0.0f, 1.0f).next();
    }

    private static void renderCleanPart(
        ModelPart part,
        MatrixStack matrices,
        VertexConsumer buffer,
        int light
    ) {
        float px = part.pivotX, py = part.pivotY, pz = part.pivotZ;
        float pitch = part.pitch, yaw = part.yaw, roll = part.roll;
        boolean vis = part.visible;
        part.pivotX = 0.0f;
        part.pivotY = 0.0f;
        part.pivotZ = 0.0f;
        part.pitch = 0.0f;
        part.yaw = 0.0f;
        part.roll = 0.0f;
        part.visible = true;
        try {
            part.render(matrices, buffer, light, OverlayTexture.DEFAULT_UV);
        } finally {
            part.pivotX = px;
            part.pivotY = py;
            part.pivotZ = pz;
            part.pitch = pitch;
            part.yaw = yaw;
            part.roll = roll;
            part.visible = vis;
        }
    }
}
