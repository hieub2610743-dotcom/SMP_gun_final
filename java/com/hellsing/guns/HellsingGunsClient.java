package com.hellsing.guns;

import com.hellsing.guns.client.HellsingEyeGlowFeatureRenderer;
import com.hellsing.guns.client.HellsingGunRenderer;
import com.hellsing.guns.client.HellsingVfxRenderer;
import com.hellsing.guns.item.HellsingGunItem;
import com.hellsing.guns.network.HellsingNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.item.BuiltinModelItemRenderer;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import software.bernie.geckolib.animatable.client.RenderProvider;

import java.util.HashMap;
import java.util.Map;

public class HellsingGunsClient implements ClientModInitializer {
    private static KeyBinding reloadKey;
    private static KeyBinding inspectKey;
    private static int autoFireCooldown = 0;

    // Controllable local inspect voice-line instance (stopped instantaneously on shoot/reload/swap/end)
    private static SoundInstance activeInspectSound = null;
    // Controllable 3D inspect voice-line instances for nearby players, keyed by source entity ID
    private static final Map<Integer, SoundInstance> nearbyInspectSounds = new HashMap<>();

    // Frame-rate-independent smooth camera recoil state (driven from GameRenderer.renderWorld HEAD)
    private static float recoilPendingPitch = 0.0f;
    private static float recoilPendingYaw = 0.0f;
    private static float recoilRecoverPitch = 0.0f;
    private static float recoilRecoverYaw = 0.0f;
    private static long recoilLastNanos = 0L;

    public static void playInspectSound(MinecraftClient client) {
        stopInspectSound(client);
        float vol = client.options.getSoundVolume(SoundCategory.PLAYERS);
        if (vol <= 0.001f) {
            return;
        }
        activeInspectSound = PositionedSoundInstance.master(HellsingGunsMod.SOUND_INSPECT_ALUCARD, 1.0f, vol * 0.85f);
        client.getSoundManager().play(activeInspectSound);
    }

    public static void stopInspectSound(MinecraftClient client) {
        if (activeInspectSound != null) {
            client.getSoundManager().stop(activeInspectSound);
            activeInspectSound = null;
        }
    }

    public static void playNearbyInspectSound(MinecraftClient client, int sourceId, double x, double y, double z) {
        stopNearbyInspectSound(client, sourceId);
        if (client.world == null) {
            return;
        }
        SoundInstance inst = new PositionedSoundInstance(
            HellsingGunsMod.SOUND_INSPECT_ALUCARD,
            SoundCategory.PLAYERS,
            0.75f,
            1.0f,
            client.world.random,
            x, y, z
        );
        nearbyInspectSounds.put(sourceId, inst);
        client.getSoundManager().play(inst);
    }

    public static void stopNearbyInspectSound(MinecraftClient client, int sourceId) {
        SoundInstance inst = nearbyInspectSounds.remove(sourceId);
        if (inst != null) {
            client.getSoundManager().stop(inst);
        }
    }

    public static void stopAllNearbyInspectSounds(MinecraftClient client) {
        if (nearbyInspectSounds.isEmpty()) {
            return;
        }
        for (SoundInstance inst : nearbyInspectSounds.values()) {
            client.getSoundManager().stop(inst);
        }
        nearbyInspectSounds.clear();
    }

    public static void triggerShot(ClientPlayerEntity player) {
        if (autoFireCooldown > 0) {
            return;
        }
        ItemStack main = player.getMainHandStack();
        if (!(main.getItem() instanceof HellsingGunItem mainGun)) {
            return;
        }
        if (HellsingGunItem.isReloading(main)) {
            return;
        }
        boolean dual = HellsingGunsMod.isDualWielding(player);
        if (dual && HellsingGunItem.isReloading(player.getOffHandStack())) {
            return;
        }

        // Immediately cut inspect voice line on the exact click frame for crisp FPS response
        if (HellsingGunItem.isInspecting(main) || (dual && HellsingGunItem.isInspecting(player.getOffHandStack()))) {
            stopInspectSound(MinecraftClient.getInstance());
        }

        ClientPlayNetworking.send(HellsingNetworking.C2S_SHOOT, PacketByteBufs.empty());
        autoFireCooldown = dual
            ? mainGun.getGunType().dualFireCooldown
            : mainGun.getGunType().singleFireCooldown;
    }

