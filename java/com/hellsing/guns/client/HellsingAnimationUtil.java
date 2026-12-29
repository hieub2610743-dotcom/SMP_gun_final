package com.hellsing.guns.client;

import com.hellsing.guns.item.HellsingGunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;

import java.util.WeakHashMap;

/**
 * Client-only 60/144/240 FPS animation smoothing & procedural spline utilities (v17).
 *
 * Implements "Alucard - The Crimson Ritual" (9.0s = 180 ticks):
 *   Phase 1 (0.0-1.0s | p 0.000-0.111): The Entrance - lift both guns cleanly to chest; slight head bow.
 *   Phase 2 (1.0-2.5s | p 0.111-0.278): Casull Inspection - Casull rises front-center, rotates 180 deg,
 *                                       subtle barrel stroke + highlight sheen + click at 2.20s.
 *   Phase 3 (2.5-4.0s | p 0.278-0.444): Jackal Inspection - Jackal rises face height, deliberate 360 deg
 *                                       wrist spin + proud showcase + crimson flash + click at 3.70s.
 *   Phase 4 (4.0-5.5s | p 0.444-0.611): Dual Gun Spin - Casull spins CLOCKWISE, Jackal COUNTER-CLOCKWISE
 *                                       in symmetric side-profile wheels, crimson trails, crisp catch.
 *   Phase 5 (5.5-7.5s | p 0.611-0.833): Reverse Cross - blends directly into exact proven Inverted Cross
 *                                       matrices (~0.84s hold), dark smoke + red glow + 3-block-radius
 *                                       ground Inverted Pentagram beneath the player's feet.
 *   Phase 6 (7.5-9.0s | p 0.833-1.000): The Immortal - split & lower smoothly back to exact idle pose,
 *                                       proud head lift, brief crimson eye flash (8.48-8.91s), final click.
 *                                       All particles stop at p=0.855 (7.70s), well before animation end.
 */
public final class HellsingAnimationUtil {
    public static final float INSPECT_PARTICLE_END = 0.855f; // 7.70s (1.30s clear tail before 9.0s end)

    // Phase boundaries (t / 9.0s)
    public static final float P_ENTRANCE_END = 1.0f / 9.0f;   // 0.1111
    public static final float P_CASULL_END   = 2.5f / 9.0f;   // 0.2778
    public static final float P_JACKAL_END   = 4.0f / 9.0f;   // 0.4444
    public static final float P_SPIN_END     = 5.5f / 9.0f;   // 0.6111
    public static final float P_CROSS_END    = 7.5f / 9.0f;   // 0.8333

    private static final class SmoothState {
        float progress = -1.0f;
        long lastNanos = 0L;
        long lastFrameId = 0L;
        int lastTotalTicks = 0;
        Item lastItem = null;
    }

    private static final class EntityArmStates {
        final SmoothState right = new SmoothState();
        final SmoothState left = new SmoothState();
    }

    public static final class PentagramState {
        public final float alpha;
        public final float scale;
        public final float swayDeg;

        public PentagramState(float alpha, float scale, float swayDeg) {
            this.alpha = alpha;
            this.scale = scale;
            this.swayDeg = swayDeg;
        }
    }

    /**
     * First-person camera-space inspect keyframe pose (zero per-frame heap allocation).
     * Canonical orientation:
     *   - CASULL starts on VISUAL RIGHT (+0.485, -0.251, -1.116)
     *   - JACKAL starts on VISUAL LEFT  (-0.485, -0.257, -1.161)
     * If the player holds Casull in their visual LEFT hand, mirrorX = true automatically
     * mirrors X, yawDeg, rollDeg, AND flips Dual-Spin pitchDeg sign so:
     *   - Casull ALWAYS spins CLOCKWISE from the viewer's perspective.
     *   - Jackal ALWAYS spins COUNTER-CLOCKWISE from the viewer's perspective.
     *
     * Components: [t, cx, cy, cz, yawDeg, pitchDeg, rollDeg, scale, armAttach, camTiltXDeg]
     */
    public static final class InspectPose {
        public float cx, cy, cz;
        public float yawDeg, pitchDeg, rollDeg;
        public float scale;
        public float armAttach;
        public float camTiltXDeg;
    }

