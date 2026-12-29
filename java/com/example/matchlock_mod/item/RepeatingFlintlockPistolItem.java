package com.example.matchlock_mod.item;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.network.FlintlockNetworking;
import com.example.matchlock_mod.util.FlintlockSounds;
import net.minecraft.block.BlockState;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Arm;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class RepeatingFlintlockPistolItem extends Item implements GeoItem {
    public static final int MAX_AMMO = 6;
    public static final float BASE_DAMAGE = 5.0f;
    public static final double MAX_DAMAGE_RANGE = 20.0;
    public static final int MAX_BULLET_AGE_TICKS = 80;
    public static final int SINGLE_MIN_RELOAD_TICKS = 45;
    public static final int DUAL_MIN_RELOAD_TICKS = 85;

    // Single-handed stats
    public static final int SINGLE_SHOOT_COOLDOWN_TICKS   = 8;   // 0.4s
    public static final int SINGLE_MISFIRE_COOLDOWN_TICKS = 6;   // 0.3s
    public static final int SINGLE_RELOAD_TICKS           = 60;  // 3.0s
    public static final int SINGLE_INSPECT_TICKS          = 60;  // 3.0s

    // Dual-wielding stats (Main Hand + Offhand)
    public static final int DUAL_SHOOT_COOLDOWN_TICKS     = 6;   // 0.3s
    public static final int DUAL_MISFIRE_COOLDOWN_TICKS   = 2;   // 0.1s
    public static final int DUAL_RELOAD_TICKS             = 100; // 5.0s
    public static final int DUAL_INSPECT_TICKS            = 60;  // 3.0s

    private static final String NBT_AMMO          = "Ammo";
    private static final String NBT_COOLDOWN      = "CooldownTicks";
    private static final String NBT_RELOADING     = "Reloading";
    private static final String NBT_RELOAD_TICKS  = "ReloadTicks";
    private static final String NBT_RELOAD_DUAL   = "ReloadDualMode";
    private static final String NBT_INSPECT_TICKS = "InspectTicks";
    private static final String NBT_INSPECT_DUAL  = "InspectDualMode";
    private static final String NBT_NEXT_OFFHAND  = "NextDualOffHand";

    private static final String CONTROLLER_NAME = "gun_controller";

    // Client-only callback assigned in MatchlockModClient for dedicated server safety
    public static Consumer<Consumer<Object>> clientRendererFactory = c -> {};

    // 4 Single-handed animations
    private static final RawAnimation ANIM_SHOOT        = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.shoot");
    private static final RawAnimation ANIM_MISFIRE      = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.misfire");
    private static final RawAnimation ANIM_RELOAD       = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.reload");
    private static final RawAnimation ANIM_INSPECT      = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.inspect");

    // 8 Dual-wield animations (mirrored right & left)
    private static final RawAnimation ANIM_DUAL_SHOOT        = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.dual_shoot");
    private static final RawAnimation ANIM_DUAL_SHOOT_LEFT   = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.dual_shoot_left");
    private static final RawAnimation ANIM_DUAL_MISFIRE      = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.dual_misfire");
    private static final RawAnimation ANIM_DUAL_MISFIRE_LEFT = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.dual_misfire_left");
    private static final RawAnimation ANIM_DUAL_RELOAD       = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.dual_reload");
    private static final RawAnimation ANIM_DUAL_RELOAD_LEFT  = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.dual_reload_left");
    private static final RawAnimation ANIM_DUAL_INSPECT      = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.dual_inspect");
    private static final RawAnimation ANIM_DUAL_INSPECT_LEFT = RawAnimation.begin().thenPlay("animation.repeating_flintlock_pistol.dual_inspect_left");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final Supplier<Object> renderProvider = GeoItem.makeRenderer(this);

    public RepeatingFlintlockPistolItem(Settings settings) {
        super(settings);
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    public static boolean isHoldingPistolInMainHand(PlayerEntity player) {
        return player.getMainHandStack().getItem() instanceof RepeatingFlintlockPistolItem;
    }

    public static boolean isHoldingPistolInOffHand(PlayerEntity player) {
        return player.getOffHandStack().getItem() instanceof RepeatingFlintlockPistolItem;
    }

    public static boolean isDualWielding(PlayerEntity player) {
        return isHoldingPistolInMainHand(player) && isHoldingPistolInOffHand(player);
    }

    private static boolean isRightSide(PlayerEntity player, Hand hand) {
        return (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
    }

    // ==================== DISABLE DEFAULT LEFT & RIGHT CLICK ====================

    @Override
    public int getEnchantability() {
        return 14;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return this.getMaxCount() == 1;
    }

    @Override
    public boolean canRepair(ItemStack stack, ItemStack ingredient) {
        return ingredient.isOf(Items.IRON_INGOT);
    }

    public static float getShotDamage(ItemStack stack) {
        int power = EnchantmentHelper.getLevel(Enchantments.POWER, stack);
        if (power <= 0) {
            return BASE_DAMAGE;
        }
        return BASE_DAMAGE * (1.0f + 0.25f * (power + 1));
    }

    public static int getSingleReloadTicks(ItemStack stack) {
        int quickCharge = EnchantmentHelper.getLevel(Enchantments.QUICK_CHARGE, stack);
        return Math.max(SINGLE_MIN_RELOAD_TICKS, SINGLE_RELOAD_TICKS - (quickCharge * 5));
    }

    public static int getDualReloadTicks(ItemStack mainStack, ItemStack offStack) {
        int qcMain = EnchantmentHelper.getLevel(Enchantments.QUICK_CHARGE, mainStack);
        int qcOff = offStack.isEmpty() ? 0 : EnchantmentHelper.getLevel(Enchantments.QUICK_CHARGE, offStack);
        int quickCharge = Math.max(qcMain, qcOff);
        return Math.max(DUAL_MIN_RELOAD_TICKS, DUAL_RELOAD_TICKS - (quickCharge * 5));
    }

    @Override
    public boolean canMine(BlockState state, World world, BlockPos pos, PlayerEntity miner) {
        return false;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        return TypedActionResult.fail(user.getStackInHand(hand));
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        return ActionResult.FAIL;
    }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        return ActionResult.FAIL;
    }

    @Override
    public boolean allowNbtUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
        return false;
    }

    // ==================== SHOOTING (SINGLE 0.4s / DUAL ALTERNATING 0.3s) ====================

    public void handleShootInput(ServerWorld world, ServerPlayerEntity player) {
        ItemStack mainStack = player.getMainHandStack();
        if (!(mainStack.getItem() instanceof RepeatingFlintlockPistolItem)) {
            return;
        }

        boolean dual = isDualWielding(player);
        ItemStack offStack = dual ? player.getOffHandStack() : ItemStack.EMPTY;

        NbtCompound mainNbt = mainStack.getOrCreateNbt();
        NbtCompound offNbt = dual ? offStack.getOrCreateNbt() : null;

        if (mainNbt.getBoolean(NBT_RELOADING) || mainNbt.getInt(NBT_COOLDOWN) > 0) {
            return;
        }
        if (dual && (offNbt.getBoolean(NBT_RELOADING) || offNbt.getInt(NBT_COOLDOWN) > 0)) {
            return;
        }

        Hand firingHand = Hand.MAIN_HAND;
        ItemStack firingStack = mainStack;

        if (dual) {
            int mainAmmo = getAmmo(mainStack);
            int offAmmo = getAmmo(offStack);
            if (mainAmmo <= 0 && offAmmo <= 0) {
                world.playSound(null, player.getX(), player.getY(), player.getZ(),
                    FlintlockSounds.misfireTick(), SoundCategory.PLAYERS, 0.8f, 1.15f);
                mainNbt.putInt(NBT_COOLDOWN, 10);
                offNbt.putInt(NBT_COOLDOWN, 10);
                player.sendMessage(Text.translatable("message.matchlock_mod.empty").formatted(Formatting.RED), true);
                return;
            }

            boolean preferOffHand = mainNbt.getBoolean(NBT_NEXT_OFFHAND);
            if (preferOffHand && offAmmo > 0) {
                firingHand = Hand.OFF_HAND;
                firingStack = offStack;
                mainNbt.putBoolean(NBT_NEXT_OFFHAND, false);
            } else if (!preferOffHand && mainAmmo > 0) {
                firingHand = Hand.MAIN_HAND;
                firingStack = mainStack;
                mainNbt.putBoolean(NBT_NEXT_OFFHAND, true);
            } else if (mainAmmo > 0) {
                firingHand = Hand.MAIN_HAND;
                firingStack = mainStack;
                mainNbt.putBoolean(NBT_NEXT_OFFHAND, true);
            } else {
                firingHand = Hand.OFF_HAND;
                firingStack = offStack;
                mainNbt.putBoolean(NBT_NEXT_OFFHAND, false);
            }
        } else {
            if (getAmmo(mainStack) <= 0) {
                world.playSound(null, player.getX(), player.getY(), player.getZ(),
                    FlintlockSounds.misfireTick(), SoundCategory.PLAYERS, 0.8f, 1.15f);
                mainNbt.putInt(NBT_COOLDOWN, 10);
                player.sendMessage(Text.translatable("message.matchlock_mod.empty").formatted(Formatting.RED), true);
                return;
            }
        }

        // Cancel inspect if currently spinning
        mainNbt.putInt(NBT_INSPECT_TICKS, 0);
        if (dual) {
            offNbt.putInt(NBT_INSPECT_TICKS, 0);
        }

        // Check rain or underwater misfire (single: 0.3s, dual: 0.1s)
        boolean isWet = player.isSubmergedInWater()
            || player.isTouchingWaterOrRain()
            || world.hasRain(player.getBlockPos().up());

        long firingGeoId = GeoItem.getOrAssignId(firingStack, world);
        Vec3d muzzlePos = getMuzzleWorldPos(player, firingHand);

        if (isWet) {
            int misfireCd = dual ? DUAL_MISFIRE_COOLDOWN_TICKS : SINGLE_MISFIRE_COOLDOWN_TICKS;
            mainNbt.putInt(NBT_COOLDOWN, misfireCd);
            if (dual) {
                offNbt.putInt(NBT_COOLDOWN, misfireCd);
            }

            String misfireAnim = dual
                ? (isRightSide(player, firingHand) ? "dual_misfire" : "dual_misfire_left")
                : "misfire";
            triggerAnim(player, firingGeoId, CONTROLLER_NAME, misfireAnim);

            world.playSound(null, player.getX(), player.getY(), player.getZ(),
                FlintlockSounds.misfireTick(), SoundCategory.PLAYERS, 0.9f, dual ? 1.05f : 0.95f);
            world.spawnParticles(ParticleTypes.SMOKE, muzzlePos.x, muzzlePos.y, muzzlePos.z, 2, 0.03, 0.03, 0.03, 0.015);
            world.spawnParticles(ParticleTypes.SPLASH, muzzlePos.x, muzzlePos.y, muzzlePos.z, 3, 0.06, 0.06, 0.06, 0.03);
            player.sendMessage(Text.translatable("message.matchlock_mod.wet_misfire").formatted(Formatting.AQUA), true);
            return;
        }

        setAmmo(firingStack, getAmmo(firingStack) - 1);
        int shootCd = dual ? DUAL_SHOOT_COOLDOWN_TICKS : SINGLE_SHOOT_COOLDOWN_TICKS;
        mainNbt.putInt(NBT_COOLDOWN, shootCd);
        if (dual) {
            offNbt.putInt(NBT_COOLDOWN, shootCd);
        }

        String shootAnim = dual
            ? (isRightSide(player, firingHand) ? "dual_shoot" : "dual_shoot_left")
            : "shoot";
        triggerAnim(player, firingGeoId, CONTROLLER_NAME, shootAnim);

        float damage = getShotDamage(firingStack);
        MatchlockMod.CopperAmmoEntity bullet = new MatchlockMod.CopperAmmoEntity(world, player, damage, 0);
        bullet.setPosition(muzzlePos.x, muzzlePos.y, muzzlePos.z);
        bullet.configureShot(muzzlePos, MAX_DAMAGE_RANGE, true, MAX_BULLET_AGE_TICKS, true);
        bullet.setVelocity(player, player.getPitch(), player.getYaw(), 0.0f, 3.6f, dual ? 1.5f : 1.1f);
        world.spawnEntity(bullet);

        world.playSound(null, player.getX(), player.getY(), player.getZ(),
            FlintlockSounds.fireBoom(), SoundCategory.PLAYERS, 1.0f, dual ? 1.32f : 1.22f);

        Vec3d fxPos = muzzlePos.add(player.getRotationVec(1.0f).normalize().multiply(0.35));
        world.spawnParticles(ParticleTypes.SMALL_FLAME, fxPos.x, fxPos.y, fxPos.z, 1, 0.015, 0.015, 0.015, 0.01);
        world.spawnParticles(ParticleTypes.SMOKE, fxPos.x, fxPos.y, fxPos.z, 2, 0.03, 0.03, 0.03, 0.015);

        // Subtle recoil kick matching right/left hand (supports MainArm.LEFT)
        float pitchKick = dual ? 1.4f : 1.8f;
        float yawKick = (isRightSide(player, firingHand) ? 0.35f : -0.35f) + (world.random.nextFloat() - 0.5f) * 0.4f;
        FlintlockNetworking.sendRecoilPacket(player, pitchKick, yawKick);

        sendAmmoHud(player, mainStack, offStack, dual, Formatting.GOLD);

        final Hand breakHand = firingHand;
        firingStack.damage(1, player, p -> p.sendToolBreakStatus(breakHand));
    }

    // ==================== RELOADING (SINGLE 3.0s / DUAL 5.0s, PRESS R) ====================

    public void handleReloadInput(ServerWorld world, ServerPlayerEntity player) {
        ItemStack mainStack = player.getMainHandStack();
        if (!(mainStack.getItem() instanceof RepeatingFlintlockPistolItem)) {
            return;
        }

        boolean dual = isDualWielding(player);
        ItemStack offStack = dual ? player.getOffHandStack() : ItemStack.EMPTY;

        NbtCompound mainNbt = mainStack.getOrCreateNbt();
        NbtCompound offNbt = dual ? offStack.getOrCreateNbt() : null;

        if (mainNbt.getBoolean(NBT_RELOADING) || (dual && offNbt.getBoolean(NBT_RELOADING))) {
            return;
        }

        boolean needReload = getAmmo(mainStack) < MAX_AMMO || (dual && getAmmo(offStack) < MAX_AMMO);
        if (!needReload) {
            return;
        }

        if (!player.getAbilities().creativeMode && countSharedAmmo(player) <= 0) {
            player.sendMessage(Text.translatable("message.matchlock_mod.no_ammo").formatted(Formatting.RED), true);
            return;
        }

        mainNbt.putBoolean(NBT_RELOADING, true);
        mainNbt.putInt(NBT_RELOAD_TICKS, 0);
        mainNbt.putBoolean(NBT_RELOAD_DUAL, dual);
        mainNbt.putInt(NBT_INSPECT_TICKS, 0);

        boolean mainIsRight = isRightSide(player, Hand.MAIN_HAND);
        long mainGeoId = GeoItem.getOrAssignId(mainStack, world);
        triggerAnim(player, mainGeoId, CONTROLLER_NAME,
            dual ? (mainIsRight ? "dual_reload" : "dual_reload_left") : "reload");

        if (dual) {
            offNbt.putBoolean(NBT_RELOADING, true);
            offNbt.putInt(NBT_RELOAD_TICKS, 0);
            offNbt.putBoolean(NBT_RELOAD_DUAL, true);
            offNbt.putInt(NBT_INSPECT_TICKS, 0);

            long offGeoId = GeoItem.getOrAssignId(offStack, world);
            triggerAnim(player, offGeoId, CONTROLLER_NAME,
                mainIsRight ? "dual_reload_left" : "dual_reload");
        }
    }

    // ==================== INSPECT SPIN (SINGLE 3.0s / DUAL 3.0s, PRESS G) ====================

    public void handleInspectInput(ServerWorld world, ServerPlayerEntity player) {
        ItemStack mainStack = player.getMainHandStack();
        if (!(mainStack.getItem() instanceof RepeatingFlintlockPistolItem)) {
            return;
        }

        boolean dual = isDualWielding(player);
        ItemStack offStack = dual ? player.getOffHandStack() : ItemStack.EMPTY;

        NbtCompound mainNbt = mainStack.getOrCreateNbt();
        NbtCompound offNbt = dual ? offStack.getOrCreateNbt() : null;

        if (mainNbt.getBoolean(NBT_RELOADING) || mainNbt.getInt(NBT_COOLDOWN) > 0 || mainNbt.getInt(NBT_INSPECT_TICKS) > 0) {
            return;
        }
        if (dual && (offNbt.getBoolean(NBT_RELOADING) || offNbt.getInt(NBT_COOLDOWN) > 0 || offNbt.getInt(NBT_INSPECT_TICKS) > 0)) {
            return;
        }

        int duration = dual ? DUAL_INSPECT_TICKS : SINGLE_INSPECT_TICKS;
        mainNbt.putInt(NBT_INSPECT_TICKS, duration);
        mainNbt.putBoolean(NBT_INSPECT_DUAL, dual);

        boolean mainIsRight = isRightSide(player, Hand.MAIN_HAND);
        long mainGeoId = GeoItem.getOrAssignId(mainStack, world);
        triggerAnim(player, mainGeoId, CONTROLLER_NAME,
            dual ? (mainIsRight ? "dual_inspect" : "dual_inspect_left") : "inspect");

        if (dual) {
            offNbt.putInt(NBT_INSPECT_TICKS, duration);
            offNbt.putBoolean(NBT_INSPECT_DUAL, true);

            long offGeoId = GeoItem.getOrAssignId(offStack, world);
            triggerAnim(player, offGeoId, CONTROLLER_NAME,
                mainIsRight ? "dual_inspect_left" : "dual_inspect");
        }
    }

    // ==================== INVENTORY TICK: COOLDOWN, RELOAD & INSPECT SYNC ====================

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (world.isClient || !(entity instanceof ServerPlayerEntity player)) {
            return;
        }

        boolean isMain = (player.getMainHandStack() == stack);
        boolean isOff = (player.getOffHandStack() == stack);
        NbtCompound nbt = stack.getOrCreateNbt();

        int cd = nbt.getInt(NBT_COOLDOWN);
        if (cd > 0) {
            nbt.putInt(NBT_COOLDOWN, cd - 1);
        }

        if (isOff && !isHoldingPistolInMainHand(player)) {
            if (nbt.getBoolean(NBT_RELOADING)) {
                nbt.putBoolean(NBT_RELOADING, false);
                nbt.putInt(NBT_RELOAD_TICKS, 0);
            }
            if (nbt.getInt(NBT_INSPECT_TICKS) > 0) {
                nbt.putInt(NBT_INSPECT_TICKS, 0);
            }
            return;
        }

        if (!isMain && !isOff) {
            if (nbt.getBoolean(NBT_RELOADING)) {
                nbt.putBoolean(NBT_RELOADING, false);
                nbt.putInt(NBT_RELOAD_TICKS, 0);
            }
            if (nbt.getInt(NBT_INSPECT_TICKS) > 0) {
                nbt.putInt(NBT_INSPECT_TICKS, 0);
            }
            return;
        }

        // Only the main-hand pistol coordinates sounds and reload completion to avoid duplicates
        if (!isMain) {
            return;
        }

        // 1. Handle Inspect
        int inspectTicks = nbt.getInt(NBT_INSPECT_TICKS);
        if (inspectTicks > 0) {
            boolean wasDual = nbt.getBoolean(NBT_INSPECT_DUAL);
            if (wasDual && !isDualWielding(player)) {
                nbt.putInt(NBT_INSPECT_TICKS, 0);
            } else {
                int total = wasDual ? DUAL_INSPECT_TICKS : SINGLE_INSPECT_TICKS;
                int elapsed = total - inspectTicks;
                if (wasDual) {
                    if (elapsed == 11) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.spinWhoosh(), SoundCategory.PLAYERS, 0.70f, 1.10f);
                    } else if (elapsed == 23) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.spinWhoosh(), SoundCategory.PLAYERS, 0.75f, 1.18f);
                    } else if (elapsed == 36) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.spinWhoosh(), SoundCategory.PLAYERS, 0.72f, 1.08f);
                    } else if (elapsed == 45) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.gripCatch(), SoundCategory.PLAYERS, 0.85f, 1.0f);
                    } else if (elapsed == 49) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.hammerCock(), SoundCategory.PLAYERS, 0.7f, 1.2f);
                    }
                } else {
                    if (elapsed == 11) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.spinWhoosh(), SoundCategory.PLAYERS, 0.65f, 1.05f);
                    } else if (elapsed == 23) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.spinWhoosh(), SoundCategory.PLAYERS, 0.70f, 1.12f);
                    } else if (elapsed == 36) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.spinWhoosh(), SoundCategory.PLAYERS, 0.68f, 1.02f);
                    } else if (elapsed == 45) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.gripCatch(), SoundCategory.PLAYERS, 0.8f, 1.0f);
                    } else if (elapsed == 49) {
                        world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.hammerCock(), SoundCategory.PLAYERS, 0.65f, 1.2f);
                    }
                }
                nbt.putInt(NBT_INSPECT_TICKS, inspectTicks - 1);
                if (wasDual && isDualWielding(player)) {
                    player.getOffHandStack().getOrCreateNbt().putInt(NBT_INSPECT_TICKS, inspectTicks - 1);
                }
            }
        }

        // 2. Handle Reload (3.0s = 60 ticks single; 5.0s = 100 ticks dual)
        if (nbt.getBoolean(NBT_RELOADING)) {
            boolean wasDual = nbt.getBoolean(NBT_RELOAD_DUAL);
            if (wasDual && !isDualWielding(player)) {
                nbt.putBoolean(NBT_RELOADING, false);
                nbt.putInt(NBT_RELOAD_TICKS, 0);
                return;
            }

            int ticks = nbt.getInt(NBT_RELOAD_TICKS) + 1;
            nbt.putInt(NBT_RELOAD_TICKS, ticks);
            if (wasDual && isDualWielding(player)) {
                player.getOffHandStack().getOrCreateNbt().putInt(NBT_RELOAD_TICKS, ticks);
            }
            ItemStack currentOff = (wasDual && isDualWielding(player)) ? player.getOffHandStack() : ItemStack.EMPTY;
            int targetTicks = wasDual ? getDualReloadTicks(stack, currentOff) : getSingleReloadTicks(stack);

            if (wasDual) {
                if (ticks == 20) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.leverForward(), SoundCategory.PLAYERS, 0.85f, 0.95f);
                } else if (ticks == 37) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.drumLoad(), SoundCategory.PLAYERS, 0.9f, 0.95f);
                } else if (ticks == 54) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.leverBack(), SoundCategory.PLAYERS, 0.85f, 0.95f);
                } else if (ticks == 70) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.frizzenClose(), SoundCategory.PLAYERS, 0.85f, 1.0f);
                } else if (ticks == 75) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.hammerCock(), SoundCategory.PLAYERS, 0.95f, 1.05f);
                }
            } else {
                if (ticks == 10) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.leverForward(), SoundCategory.PLAYERS, 0.8f, 1.0f);
                } else if (ticks == 20) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.drumLoad(), SoundCategory.PLAYERS, 0.85f, 1.0f);
                } else if (ticks == 30) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.leverBack(), SoundCategory.PLAYERS, 0.8f, 1.0f);
                } else if (ticks == 38) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.frizzenClose(), SoundCategory.PLAYERS, 0.8f, 1.05f);
                } else if (ticks == 41) {
                    world.playSound(null, player.getX(), player.getY(), player.getZ(), FlintlockSounds.hammerCock(), SoundCategory.PLAYERS, 0.9f, 1.1f);
                }
            }

            if (ticks >= targetTicks) {
                refillPistolFromInventory(player, stack);
                nbt.putBoolean(NBT_RELOADING, false);
                nbt.putInt(NBT_RELOAD_TICKS, 0);

                ItemStack offStack = ItemStack.EMPTY;
                if (wasDual && isDualWielding(player)) {
                    offStack = player.getOffHandStack();
                    refillPistolFromInventory(player, offStack);
                    NbtCompound offNbt = offStack.getOrCreateNbt();
                    offNbt.putBoolean(NBT_RELOADING, false);
                    offNbt.putInt(NBT_RELOAD_TICKS, 0);
                }

                sendAmmoHud(player, stack, offStack, wasDual, Formatting.GREEN);
            }
        }
    }

    // ==================== SHARED AMMO HELPERS (COPPER AMMO VIA TAG musket_ammo) ====================

    private static void refillPistolFromInventory(PlayerEntity player, ItemStack pistolStack) {
        int currentAmmo = getAmmo(pistolStack);
        int needed = MAX_AMMO - currentAmmo;
        if (needed <= 0) {
            return;
        }

        int loaded = player.getAbilities().creativeMode
            ? needed
            : consumeSharedAmmo(player, needed);
        setAmmo(pistolStack, currentAmmo + loaded);
    }

    private static void sendAmmoHud(ServerPlayerEntity player, ItemStack mainStack, ItemStack offStack, boolean dual, Formatting color) {
        if (dual && !offStack.isEmpty()) {
            player.sendMessage(Text.translatable(
                "tooltip.matchlock_mod.dual_ammo",
                getAmmo(mainStack), MAX_AMMO,
                getAmmo(offStack), MAX_AMMO
            ).formatted(color), true);
        } else {
            player.sendMessage(Text.translatable(
                "tooltip.matchlock_mod.ammo",
                getAmmo(mainStack), MAX_AMMO
            ).formatted(color), true);
        }
    }

    public static int getAmmo(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains(NBT_AMMO)) {
            return MAX_AMMO;
        }
        return nbt.getInt(NBT_AMMO);
    }

    public static void setAmmo(ItemStack stack, int ammo) {
        stack.getOrCreateNbt().putInt(NBT_AMMO, Math.max(0, Math.min(MAX_AMMO, ammo)));
    }

    public static boolean isReloading(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(NBT_RELOADING);
    }

    private static int countSharedAmmo(PlayerEntity player) {
        int total = 0;
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack s = player.getInventory().getStack(i);
            if (s.isIn(MatchlockMod.MUSKET_AMMO)) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static int consumeSharedAmmo(PlayerEntity player, int amount) {
        int remaining = amount;
        for (int i = 0; i < player.getInventory().size() && remaining > 0; i++) {
            ItemStack s = player.getInventory().getStack(i);
            if (s.isIn(MatchlockMod.MUSKET_AMMO)) {
                int take = Math.min(remaining, s.getCount());
                s.decrement(take);
                remaining -= take;
            }
        }
        return amount - remaining;
    }

    private static Vec3d getMuzzleWorldPos(ServerPlayerEntity player, Hand hand) {
        Vec3d look = player.getRotationVec(1.0f).normalize();
        Vec3d right = look.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        if (right.lengthSquared() < 1.0e-6) {
            right = Vec3d.fromPolar(0.0f, player.getYaw() + 90.0f);
        } else {
            right = right.normalize();
        }
        double sideOffset = isRightSide(player, hand) ? 0.34 : -0.34;
        return player.getEyePos()
            .add(look.multiply(0.85))
            .add(right.multiply(sideOffset))
            .add(0.0, -0.16, 0.0);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.matchlock_mod.ammo", getAmmo(stack), MAX_AMMO).formatted(Formatting.GOLD));
        tooltip.add(Text.translatable("tooltip.matchlock_mod.shared_ammo").formatted(Formatting.DARK_GRAY));
    }

    // ==================== GECKOLIB 4 ANIMATION & RENDERER (12 ANIMATIONS) ====================

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, CONTROLLER_NAME, 0, state -> PlayState.STOP)
            .triggerableAnim("shoot", ANIM_SHOOT)
            .triggerableAnim("misfire", ANIM_MISFIRE)
            .triggerableAnim("reload", ANIM_RELOAD)
            .triggerableAnim("inspect", ANIM_INSPECT)
            .triggerableAnim("dual_shoot", ANIM_DUAL_SHOOT)
            .triggerableAnim("dual_shoot_left", ANIM_DUAL_SHOOT_LEFT)
            .triggerableAnim("dual_misfire", ANIM_DUAL_MISFIRE)
            .triggerableAnim("dual_misfire_left", ANIM_DUAL_MISFIRE_LEFT)
            .triggerableAnim("dual_reload", ANIM_DUAL_RELOAD)
            .triggerableAnim("dual_reload_left", ANIM_DUAL_RELOAD_LEFT)
            .triggerableAnim("dual_inspect", ANIM_DUAL_INSPECT)
            .triggerableAnim("dual_inspect_left", ANIM_DUAL_INSPECT_LEFT));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    @Override
    public void createRenderer(Consumer<Object> consumer) {
        clientRendererFactory.accept(consumer);
    }

    @Override
    public Supplier<Object> getRenderProvider() {
        return this.renderProvider;
    }
}
