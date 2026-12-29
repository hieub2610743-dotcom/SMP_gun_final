package com.example.matchlock_mod;

import com.example.matchlock_mod.client.GunsmithWorkbenchRenderer;
import com.example.matchlock_mod.client.GunsmithWorkbenchScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import com.example.matchlock_mod.client.MatchlockConfigScreen;
import com.example.matchlock_mod.client.MusketArmAnimator;
import com.example.matchlock_mod.client.MusketClientEffects;
import com.example.matchlock_mod.config.MatchlockModConfig;
import com.example.matchlock_mod.client.MusketRenderer;
import com.example.matchlock_mod.client.RepeatingFlintlockPistolRenderer;
import com.example.matchlock_mod.item.RepeatingFlintlockPistolItem;
import com.example.matchlock_mod.client.FlintlockClientNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.client.render.item.BuiltinModelItemRenderer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import software.bernie.geckolib.animatable.client.RenderProvider;

public class MatchlockModClient implements ClientModInitializer {
    private static KeyBinding reloadKey;
    private static KeyBinding inspectKey;
    private static KeyBinding configKey;
    private static boolean wasAiming = false;
    private static float aimProgress = 0.0f;
    private static float prevAimProgress = 0.0f;
    private static int handWarnCooldown = 0;
    private static int flintlockAutoFireCooldown = 0;

    public static float getSmoothAimProgress(float tickDelta) {
        float p = MathHelper.lerp(tickDelta, prevAimProgress, aimProgress);
        return p * p * (3.0f - 2.0f * p);
    }

    public static boolean isAimingLocal() {
        return wasAiming;
    }

    public static void handleLeftClickShoot(ClientPlayerEntity player) {
        if (!MatchlockMod.isHandsReadyForMusket(player)) {
            warnHandsNotReady(player);
            return;
        }
        if (MatchlockMod.MatchlockMusketItem.isReloading(player.getMainHandStack())) {
            return;
        }
        ClientPlayNetworking.send(MatchlockMod.SHOOT_PACKET_ID, PacketByteBufs.create());
    }

    public static void triggerFlintlockShot(ClientPlayerEntity player) {
        if (flintlockAutoFireCooldown > 0) {
            return;
        }
        ItemStack main = player.getMainHandStack();
        if (RepeatingFlintlockPistolItem.isReloading(main)) {
            return;
        }
        boolean dual = RepeatingFlintlockPistolItem.isDualWielding(player);
        if (dual && RepeatingFlintlockPistolItem.isReloading(player.getOffHandStack())) {
            return;
        }
        int mainAmmo = RepeatingFlintlockPistolItem.getAmmo(main);
        int offAmmo = dual ? RepeatingFlintlockPistolItem.getAmmo(player.getOffHandStack()) : 0;
        if (mainAmmo <= 0 && offAmmo <= 0) {
            FlintlockClientNetworking.sendShootPacket();
            flintlockAutoFireCooldown = 10;
            return;
        }
        FlintlockClientNetworking.sendShootPacket();
        flintlockAutoFireCooldown = dual
            ? RepeatingFlintlockPistolItem.DUAL_SHOOT_COOLDOWN_TICKS
            : RepeatingFlintlockPistolItem.SINGLE_SHOOT_COOLDOWN_TICKS;
    }

    private static void warnHandsNotReady(ClientPlayerEntity player) {
        if (handWarnCooldown > 0) {
            return;
        }
        handWarnCooldown = 20;
        if (player.getOffHandStack().isOf(MatchlockMod.MATCHLOCK_MUSKET)
            && !player.getMainHandStack().isOf(MatchlockMod.MATCHLOCK_MUSKET)) {
            player.sendMessage(
                Text.translatable("message.matchlock_mod.hand_main_only").formatted(Formatting.RED),
                true
            );
        } else {
            player.sendMessage(
                Text.translatable("message.matchlock_mod.hand_offhand_empty").formatted(Formatting.RED),
                true
            );
        }
    }