    // CASULL (white/silver .454) - canonical RIGHT hand (+X)
    private static final float[][] CASULL_INSPECT_KFS = {
        // Phase 1: The Entrance (0.0-1.0s | p 0.000-0.111) - crisp noble rise to chest
        {0.0000f, +0.485f, -0.251f, -1.116f,    0.0f,    0.0f,   0.0f, 0.62f, 1.00f, 0.0f},
        {0.0556f, +0.440f, -0.265f, -1.075f,   -6.0f,   -4.0f,  -4.0f, 0.60f, 1.00f, 0.0f},
        {0.1111f, +0.405f, -0.195f, -1.050f,  -12.0f,    4.0f,  -6.0f, 0.59f, 1.00f, 0.0f},

        // Phase 2: Casull Inspection (1.0-2.5s | p 0.111-0.278) - front-center 180 deg turn + stroke glide
        {0.1556f, +0.110f, -0.105f, -0.960f,  -90.0f,    6.0f,  -8.0f, 0.55f, 0.90f, 0.0f},
        {0.1944f, +0.065f, -0.090f, -0.945f, -172.0f,    4.0f, -11.0f, 0.54f, 0.85f, 0.0f},
        {0.2278f, +0.095f, -0.098f, -0.955f, -180.0f,    2.0f,  -8.0f, 0.54f, 0.90f, 0.0f},
        {0.2444f, +0.088f, -0.094f, -0.952f, -180.0f,    4.0f,  -6.0f, 0.55f, 1.00f, 0.0f}, // 2.20s click stop (tick 44)
        {0.2778f, +0.185f, -0.175f, -1.005f,  -90.0f,    2.0f,  -6.0f, 0.56f, 1.00f, 0.0f},

        // Phase 3: Jackal Inspection (2.5-4.0s | p 0.278-0.444) - Casull lowers calmly in frame
        {0.3222f, +0.425f, -0.325f, -1.095f,  -16.0f,   -8.0f,  -9.0f, 0.58f, 1.00f, 0.0f},
        {0.4056f, +0.435f, -0.335f, -1.100f,  -18.0f,   -9.0f,  -9.0f, 0.58f, 1.00f, 0.0f},
        {0.4444f, +0.385f, -0.255f, -1.075f,  -45.0f,   -4.0f,  -4.0f, 0.56f, 1.00f, 0.0f},

        // Phase 4: Dual Gun Spin (4.0-5.5s | p 0.444-0.611) - Casull yaw=-75, pitch 0->-360 = CLOCKWISE!
        {0.4667f, +0.345f, -0.180f, -1.035f,  -75.0f,    0.0f,   0.0f, 0.52f, 0.85f, 0.0f},
        {0.5000f, +0.340f, -0.155f, -1.020f,  -75.0f, -120.0f,   0.0f, 0.51f, 0.22f, 0.0f},
        {0.5333f, +0.340f, -0.150f, -1.015f,  -75.0f, -240.0f,   0.0f, 0.51f, 0.22f, 0.0f},
        {0.5778f, +0.345f, -0.195f, -1.035f,  -75.0f, -360.0f,   0.0f, 0.53f, 0.90f, 0.0f},
        {0.5833f, +0.345f, -0.215f, -1.040f,  -72.0f, -364.0f,  -2.0f, 0.54f, 1.00f, 0.0f}, // 5.25s catch (tick 105)
        {0.6111f, +0.310f, -0.220f, -1.025f,  -45.0f, -360.0f,  -2.0f, 0.56f, 1.00f, 0.0f},

        // Phase 5: Reverse Cross (5.5-7.5s | p 0.611-0.833) - exact 0.0 deg / 0.000m match to buildFirstPersonCrossMatrix
        // Horizontal bar pointing left (-X): yaw = +90 deg, pitch = -360 (0 deg), balance-point center (+0.0002, -0.2439, -0.9800)
        {0.6760f, +0.0002f, -0.2439f, -0.9800f,  +90.0f, -360.0f,   0.0f, 0.62f, 1.00f, 0.0f},
        {0.7690f, +0.0002f, -0.2439f, -0.9800f,  +90.0f, -360.0f,   0.0f, 0.62f, 1.00f, 0.0f},
        {0.8333f, +0.300f, -0.260f, -1.045f,  +42.0f, -360.0f,  -4.0f, 0.59f, 1.00f, 0.0f},

        // Phase 6: The Immortal (7.5-9.0s | p 0.833-1.000) - separate, lower & exact idle return
        {0.8889f, +0.445f, -0.320f, -1.100f,  +16.0f, -368.0f,  -5.0f, 0.60f, 1.00f, 0.0f},
        {0.9444f, +0.486f, -0.278f, -1.120f,   +4.0f, -362.0f,  -2.0f, 0.62f, 1.00f, 0.0f},
        {0.9667f, +0.486f, -0.248f, -1.114f,    0.0f, -359.0f,   1.0f, 0.62f, 1.00f, 0.0f}, // 8.70s final click (tick 174)
        {1.0000f, +0.485f, -0.251f, -1.116f,    0.0f, -360.0f,   0.0f, 0.62f, 1.00f, 0.0f},
    };