    /**
     * Smooth camera kick & gentle recovery applied once per rendered frame at
     * GameRenderer.renderWorld HEAD (before camera.update and hand rendering).
     */
    public static void updateSmoothRecoil(long now) {
        MinecraftClient client = MinecraftClient.getInstance();
        float dt = recoilLastNanos == 0L
            ? 0.0f
            : MathHelper.clamp((now - recoilLastNanos) / 1_000_000_000.0f, 0.0f, 0.05f);
        recoilLastNanos = now;

        if (client.player == null || client.isPaused() || dt <= 0.0f) {
            if (client.player == null) {
                resetRecoilState();
            }
            return;
        }

        if (Math.abs(recoilPendingPitch) < 0.001f && Math.abs(recoilPendingYaw) < 0.001f
            && Math.abs(recoilRecoverPitch) < 0.001f && Math.abs(recoilRecoverYaw) < 0.001f) {
            return;
        }

        float kickAlpha = 1.0f - (float) Math.exp(-26.0 * dt);
        float dp = recoilPendingPitch * kickAlpha;
        float dy = recoilPendingYaw * kickAlpha;
        recoilPendingPitch -= dp;
        recoilPendingYaw -= dy;

        recoilRecoverPitch += dp * 0.55f;
        recoilRecoverYaw += dy * 0.55f;

        float recAlpha = 1.0f - (float) Math.exp(-7.5 * dt);
        float rp = recoilRecoverPitch * recAlpha;
        float ry = recoilRecoverYaw * recAlpha;
        recoilRecoverPitch -= rp;
        recoilRecoverYaw -= ry;

        float netPitch = -dp + rp;
        float netYaw = dy - ry;

        float oldPitch = client.player.getPitch();
        float newPitch = MathHelper.clamp(oldPitch + netPitch, -90.0f, 90.0f);
        float appliedPitch = newPitch - oldPitch;
        client.player.setPitch(newPitch);
        client.player.prevPitch += appliedPitch;
        client.player.setYaw(client.player.getYaw() + netYaw);
        client.player.prevYaw += netYaw;
    }

    private static void resetRecoilState() {
        recoilPendingPitch = 0.0f;
        recoilPendingYaw = 0.0f;
        recoilRecoverPitch = 0.0f;
        recoilRecoverYaw = 0.0f;
        recoilLastNanos = 0L;
    }

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(
            HellsingGunsMod.HELLSING_BULLET,
            ctx -> new FlyingItemEntityRenderer<>(ctx, 0.35f, true)
        );

        HellsingGunItem.clientRendererFactory = consumer -> consumer.accept(new RenderProvider() {
            private HellsingGunRenderer renderer;

            @Override
            public BuiltinModelItemRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    this.renderer = new HellsingGunRenderer();
                }
                return this.renderer;
            }
        });

        // v17 VFX hooks for "Alucard - The Crimson Ritual" (ground 3-block pentagram, HUD eye flash, 3rd-person eyes)
        WorldRenderEvents.AFTER_TRANSLUCENT.register(HellsingVfxRenderer::renderGroundPentagram);
        HudRenderCallback.EVENT.register(HellsingVfxRenderer::renderHudOverlay);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
            (entityType, entityRenderer, registrationHelper, context) -> {
                if (entityRenderer instanceof PlayerEntityRenderer playerRenderer) {
                    registrationHelper.register(new HellsingEyeGlowFeatureRenderer(playerRenderer));
                }
            }
        );

        reloadKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.hellsing_guns.reload",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "category.hellsing_guns.controls"
        ));

        inspectKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.hellsing_guns.inspect",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            "category.hellsing_guns.controls"
        ));

        ClientPlayNetworking.registerGlobalReceiver(HellsingNetworking.S2C_RECOIL, (client, handler, buf, sender) -> {
            float pitchKick = buf.readFloat();
            float yawKick = buf.readFloat();
            client.execute(() -> {
                recoilPendingPitch += pitchKick;
                recoilPendingYaw += yawKick;
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(HellsingNetworking.S2C_INSPECT_SOUND, (client, handler, buf, sender) -> {
            boolean start = buf.readBoolean();
            client.execute(() -> {
                if (start && client.player != null) {
                    playInspectSound(client);
                } else {
                    stopInspectSound(client);
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(HellsingNetworking.S2C_INSPECT_SOUND_WORLD, (client, handler, buf, sender) -> {
            int sourceId = buf.readInt();
            boolean start = buf.readBoolean();
            double sx = buf.readDouble();
            double sy = buf.readDouble();
            double sz = buf.readDouble();
            client.execute(() -> {
                if (start && client.world != null) {
                    playNearbyInspectSound(client, sourceId, sx, sy, sz);
                } else {
                    stopNearbyInspectSound(client, sourceId);
                }
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (autoFireCooldown > 0) {
                autoFireCooldown--;
            }
            if (client.player == null || client.world == null) {
                resetRecoilState();
                stopInspectSound(client);
                stopAllNearbyInspectSounds(client);
                return;
            }

            // Phase-locked client particle VFX (auto-stops at p=0.855 / 7.70s)
            HellsingVfxRenderer.tickParticles(client);

            // Safety net: clear lingering local voice line if gun is swapped away
            if (activeInspectSound != null) {
                ItemStack main = client.player.getMainHandStack();
                if (!HellsingGunsMod.isHellsingGun(main) || HellsingGunItem.isReloading(main)) {
                    stopInspectSound(client);
                }
            }

            if (client.currentScreen != null) {
                return;
            }

            boolean holdingGun = HellsingGunsMod.isHoldingGunInMainHand(client.player);

            if (holdingGun && client.options.attackKey.isPressed() && autoFireCooldown <= 0) {
                triggerShot(client.player);
            }

            while (reloadKey.wasPressed()) {
                if (holdingGun) {
                    stopInspectSound(client);
                    ClientPlayNetworking.send(HellsingNetworking.C2S_RELOAD, PacketByteBufs.empty());
                }
            }

            while (inspectKey.wasPressed()) {
                if (holdingGun) {
                    ClientPlayNetworking.send(HellsingNetworking.C2S_INSPECT, PacketByteBufs.empty());
                }
            }
        });
    }
}
