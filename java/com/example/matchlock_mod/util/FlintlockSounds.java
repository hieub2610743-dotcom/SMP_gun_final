package com.example.matchlock_mod.util;

import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

public final class FlintlockSounds {
    private FlintlockSounds() {
    }

    private static SoundEvent resolve(String vanillaId, SoundEvent fallback) {
        return Registries.SOUND_EVENT.getOrEmpty(new Identifier("minecraft", vanillaId)).orElse(fallback);
    }

    public static SoundEvent flintStrike() {
        return resolve("item.flintandsteel.use", SoundEvents.ITEM_FIRECHARGE_USE);
    }

    public static SoundEvent panIgnite() {
        return SoundEvents.ITEM_FIRECHARGE_USE;
    }

    public static SoundEvent fireBoom() {
        return SoundEvents.ENTITY_GENERIC_EXPLODE;
    }

    public static SoundEvent misfireTick() {
        return SoundEvents.BLOCK_DISPENSER_FAIL;
    }

    public static SoundEvent leverForward() {
        return resolve("block.lever.click", SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN);
    }

    public static SoundEvent drumLoad() {
        return resolve("item.crossbow.loading_middle", SoundEvents.ITEM_CROSSBOW_LOADING_START);
    }

    public static SoundEvent leverBack() {
        return resolve("block.lever.click", SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE);
    }

    public static SoundEvent frizzenClose() {
        return SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE;
    }

    public static SoundEvent hammerCock() {
        return SoundEvents.ITEM_CROSSBOW_LOADING_END;
    }

    public static SoundEvent spinWhoosh() {
        return resolve("entity.player.attack.sweep", SoundEvents.BLOCK_SAND_PLACE);
    }

    public static SoundEvent gripCatch() {
        return resolve("item.armor.equip_leather", SoundEvents.ITEM_CROSSBOW_LOADING_START);
    }
}