    // JACKAL (black 13mm Anti-Freak) - canonical LEFT hand (-X)
    private static final float[][] JACKAL_INSPECT_KFS = {
        // Phase 1: The Entrance (0.0-1.0s | p 0.000-0.111) - crisp noble rise to chest
        {0.0000f, -0.485f, -0.257f, -1.161f,    0.0f,    0.0f,   0.0f, 0.58f, 1.00f, 0.0f},
        {0.0556f, -0.440f, -0.270f, -1.120f,    6.0f,   -4.0f,   4.0f, 0.56f, 1.00f, 0.0f},
        {0.1111f, -0.405f, -0.200f, -1.095f,   12.0f,    4.0f,   6.0f, 0.55f, 1.00f, 0.0f},

        // Phase 2: Casull Inspection (1.0-2.5s | p 0.111-0.278) - Jackal steady at chest level
        {0.1667f, -0.460f, -0.305f, -1.125f,   14.0f,   -6.0f,   8.0f, 0.54f, 1.00f, 0.0f},
        {0.2556f, -0.455f, -0.295f, -1.120f,   16.0f,   -5.0f,   8.0f, 0.54f, 1.00f, 0.0f},
        {0.2778f, -0.385f, -0.220f, -1.075f,   28.0f,    2.0f,   6.0f, 0.54f, 1.00f, 0.0f},

        // Phase 3: Jackal Inspection (2.5-4.0s | p 0.278-0.444) - face height, deliberate 360 deg spin + showcase
        {0.3167f, -0.115f, -0.110f, -0.975f,   76.0f,    6.0f,   6.0f, 0.50f, 0.85f, 0.0f},
        {0.3500f, -0.085f, -0.088f, -0.960f,  196.0f,    8.0f,   4.0f, 0.49f, 0.28f, 0.0f},
        {0.3833f, -0.085f, -0.090f, -0.955f,  316.0f,    6.0f,   4.0f, 0.49f, 0.30f, 0.0f},
        {0.4111f, -0.100f, -0.092f, -0.945f,  428.0f,    5.0f,   6.0f, 0.50f, 1.00f, 0.0f}, // 3.70s stop & red flash (tick 74)
        {0.4333f, -0.105f, -0.096f, -0.950f,  428.0f,    6.0f,   6.0f, 0.50f, 1.00f, 0.0f},
        {0.4444f, -0.220f, -0.145f, -0.995f,  432.0f,    3.0f,   4.0f, 0.50f, 1.00f, 0.0f},

        // Phase 4: Dual Gun Spin (4.0-5.5s | p 0.444-0.611) - Jackal yaw=435 (=+75), pitch 0->-360 = COUNTER-CLOCKWISE!
        {0.4667f, -0.345f, -0.180f, -1.035f,  435.0f,    0.0f,   0.0f, 0.49f, 0.85f, 0.0f},
        {0.5000f, -0.340f, -0.155f, -1.020f,  435.0f, -120.0f,   0.0f, 0.48f, 0.22f, 0.0f},
        {0.5333f, -0.340f, -0.150f, -1.015f,  435.0f, -240.0f,   0.0f, 0.48f, 0.22f, 0.0f},
        {0.5778f, -0.345f, -0.195f, -1.035f,  435.0f, -360.0f,   0.0f, 0.49f, 0.90f, 0.0f},
        {0.5833f, -0.345f, -0.215f, -1.040f,  432.0f, -364.0f,   2.0f, 0.50f, 1.00f, 0.0f}, // 5.25s catch (tick 105)
        {0.6111f, -0.310f, -0.180f, -1.045f,  430.0f, -360.0f,   2.0f, 0.51f, 1.00f, 0.0f},

        // Phase 5: Reverse Cross (5.5-7.5s | p 0.611-0.833) - exact 0.0 deg / 0.000m match to buildFirstPersonCrossMatrix
        // Vertical pillar pointing straight UP (+Y): yaw = 450 (+90 deg), pitch = -270 (+90 deg), balance-point center (-0.1110, +0.1208, -1.1000)
        {0.6760f, -0.1110f, +0.1208f, -1.1000f,  450.0f, -270.0f,   0.0f, 0.56f, 1.00f, 0.0f},
        {0.7690f, -0.1110f, +0.1208f, -1.1000f,  450.0f, -270.0f,   0.0f, 0.56f, 1.00f, 0.0f},
        {0.8333f, -0.310f, -0.175f, -1.095f,  415.0f, -330.0f,   4.0f, 0.54f, 1.00f, 0.0f},

        // Phase 6: The Immortal (7.5-9.0s | p 0.833-1.000) - separate, lower & exact idle return
        {0.8889f, -0.460f, -0.320f, -1.145f,  384.0f, -368.0f,   5.0f, 0.56f, 1.00f, 0.0f},
        {0.9444f, -0.488f, -0.282f, -1.164f,  366.0f, -362.0f,   2.0f, 0.58f, 1.00f, 0.0f},
        {0.9667f, -0.486f, -0.252f, -1.158f,  360.0f, -359.0f,  -1.0f, 0.58f, 1.00f, 0.0f}, // 8.70s final click (tick 174)
        {1.0000f, -0.485f, -0.257f, -1.161f,  360.0f, -360.0f,   0.0f, 0.58f, 1.00f, 0.0f},
    };

