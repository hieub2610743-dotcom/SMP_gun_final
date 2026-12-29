package com.example.matchlock_mod.client;

import com.example.matchlock_mod.item.RepeatingFlintlockPistolItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.PlayerModelPart;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoItemRenderer;

/**
 * Renderer GeckoLib 4 for Repeating Flintlock Pistol (Lorenzoni 6-Shot).
 * - First-person view (both single-handed and dual-wield):
 *   Grip is aligned directly at the trigger guard and upper stock neck.
 *   During inspect, the `gun_spin` bone (child of `root`, separate from `right_arm`/`left_arm`)
 *   spins 3 full turns (1080 deg) around the trigger pin while the real arm only lifts slightly with `root`,
 *   never twisting the shoulder or flipping the arm.
 */
public class RepeatingFlintlockPistolRenderer extends GeoItemRenderer<RepeatingFlintlockPistolItem> {
    // Arm bone pivot at trigger guard / upper grip (Minecraft item space, X negated from Bedrock)
    private static final float RIGHT_ARM_PIV_X = 0.14000f / 16.0f;
    private static final float RIGHT_ARM_PIV_Y = 3.05000f / 16.0f;
    private static final float RIGHT_ARM_PIV_Z = 1.15000f / 16.0f;

    private static final float LEFT_ARM_PIV_X  = -0.14000f / 16.0f;
    private static final float LEFT_ARM_PIV_Y  = 3.05000f / 16.0f;
    private static final float LEFT_ARM_PIV_Z  = 1.15000f / 16.0f;

    // Forearm offset & rotation (gripping near trigger guard with sleeve visible at lower screen edge)
    private static final float ARM_OFF_X   = -0.00500f;
    private static final float ARM_OFF_Y   = -0.01500f;
    private static final float ARM_OFF_Z   = -0.01000f;
    private static final float ARM_ROT_Y   = 18.00f;
    private static final float ARM_ROT_X   = -65.00f;
    private static final float ARM_ROT_Z   = 0.00f;
    private static final float ARM_SCALE_W = 0.860f;
    private static final float ARM_SCALE_L = 1.050f;

    private ModelTransformationMode currentMode = ModelTransformationMode.NONE;
    private boolean capturedRightArm = false;
    private boolean capturedLeftArm  = false;
    private final Matrix4f rightArmPos = new Matrix4f();
    private final Matrix3f rightArmNrm = new Matrix3f();
    private final Matrix4f leftArmPos  = new Matrix4f();
    private final Matrix3f leftArmNrm  = new Matrix3f();

    public RepeatingFlintlockPistolRenderer() {
        super(new RepeatingFlintlockPistolModel());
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
        this.capturedRightArm = false;
        this.capturedLeftArm  = false;
        try {
            super.render(stack, transformType, poseStack, bufferSource, packedLight, packedOverlay);
            boolean fpRight = (transformType == ModelTransformationMode.FIRST_PERSON_RIGHT_HAND);
            boolean fpLeft  = (transformType == ModelTransformationMode.FIRST_PERSON_LEFT_HAND);
            if (fpRight && this.capturedRightArm) {
                renderPlayerArm(bufferSource, packedLight, false, this.rightArmPos, this.rightArmNrm);
            } else if (fpLeft && this.capturedLeftArm) {
                renderPlayerArm(bufferSource, packedLight, true, this.leftArmPos, this.leftArmNrm);
            }
        } finally {
            this.currentMode = ModelTransformationMode.NONE;
            this.capturedRightArm = false;
            this.capturedLeftArm  = false;
        }
    }

    @Override
    public void renderRecursively(
        MatrixStack poseStack,
        RepeatingFlintlockPistolItem animatable,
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
        String name = bone.getName();
        boolean isRightArmGroup = "right_arm".equals(name) || "right_arm_wide".equals(name) || "right_arm_slim".equals(name);
        boolean isLeftArmGroup  = "left_arm".equals(name)  || "left_arm_wide".equals(name)  || "left_arm_slim".equals(name);

        if (isRightArmGroup || isLeftArmGroup) {
            boolean fpRight = (this.currentMode == ModelTransformationMode.FIRST_PERSON_RIGHT_HAND);
            boolean fpLeft  = (this.currentMode == ModelTransformationMode.FIRST_PERSON_LEFT_HAND);

            if ((isRightArmGroup && !fpRight) || (isLeftArmGroup && !fpLeft)) {
                return;
            }

            if ("right_arm".equals(name) || "left_arm".equals(name)) {
                super.renderRecursively(
                    poseStack, animatable, bone, renderType, bufferSource, buffer,
                    isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha
                );
                return;
            }

            if (!isReRender) {
                MatrixStack.Entry entry = poseStack.peek();
                if ("right_arm_wide".equals(name) && !this.capturedRightArm) {
                    this.rightArmPos.set(entry.getPositionMatrix());
                    this.rightArmNrm.set(entry.getNormalMatrix());
                    this.capturedRightArm = true;
                } else if ("left_arm_wide".equals(name) && !this.capturedLeftArm) {
                    this.leftArmPos.set(entry.getPositionMatrix());
                    this.leftArmNrm.set(entry.getNormalMatrix());
                    this.capturedLeftArm = true;
                }
            }
            return;
        }

        super.renderRecursively(
            poseStack, animatable, bone, renderType, bufferSource, buffer,
            isReRender, partialTick, packedLight, packedOverlay, red, green, blue, alpha
        );
    }

    private static void renderPlayerArm(
        VertexConsumerProvider bufferSource,
        int packedLight,
        boolean isLeftModel,
        Matrix4f bonePos,
        Matrix3f boneNrm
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
        float pivX = isLeftModel ? LEFT_ARM_PIV_X : RIGHT_ARM_PIV_X;
        float pivY = isLeftModel ? LEFT_ARM_PIV_Y : RIGHT_ARM_PIV_Y;
        float pivZ = isLeftModel ? LEFT_ARM_PIV_Z : RIGHT_ARM_PIV_Z;

        MatrixStack matrices = new MatrixStack();
        matrices.peek().getPositionMatrix().set(bonePos);
        matrices.peek().getNormalMatrix().set(boneNrm);

        matrices.translate(pivX, pivY, pivZ);
        matrices.translate(side * ARM_OFF_X, ARM_OFF_Y, ARM_OFF_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * ARM_ROT_Y));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(ARM_ROT_X));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * ARM_ROT_Z));
        matrices.scale(ARM_SCALE_W, ARM_SCALE_L, ARM_SCALE_W);

        float halfPx = isSlim ? 0.03125f : 0.0625f;
        float handCX = isLeftModel ? halfPx : -halfPx;
        matrices.translate(-handCX, -0.625f, 0.0f);

        ModelPart arm    = isLeftModel ? model.leftArm    : model.rightArm;
        ModelPart sleeve = isLeftModel ? model.leftSleeve : model.rightSleeve;

        PlayerModelPart sleevePart = isLeftModel ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE;
        renderCleanArmPart(arm,    matrices, bufferSource.getBuffer(RenderLayer.getEntitySolid(skin)),       packedLight);
        if (player.isPartVisible(sleevePart)) {
            renderCleanArmPart(sleeve, matrices, bufferSource.getBuffer(RenderLayer.getEntityTranslucent(skin)), packedLight);
        }
    }

    private static void renderCleanArmPart(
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
