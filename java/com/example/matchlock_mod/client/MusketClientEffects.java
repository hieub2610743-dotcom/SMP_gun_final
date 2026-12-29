package com.example.matchlock_mod.client;

import com.example.matchlock_mod.MatchlockMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class MusketClientEffects {
    private MusketClientEffects() {
    }

    private static final Map<String, Boolean> CUSTOM_OGG_CACHE = new ConcurrentHashMap<>();

    public static void clearSoundCache() {
        CUSTOM_OGG_CACHE.clear();
    }

    private static boolean hasCustomOgg(MinecraftClient client, String soundName) {
        return CUSTOM_OGG_CACHE.computeIfAbsent(soundName, name ->
            client.getResourceManager()
                .getResource(new Identifier(MatchlockMod.MOD_ID, "sounds/" + name + ".ogg"))
                .isPresent()
        );
    }

    public static void playSound(String soundId) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null || soundId == null) {
            return;
        }

        SoundEvent customEvent;
        String oggName;
        SoundEvent fallbackEvent;
        float customVol;
        float fallbackVol;
        float fallbackPitch;

        switch (soundId) {
            case "sung_hoa_mai:fire_boom" -> {
                customEvent = MatchlockMod.SOUND_FIRE_BOOM;
                oggName = "sung_hoa_mai_fire_boom";
                customVol = 1.0f;
                fallbackEvent = SoundEvents.ENTITY_GENERIC_EXPLODE;
                fallbackVol = 0.8f;
                fallbackPitch = 1.45f;
            }
            case "sung_hoa_mai:pan_ignite" -> {
                customEvent = MatchlockMod.SOUND_PAN_IGNITE;
                oggName = "sung_hoa_mai_pan_ignite";
                customVol = 0.85f;
                fallbackEvent = SoundEvents.ITEM_FIRECHARGE_USE;
                fallbackVol = 0.45f;
                fallbackPitch = 1.6f;
            }
            case "sung_hoa_mai:pan_open" -> {
                customEvent = MatchlockMod.SOUND_PAN_OPEN;
                oggName = "sung_hoa_mai_pan_open";
                customVol = 0.8f;
                fallbackEvent = SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN;
                fallbackVol = 0.35f;
                fallbackPitch = 1.9f;
            }
            case "sung_hoa_mai:pan_close" -> {
                customEvent = MatchlockMod.SOUND_PAN_CLOSE;
                oggName = "sung_hoa_mai_pan_close";
                customVol = 0.8f;
                fallbackEvent = SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE;
                fallbackVol = 0.35f;
                fallbackPitch = 1.9f;
            }
            case "sung_hoa_mai:reload_prime" -> {
                customEvent = MatchlockMod.SOUND_RELOAD_PRIME;
                oggName = "sung_hoa_mai_reload_prime";
                customVol = 0.8f;
                fallbackEvent = SoundEvents.BLOCK_SAND_PLACE;
                fallbackVol = 0.45f;
                fallbackPitch = 1.3f;
            }
            case "sung_hoa_mai:reload_pour" -> {
                customEvent = MatchlockMod.SOUND_RELOAD_POUR;
                oggName = "sung_hoa_mai_reload_pour";
                customVol = 0.85f;
                fallbackEvent = SoundEvents.BLOCK_SAND_PLACE;
                fallbackVol = 0.45f;
                fallbackPitch = 1.25f;
            }
            case "sung_hoa_mai:ramrod_draw" -> {
                customEvent = MatchlockMod.SOUND_RAMROD_DRAW;
                oggName = "sung_hoa_mai_ramrod_draw";
                customVol = 0.85f;
                fallbackEvent = SoundEvents.ITEM_CROSSBOW_LOADING_START;
                fallbackVol = 0.55f;
                fallbackPitch = 1.15f;
            }
            case "sung_hoa_mai:ramrod_tamp" -> {
                customEvent = MatchlockMod.SOUND_RAMROD_TAMP;
                oggName = "sung_hoa_mai_ramrod_tamp";
                customVol = 0.85f;
                fallbackEvent = SoundEvents.BLOCK_PISTON_EXTEND;
                fallbackVol = 0.45f;
                fallbackPitch = 1.4f;
            }
            case "sung_hoa_mai:ramrod_lock" -> {
                customEvent = MatchlockMod.SOUND_RAMROD_LOCK;
                oggName = "sung_hoa_mai_ramrod_lock";
                customVol = 0.85f;
                fallbackEvent = SoundEvents.ITEM_CROSSBOW_LOADING_END;
                fallbackVol = 0.7f;
                fallbackPitch = 1.2f;
            }
            case "sung_hoa_mai:misfire_tick" -> {
                customEvent = MatchlockMod.SOUND_MISFIRE_TICK;
                oggName = "sung_hoa_mai_misfire_tick";
                customVol = 0.9f;
                fallbackEvent = SoundEvents.BLOCK_FIRE_EXTINGUISH;
                fallbackVol = 0.5f;
                fallbackPitch = 1.35f;
            }
            default -> {
                return;
            }
        }

        if (hasCustomOgg(client, oggName)) {
            world.playSound(
                player.getX(), player.getY(), player.getZ(),
                customEvent, SoundCategory.PLAYERS, customVol, 1.0f, false
            );
        } else {
            world.playSound(
                player.getX(), player.getY(), player.getZ(),
                fallbackEvent, SoundCategory.PLAYERS, fallbackVol, fallbackPitch, false
            );
        }
    }

    public static void spawnParticle(String effectId, String locator) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (player == null || world == null || effectId == null) {
            return;
        }

        Vec3d look = player.getRotationVector().normalize();
        Vec3d right = look.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        if (right.lengthSquared() < 1.0e-6) {
            right = Vec3d.fromPolar(0.0f, player.getYaw() + 90.0f);
        } else {
            right = right.normalize();
        }
        Vec3d up = right.crossProduct(look).normalize();

        Vec3d pos = player.getEyePos();
        if ("pan_flash".equals(locator) || "match_tip".equals(locator)) {
            pos = pos.add(look.multiply(0.55)).add(right.multiply(0.28)).add(up.multiply(-0.14));
        } else {
            pos = pos.add(look.multiply(1.15)).add(right.multiply(0.18)).add(up.multiply(-0.10));
        }

        switch (effectId) {
            case "sung_hoa_mai:muzzle_flash" -> {
                for (int i = 0; i < 4; i++) {
                    world.addParticle(ParticleTypes.FLAME, pos.x, pos.y, pos.z,
                        look.x * 0.08 + (world.random.nextDouble() - 0.5) * 0.04,
                        look.y * 0.08 + (world.random.nextDouble() - 0.5) * 0.04,
                        look.z * 0.08 + (world.random.nextDouble() - 0.5) * 0.04);
                }
            }
            case "sung_hoa_mai:muzzle_smoke" -> {
                for (int i = 0; i < 5; i++) {
                    world.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.x, pos.y, pos.z,
                        look.x * 0.03 + (world.random.nextDouble() - 0.5) * 0.03,
                        0.025 + world.random.nextDouble() * 0.02,
                        look.z * 0.03 + (world.random.nextDouble() - 0.5) * 0.03);
                }
            }
            case "sung_hoa_mai:pan_flash" -> {
                world.addParticle(ParticleTypes.SMALL_FLAME, pos.x, pos.y, pos.z, 0.0, 0.02, 0.0);
                world.addParticle(ParticleTypes.LAVA, pos.x, pos.y, pos.z, 0.0, 0.03, 0.0);
            }
            case "sung_hoa_mai:pan_smoke" -> {
                world.addParticle(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 0.0, 0.025, 0.0);
            }
            case "sung_hoa_mai:powder_puff" -> {
                world.addParticle(ParticleTypes.WHITE_ASH, pos.x, pos.y, pos.z, 0.0, 0.015, 0.0);
                world.addParticle(ParticleTypes.POOF, pos.x, pos.y, pos.z, 0.0, 0.01, 0.0);
            }
            case "sung_hoa_mai:match_ember" -> {
                world.addParticle(ParticleTypes.SMALL_FLAME, pos.x, pos.y, pos.z, 0.0, 0.01, 0.0);
            }
            case "sung_hoa_mai:wet_sizzle" -> {
                world.addParticle(ParticleTypes.CLOUD, pos.x, pos.y, pos.z, 0.0, 0.03, 0.0);
                world.addParticle(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 0.0, 0.02, 0.0);
            }
            default -> { }
        }
    }
}