    private static final SmoothState FP_RIGHT = new SmoothState();
    private static final SmoothState FP_LEFT = new SmoothState();
    private static final WeakHashMap<LivingEntity, EntityArmStates> TP_STATES = new WeakHashMap<>();

    private static final SmoothState FP_INSPECT_RIGHT = new SmoothState();
    private static final SmoothState FP_INSPECT_LEFT = new SmoothState();
    private static final WeakHashMap<LivingEntity, EntityArmStates> TP_INSPECT_STATES = new WeakHashMap<>();

    private static long currentFrameId = 1L;
    private static long currentFrameNanos = 0L;

    private HellsingAnimationUtil() {}

    public static void beginFrame(long nowNanos) {
        currentFrameId++;
        if (currentFrameId == 0L) {
            currentFrameId = 1L;
        }
        currentFrameNanos = nowNanos;
    }

    public static float getSmoothFirstPersonProgress(boolean isLeftModel, ItemStack stack) {
        return updateSmoothState(isLeftModel ? FP_LEFT : FP_RIGHT, stack, false);
    }

    public static float getSmoothThirdPersonProgress(LivingEntity entity, Arm arm, ItemStack stack) {
        if (entity == null) {
            float tickDelta = MinecraftClient.getInstance().getTickDelta();
            return HellsingGunItem.getReloadProgress(stack, tickDelta);
        }
        EntityArmStates pair = TP_STATES.computeIfAbsent(entity, e -> new EntityArmStates());
        return updateSmoothState(arm == Arm.LEFT ? pair.left : pair.right, stack, false);
    }