    @Override
    public void onInitializeClient() {
        MatchlockModConfig.load();

        // Compact copper projectile renderer in flight
        EntityRendererRegistry.register(
            MatchlockMod.COPPER_AMMO,
            ctx -> new FlyingItemEntityRenderer<>(ctx, 0.4f, false)
        );

        BlockEntityRendererFactories.register(
            MatchlockMod.GUNSMITH_WORKBENCH_BE,
            GunsmithWorkbenchRenderer::new
        );
        HandledScreens.register(
            MatchlockMod.GUNSMITH_WORKBENCH_SCREEN_HANDLER,
            GunsmithWorkbenchScreen::new
        );

        // Register client-only RenderProvider and sound/particle handlers
        MatchlockMod.MatchlockMusketItem.clientRendererFactory = consumer -> consumer.accept(new RenderProvider() {
            private MusketRenderer renderer;

            @Override
            public BuiltinModelItemRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    this.renderer = new MusketRenderer();
                }
                return this.renderer;
            }
        });
        MatchlockMod.MatchlockMusketItem.clientSoundHandler = MusketClientEffects::playSound;
        MatchlockMod.MatchlockMusketItem.clientParticleHandler = MusketClientEffects::spawnParticle;

        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(
            new SimpleSynchronousResourceReloadListener() {
                @Override
                public Identifier getFabricId() {
                    return new Identifier(MatchlockMod.MOD_ID, "musket_sound_cache");
                }

                @Override
                public void reload(ResourceManager manager) {
                    MusketClientEffects.clearSoundCache();
                }
            }
        );

        RepeatingFlintlockPistolItem.clientRendererFactory = consumer -> consumer.accept(new RenderProvider() {
            private RepeatingFlintlockPistolRenderer renderer;

            @Override
            public BuiltinModelItemRenderer getCustomRenderer() {
                if (this.renderer == null) {
                    this.renderer = new RepeatingFlintlockPistolRenderer();
                }
                return this.renderer;
            }
        });
        FlintlockClientNetworking.registerS2CPackets();

        reloadKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.matchlock_mod.reload",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "category.matchlock_mod.musket"
        ));

        inspectKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.matchlock_mod.inspect",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_G,
            "category.matchlock_mod.musket"
        ));

        configKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.matchlock_mod.config",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_O,
            "category.matchlock_mod.musket"
        ));

        // Server-triggered recoil when a shot actually fires
        ClientPlayNetworking.registerGlobalReceiver(MatchlockMod.RECOIL_PACKET_ID, (client, handler, buf, sender) -> {
            float recoilPitch = buf.readFloat();
            client.execute(() -> {
                if (client.player != null) {
                    client.player.setPitch(client.player.getPitch() - recoilPitch);
                }
            });
        });

        // Server-triggered ADS exit (e.g., on misfire or reload)
        ClientPlayNetworking.registerGlobalReceiver(MatchlockMod.CLEAR_AIM_PACKET_ID, (client, handler, buf, sender) -> {
            client.execute(() -> {
                wasAiming = false;
            });
        });

        // Sync server animations with the client arm animator
        ClientPlayNetworking.registerGlobalReceiver(MatchlockMod.SYNC_ANIM_PACKET_ID, (client, handler, buf, sender) -> {
            String animName = buf.readString(32);
            float durationSec = buf.readFloat();
            client.execute(() -> MusketArmAnimator.trigger(animName, durationSec));
        });

        // Sync server config down to the client
        ClientPlayNetworking.registerGlobalReceiver(MatchlockMod.CONFIG_SYNC_PACKET_ID, (client, handler, buf, sender) -> {
            MatchlockModConfig synced = MatchlockModConfig.fromPacket(buf);
            client.execute(() -> MatchlockModConfig.setFromSync(synced));
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (handWarnCooldown > 0) {
                handWarnCooldown--;
            }
            if (flintlockAutoFireCooldown > 0) {
                flintlockAutoFireCooldown--;
            }

            if (client.player == null) {
                wasAiming = false;
                aimProgress = 0.0f;
                prevAimProgress = 0.0f;
                flintlockAutoFireCooldown = 0;
                MusketArmAnimator.clear();
                return;
            }

            boolean holdingMusket = MatchlockMod.isHoldingMusket(client.player);
            boolean handsReady = MatchlockMod.isHandsReadyForMusket(client.player);
            if (!handsReady) {
                MusketArmAnimator.clear();
            }
            boolean reloading = handsReady && MatchlockMod.MatchlockMusketItem.isReloading(client.player.getMainHandStack());

            // Hold right-click to ADS (only when no GUI is open, hands are ready, and not reloading)
            boolean rightHeld = client.currentScreen == null && client.options.useKey.isPressed();
            if (holdingMusket && !handsReady && rightHeld && !wasAiming) {
                warnHandsNotReady(client.player);
            }

            boolean aimingNow = handsReady && rightHeld && !reloading;
            if (aimingNow != wasAiming) {
                wasAiming = aimingNow;
                PacketByteBuf buf = PacketByteBufs.create();
                buf.writeBoolean(aimingNow);
                ClientPlayNetworking.send(MatchlockMod.AIM_PACKET_ID, buf);
            }

            prevAimProgress = aimProgress;
            // 0.125/tick * 8 ticks = 0.40s, matching animation.sung_hoa_mai.aim duration
            float step = aimingNow ? 0.125f : -0.16f;
            aimProgress = MathHelper.clamp(aimProgress + step, 0.0f, 1.0f);

            boolean holdingFlintlock = RepeatingFlintlockPistolItem.isHoldingPistolInMainHand(client.player);
            if (holdingFlintlock
                && client.currentScreen == null
                && client.options.attackKey.isPressed()
                && flintlockAutoFireCooldown <= 0) {
                triggerFlintlockShot(client.player);
            }

            while (reloadKey.wasPressed()) {
                if (client.currentScreen != null) {
                    continue;
                }
                if (holdingMusket) {
                    if (!handsReady) {
                        warnHandsNotReady(client.player);
                        continue;
                    }
                    ClientPlayNetworking.send(MatchlockMod.RELOAD_PACKET_ID, PacketByteBufs.create());
                } else if (holdingFlintlock) {
                    FlintlockClientNetworking.sendReloadPacket();
                }
            }

            while (inspectKey.wasPressed()) {
                if (client.currentScreen != null) {
                    continue;
                }
                if (holdingMusket) {
                    if (!handsReady) {
                        warnHandsNotReady(client.player);
                        continue;
                    }
                    if (!aimingNow && !reloading) {
                        ClientPlayNetworking.send(MatchlockMod.INSPECT_PACKET_ID, PacketByteBufs.create());
                    }
                } else if (holdingFlintlock) {
                    FlintlockClientNetworking.sendInspectPacket();
                }
            }

            while (configKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new MatchlockConfigScreen(null));
                }
            }
        });
    }
}
