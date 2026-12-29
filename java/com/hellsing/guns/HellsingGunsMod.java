package com.hellsing.guns;

import com.example.matchlock_mod.MatchlockMod;
import com.hellsing.guns.entity.HellsingBulletEntity;
import com.hellsing.guns.item.HellsingGunItem;
import com.hellsing.guns.network.HellsingNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import software.bernie.geckolib.GeckoLib;

public class HellsingGunsMod implements ModInitializer {
    public static final String MOD_ID = "hellsing_guns";

    // Custom Hellsing anime-inspired SoundEvents (converted from sound_src/* to sounds/*.ogg in CI)
    public static final SoundEvent SOUND_CASULL_SHOOT = registerSound("casull_shoot");
    public static final SoundEvent SOUND_JACKAL_SHOOT = registerSound("jackal_shoot");
    public static final SoundEvent SOUND_SHELL_CASULL = registerSound("shell_casull");
    public static final SoundEvent SOUND_SHELL_JACKAL = registerSound("shell_jackal");
    public static final SoundEvent SOUND_EMPTY_CLICK = registerSound("empty_click");
    public static final SoundEvent SOUND_RELOAD_START = registerSound("reload_start");
    public static final SoundEvent SOUND_RELOAD_CROSS_LOCK = registerSound("reload_cross_lock");
    public static final SoundEvent SOUND_RELOAD_PULSE = registerSound("reload_pulse");
    public static final SoundEvent SOUND_RELOAD_FINISH = registerSound("reload_finish");
    public static final SoundEvent SOUND_INSPECT_ALUCARD = registerSound("inspect_alucard");

    private static SoundEvent registerSound(String path) {
        Identifier id = new Identifier(MOD_ID, path);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static final HellsingGunItem CASULL_454 = Registry.register(
        Registries.ITEM,
        new Identifier(MOD_ID, "hellsing_454_casull"),
        new HellsingGunItem(
            new Item.Settings().maxCount(1),
            HellsingGunItem.GunType.CASULL
        )
    );

    public static final HellsingGunItem JACKAL_13MM = Registry.register(
        Registries.ITEM,
        new Identifier(MOD_ID, "hellsing_13mm_jackal"),
        new HellsingGunItem(
            new Item.Settings().maxCount(1),
            HellsingGunItem.GunType.JACKAL
        )
    );

    public static final EntityType<HellsingBulletEntity> HELLSING_BULLET = Registry.register(
        Registries.ENTITY_TYPE,
        new Identifier(MOD_ID, "hellsing_bullet"),
        FabricEntityTypeBuilder.<HellsingBulletEntity>create(SpawnGroup.MISC, HellsingBulletEntity::new)
            .dimensions(EntityDimensions.fixed(0.25f, 0.25f))
            .trackRangeBlocks(64)
            .trackedUpdateRate(10)
            .build()
    );

    public static boolean isHellsingGun(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof HellsingGunItem;
    }

    public static boolean isHoldingAnyGun(PlayerEntity player) {
        return isHellsingGun(player.getMainHandStack()) || isHellsingGun(player.getOffHandStack());
    }

    public static boolean isHoldingGunInMainHand(PlayerEntity player) {
        return isHellsingGun(player.getMainHandStack());
    }

    public static boolean isDualWielding(PlayerEntity player) {
        return isHellsingGun(player.getMainHandStack()) && isHellsingGun(player.getOffHandStack());
    }

    @Override
    public void onInitialize() {
        GeckoLib.initialize();

        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
            entries.add(CASULL_454);
            entries.add(JACKAL_13MM);
        });

        // Prevent accidental melee punching / block breaking while holding either gun
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
            isHoldingGunInMainHand(player) ? ActionResult.FAIL : ActionResult.PASS
        );
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
            isHoldingGunInMainHand(player) ? ActionResult.FAIL : ActionResult.PASS
        );
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!isHellsingGun(player.getStackInHand(hand))) {
                return ActionResult.PASS;
            }
            if (!player.shouldCancelInteraction()) {
                BlockState target = world.getBlockState(hitResult.getBlockPos());
                if (target.isOf(MatchlockMod.GUNSMITH_WORKBENCH_BLOCK)
                    || target.isOf(MatchlockMod.GUNSMITH_WORKBENCH_PART_BLOCK)) {
                    return ActionResult.PASS;
                }
            }
            return ActionResult.FAIL;
        });
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) ->
            isHellsingGun(player.getStackInHand(hand)) ? ActionResult.FAIL : ActionResult.PASS
        );
        UseItemCallback.EVENT.register((player, world, hand) ->
            isHellsingGun(player.getStackInHand(hand))
                ? TypedActionResult.fail(player.getStackInHand(hand))
                : TypedActionResult.pass(ItemStack.EMPTY)
        );

        HellsingNetworking.registerC2SPackets();
    }
}