    public static float getSmoothFirstPersonInspectProgress(boolean isLeftModel, ItemStack stack) {
        return updateSmoothState(isLeftModel ? FP_INSPECT_LEFT : FP_INSPECT_RIGHT, stack, true);
    }

    public static float getSmoothThirdPersonInspectProgress(LivingEntity entity, Arm arm, ItemStack stack) {
        if (entity == null) {
            float tickDelta = MinecraftClient.getInstance().getTickDelta();
            return HellsingGunItem.getInspectProgress(stack, tickDelta);
        }
        EntityArmStates pair = TP_INSPECT_STATES.computeIfAbsent(entity, e -> new EntityArmStates());
        return updateSmoothState(arm == Arm.LEFT ? pair.left : pair.right, stack, true);
    }

    private static float updateSmoothState(SmoothState state, ItemStack stack, boolean isInspect) {
        boolean active = isInspect ? HellsingGunItem.isInspecting(stack) : HellsingGunItem.isReloading(stack);
        if (!active) {
            state.progress = -1.0f;
            state.lastNanos = (currentFrameNanos != 0L) ? currentFrameNanos : System.nanoTime();
            state.lastFrameId = currentFrameId;
            state.lastTotalTicks = 0;
            state.lastItem = null;
            return -1.0f;
        }

        Item currentItem = stack.getItem();
        int totalTicks = isInspect
            ? HellsingGunItem.getInspectTotalTicks(stack)
            : HellsingGunItem.getReloadTotalTicks(stack);
        int remainingTicks = isInspect
            ? HellsingGunItem.getInspectRemainingTicks(stack)
            : HellsingGunItem.getReloadRemainingTicks(stack);
        float raw = MathHelper.clamp((float) (totalTicks - remainingTicks) / (float) totalTicks, 0.0f, 1.0f);

        if (currentFrameNanos != 0L
            && state.lastFrameId == currentFrameId
            && state.progress >= 0.0f
            && state.lastTotalTicks == totalTicks
            && state.lastItem == currentItem
            && Math.abs(raw - state.progress) <= 0.15f) {
            return state.progress;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        long now = (currentFrameNanos != 0L) ? currentFrameNanos : System.nanoTime();

        if (client.isPaused()
            && state.progress >= 0.0f
            && state.lastTotalTicks == totalTicks
            && state.lastItem == currentItem
            && Math.abs(raw - state.progress) <= 0.15f) {
            state.lastNanos = now;
            state.lastFrameId = currentFrameId;
            return state.progress;
        }

        float dt = (state.lastNanos == 0L || client.isPaused())
            ? 0.0f
            : MathHelper.clamp((now - state.lastNanos) / 1_000_000_000.0f, 0.0f, 0.10f);
        state.lastNanos = now;
        state.lastFrameId = currentFrameId;

        if (state.progress < 0.0f
            || state.lastTotalTicks != totalTicks
            || state.lastItem != currentItem
            || Math.abs(raw - state.progress) > 0.15f) {
            state.progress = raw;
            state.lastTotalTicks = totalTicks;
            state.lastItem = currentItem;
            return raw;
        }
        state.lastTotalTicks = totalTicks;
        state.lastItem = currentItem;

        float durationSec = Math.max(0.25f, totalTicks / 20.0f);
        float predicted = state.progress + (dt / durationSec);
        float anchor = Math.min(1.0f, raw + 0.5f / (float) totalTicks);
        float err = anchor - predicted;

        float next;
        if (Math.abs(err) > 0.10f) {
            next = predicted + err * Math.min(1.0f, dt * 6.0f);
        } else {
            float deadbandErr = Math.copySign(Math.max(0.0f, Math.abs(err) - 0.008f), err);
            next = predicted + deadbandErr * Math.min(1.0f, dt * 2.4f);
        }
        state.progress = MathHelper.clamp(next, 0.0f, 1.0f);
        return state.progress;
    }

    /** Crisp entry (0..0.030) and smooth idle settle (0.955..1.000). Exact 0 at endpoints. */
    public static float computeInspectBlend(float progress) {
        if (progress <= 0.0f || progress >= 1.0f) {
            return 0.0f;
        }
        if (progress < 0.030f) {
            return smootherstep(progress / 0.030f);
        }
        if (progress > 0.955f) {
            return 1.0f - smootherstep((progress - 0.955f) / 0.045f);
        }
        return 1.0f;
    }

    /**
     * Evaluates the camera-space inspect spline at progress [0..1] into reusable `out`.
     * `isCasullRole` selects CASULL_INSPECT_KFS (true) or JACKAL_INSPECT_KFS (false).
     * `mirrorX` = true mirrors X, yaw, roll, flips pitchDeg through Phase 4 (CW/CCW spin polarity),
     * and preserves vertical pitch deltas in Phase 5-6 so mirrored Jackal still points UP (+90 deg)!
     */
    public static void sampleInspectPose(float progress, boolean isCasullRole, boolean mirrorX, InspectPose out) {
        float[][] kfs = isCasullRole ? CASULL_INSPECT_KFS : JACKAL_INSPECT_KFS;
        float t = MathHelper.clamp(progress, 0.0f, 1.0f);
        float[] k0 = kfs[0];
        float[] k1 = kfs[kfs.length - 1];
        float u = 0.0f;

        if (t <= kfs[0][0]) {
            k1 = k0;
        } else if (t >= kfs[kfs.length - 1][0]) {
            k0 = k1;
        } else {
            for (int i = 0; i < kfs.length - 1; i++) {
                if (t >= kfs[i][0] && t <= kfs[i + 1][0]) {
                    k0 = kfs[i];
                    k1 = kfs[i + 1];
                    u = smootherstep((t - k0[0]) / Math.max(1.0e-5f, k1[0] - k0[0]));
                    break;
                }
            }
        }

        float sx = mirrorX ? -1.0f : 1.0f;
        out.cx = MathHelper.lerp(u, k0[1], k1[1]) * sx;
        out.cy = MathHelper.lerp(u, k0[2], k1[2]);
        out.cz = MathHelper.lerp(u, k0[3], k1[3]);
        out.yawDeg = MathHelper.lerp(u, k0[4], k1[4]) * sx;
        float rawPitch = MathHelper.lerp(u, k0[5], k1[5]);
        // Flip pitch sign through Phase 4 (t <= 0.6111f) so Casull stays CW and Jackal stays CCW.
        // In Phase 5-6 (t > 0.6111f, anchored at rawPitch = -360), preserve vertical pitch delta
        // via (720 + rawPitch) so mirrored Jackal still tilts UP (+90) into the Inverted Cross!
        if (mirrorX) {
            out.pitchDeg = (t <= 0.6111f) ? -rawPitch : (720.0f + rawPitch);
        } else {
            out.pitchDeg = rawPitch;
        }
        out.rollDeg = MathHelper.lerp(u, k0[6], k1[6]) * sx;
        out.scale = MathHelper.lerp(u, k0[7], k1[7]);
        out.armAttach = MathHelper.lerp(u, k0[8], k1[8]);
        out.camTiltXDeg = MathHelper.lerp(u, k0[9], k1[9]);
    }

    /**
     * Exact Inverted Cross blend weight during Phase 5 (5.5-7.5s | p 0.611-0.833).
     * Holds 1.0 for ~0.84s (6.08-6.92s | p 0.676-0.769) so pose is unmistakably readable.
     */
    public static float computeInspectCrossBlend(float progress) {
        if (progress <= P_SPIN_END || progress >= P_CROSS_END) {
            return 0.0f;
        }
        if (progress < 0.676f) {
            return smootherstep((progress - P_SPIN_END) / (0.676f - P_SPIN_END));
        }
        if (progress > 0.769f) {
            return 1.0f - smootherstep((progress - 0.769f) / (P_CROSS_END - 0.769f));
        }
        return 1.0f;
    }

    /** Phase 2 silver-white highlight pulse on Casull during 180 deg turn (1.3-2.38s). */
    public static float computeCasullHighlight(float progress) {
        if (progress <= 0.145f || progress >= 0.265f) {
            return 0.0f;
        }
        return MathHelper.sin(((progress - 0.145f) / 0.120f) * MathHelper.PI);
    }

    /** Phase 3 brief crimson glint flash on Jackal at end of spin (3.50-4.02s). */
    public static float computeJackalRedFlash(float progress) {
        if (progress <= 0.388f || progress >= 0.447f) {
            return 0.0f;
        }
        float u = (progress - 0.388f) / 0.059f;
        return MathHelper.sin(u * MathHelper.PI);
    }

    /** Phase 5 subtle crimson glow envelope concentrated around Reverse Cross hold (5.5-7.5s). */
    public static float computeCrossGlow(float progress) {
        if (progress <= P_SPIN_END || progress >= P_CROSS_END) {
            return 0.0f;
        }
        return computeInspectCrossBlend(progress);
    }

    /** Phase 6 very brief crimson vampire eye-flash near the end (8.48-8.91s), 0.00 at 9.0s. */
    public static float computeEyeFlash(float progress) {
        if (progress <= 0.942f || progress >= 0.990f) {
            return 0.0f;
        }
        float u = (progress - 0.942f) / 0.048f;
        float s = MathHelper.sin(u * MathHelper.PI);
        return s * s; // sharp crisp pulse
    }

    /** Ground Inverted Pentagram alpha (radius 3 blocks) in Phase 5 (5.50-7.70s). */
    public static float computeGroundPentagramAlpha(float progress) {
        if (progress <= P_SPIN_END || progress >= INSPECT_PARTICLE_END) {
            return 0.0f;
        }
        if (progress < 0.672f) {
            return smootherstep((progress - P_SPIN_END) / (0.672f - P_SPIN_END)) * 0.94f;
        }
        if (progress > 0.785f) {
            return (1.0f - smootherstep((progress - 0.785f) / (INSPECT_PARTICLE_END - 0.785f))) * 0.94f;
        }
        return 0.94f;
    }

    /** Ground Inverted Pentagram scale factor [0..1] for 3.0-block radius target. */
    public static float computeGroundPentagramScale(float progress) {
        if (progress <= P_SPIN_END || progress >= INSPECT_PARTICLE_END) {
            return 0.0f;
        }
        if (progress < 0.672f) {
            float t = (progress - P_SPIN_END) / (0.672f - P_SPIN_END);
            return 0.28f + 0.72f * easeOutCubic(t);
        }
        if (progress > 0.785f) {
            float t = 1.0f - (progress - 0.785f) / (INSPECT_PARTICLE_END - 0.785f);
            return Math.max(0.18f, easeInCubic(t));
        }
        return 1.0f + MathHelper.sin((progress - 0.672f) * 32.0f) * 0.025f;
    }

    /**
     * Third-person subtle head pitch offset (radians, + = bow down, - = proud chin up).
     * Phase 1 (0.0-1.0s): head bows slightly then gently rises.
     * Phase 6 (8.0-9.0s): head lifts regally at the finale, settling cleanly to 0 at p=1.0.
     */
    public static float computeHeadPitchOffset(float progress) {
        if (progress <= 0.0f || progress >= 1.0f) {
            return 0.0f;
        }
        if (progress < P_ENTRANCE_END) {
            return MathHelper.sin((progress / P_ENTRANCE_END) * MathHelper.PI) * 0.16f;
        }
        if (progress > 0.875f) {
            return -MathHelper.sin(((progress - 0.875f) / 0.125f) * MathHelper.PI) * 0.15f;
        }
        return 0.0f;
    }

    /** C2-continuous quintic smootherstep (zero velocity and acceleration at 0 and 1). */
    public static float smootherstep(float x) {
        x = MathHelper.clamp(x, 0.0f, 1.0f);
        return x * x * x * (x * (x * 6.0f - 15.0f) + 10.0f);
    }

    public static float easeOutCubic(float x) {
        x = MathHelper.clamp(x, 0.0f, 1.0f);
        float inv = 1.0f - x;
        return 1.0f - inv * inv * inv;
    }

    public static float easeInCubic(float x) {
        x = MathHelper.clamp(x, 0.0f, 1.0f);
        return x * x * x;
    }

    public static float computeCrossBlend(float progress, boolean isJackal, boolean isDual) {
        if (progress < 0.0f) {
            return 0.0f;
        }
        float inStart = (isDual && !isJackal) ? 0.04f : 0.00f;
        float inEnd = (isDual && !isJackal) ? 0.28f : 0.24f;
        float outStart = (isDual && isJackal) ? 0.76f : 0.72f;
        float outEnd = (isDual && isJackal) ? 0.97f : 0.94f;

        if (progress <= inStart) {
            return 0.0f;
        }
        if (progress < inEnd) {
            return smootherstep((progress - inStart) / (inEnd - inStart));
        }
        if (progress <= outStart) {
            return 1.0f;
        }
        if (progress < outEnd) {
            return 1.0f - smootherstep((progress - outStart) / (outEnd - outStart));
        }
        return 0.0f;
    }

    public static float computeLockImpulse(float progress, boolean isJackal, boolean isDual) {
        float lockP = (isDual && !isJackal) ? 0.27f : 0.23f;
        float u = (progress - lockP) / 0.14f;
        if (u <= 0.0f || u >= 1.0f) {
            return 0.0f;
        }
        return (float) (Math.exp(-5.0 * u) * Math.sin(u * 2.0 * Math.PI) * (1.0 - u));
    }

    public static float computeHoldEnvelope(float progress) {
        if (progress <= 0.26f || progress >= 0.76f) {
            return 0.0f;
        }
        return smootherstep((progress - 0.26f) / 0.07f)
            * (1.0f - smootherstep((progress - 0.69f) / 0.07f));
    }

    public static PentagramState computePentagramState(float progress, boolean isThirdPerson) {
        if (progress < 0.18f || progress > 0.88f) {
            return null;
        }
        float baseScale = isThirdPerson ? 0.72f : 0.94f;
        float minScale = isThirdPerson ? 0.18f : 0.24f;
        float pulseAmp = isThirdPerson ? 0.025f : 0.032f;

        float alphaF;
        float scaleF;
        if (progress < 0.30f) {
            float t = (progress - 0.18f) / 0.12f;
            alphaF = smootherstep(t) * 0.96f;
            scaleF = minScale + (baseScale - minScale) * easeOutCubic(t);
        } else if (progress > 0.76f) {
            float t = 1.0f - (progress - 0.76f) / 0.12f;
            alphaF = smootherstep(t) * 0.96f;
            scaleF = baseScale * Math.max(0.08f, easeInCubic(t));
        } else {
            alphaF = 0.96f;
            float pulseEnv = smootherstep((progress - 0.30f) / 0.05f)
                * (1.0f - smootherstep((progress - 0.71f) / 0.05f));
            float pulse = MathHelper.sin((progress - 0.30f) * 26.0f) * pulseAmp * pulseEnv;
            scaleF = baseScale + pulse;
        }

        float swayEnv = smootherstep((progress - 0.18f) / 0.10f)
            * (1.0f - smootherstep((progress - 0.78f) / 0.10f));
        float swayDeg = MathHelper.sin((progress - 0.18f) * 9.5f) * 2.2f * swayEnv;
        return new PentagramState(alphaF, scaleF, swayDeg);
    }
}
