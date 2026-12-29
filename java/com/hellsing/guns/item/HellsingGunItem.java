package com.hellsing.guns.item;

import com.hellsing.guns.HellsingGunsMod;
import com.hellsing.guns.entity.HellsingBulletEntity;
import com.hellsing.guns.network.HellsingNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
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
import net.minecraft.util.math.MathHelper;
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

public class HellsingGunItem extends Item implements GeoItem {
    public enum GunType {
        CASULL("hellsing_454_casull", 6, 12.0f, 0, 8, 5, 2.0f, 0.55f, false),
        JACKAL("hellsing_13mm_jackal", 6, 16.0f, 1, 10, 5, 3.0f, 0.80f, true);

        public final String id;
        public final int maxAmmo;
        public final float damage;
        public final int pierce;
        public final int singleFireCooldown;
        public final int dualFireCooldown;
        public final float recoilPitch;
        public final float recoilYaw;
        public final boolean isJackal;

        GunType(
            String id, int maxAmmo, float damage, int pierce,
            int singleFireCooldown, int dualFireCooldown,
            float recoilPitch, float recoilYaw, boolean isJackal
        ) {
            this.id = id;
            this.maxAmmo = maxAmmo;
            this.damage = damage;
            this.pierce = pierce;
            this.singleFireCooldown = singleFireCooldown;
            this.dualFireCooldown = dualFireCooldown;
            this.recoilPitch = recoilPitch;
            this.recoilYaw = recoilYaw;
            this.isJackal = isJackal;
        }
    }

    public static final int SINGLE_RELOAD_TICKS = 60; // 3.0s
    public static final int DUAL_RELOAD_TICKS = 80;   // 4.0s Inverted Cross Reload
    public static final int INSPECT_TICKS = 180;      // 9.0s Inspect "Alucard - The Crimson Ritual"

    private static final String NBT_AMMO = "HellsingAmmo";
    private static final String NBT_COOLDOWN = "HellsingCooldown";
    private static final String NBT_RELOADING = "HellsingReloading";
    private static final String NBT_RELOAD_TICKS = "HellsingReloadTicks";
    private static final String NBT_RELOAD_TOTAL = "HellsingReloadTotal";
    private static final String NBT_RELOAD_DUAL = "HellsingReloadDual";
    private static final String NBT_NEXT_OFFHAND = "HellsingNextOffhand";
    private static final String NBT_SHELL_TICKS = "HellsingShellTicks";
    private static final String NBT_SHELL_JACKAL = "HellsingShellJackal";

    private static final String NBT_SHOOT_ALT = "HellsingShootAlt";
    private static final String NBT_INSPECTING = "HellsingInspecting";
    private static final String NBT_INSPECT_TICKS = "HellsingInspectTicks";
    private static final String NBT_INSPECT_TOTAL = "HellsingInspectTotal";
    private static final String NBT_INSPECT_DUAL = "HellsingInspectDual";

    private static final String CONTROLLER_NAME = "hellsing_controller";
    private static final String SHOOT_CONTROLLER_NAME = "hellsing_shoot_controller";

    // Assigned client-side in HellsingGunsClient
    public static Consumer<Consumer<Object>> clientRendererFactory = c -> {};

    private final GunType gunType;
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final Supplier<Object> renderProvider = GeoItem.makeRenderer(this);

    private final RawAnimation animShootA;
    private final RawAnimation animShootB;
    private final RawAnimation animDualShootA;
    private final RawAnimation animDualShootB;
    private final RawAnimation animReload;
    private final RawAnimation animReloadRight;
    private final RawAnimation animReloadLeft;
    private final RawAnimation animInspect;
    private final RawAnimation animReset;

    public HellsingGunItem(Settings settings, GunType gunType) {
        super(settings);
        this.gunType = gunType;
        String p = "animation." + gunType.id + ".";
        this.animShootA = RawAnimation.begin().thenPlay(p + "shoot");
        this.animShootB = RawAnimation.begin().thenPlay(p + "shoot_b");
        this.animDualShootA = RawAnimation.begin().thenPlay(p + "dual_shoot");
        this.animDualShootB = RawAnimation.begin().thenPlay(p + "dual_shoot_b");
        this.animReload = RawAnimation.begin().thenPlay(p + "reload");
        this.animReloadRight = RawAnimation.begin().thenPlay(p + "reload_right");
        this.animReloadLeft = RawAnimation.begin().thenPlay(p + "reload_left");
        this.animInspect = RawAnimation.begin().thenPlay(p + "inspect");
        this.animReset = RawAnimation.begin().thenPlay(p + "reset");
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    public GunType getGunType() {
        return this.gunType;
    }

    public static boolean isRightVisualHand(PlayerEntity player, Hand hand) {
        return (hand == Hand.MAIN_HAND) == (player.getMainArm() == Arm.RIGHT);
    }

    // ==================== BLOCK VANILLA MINING / USE ====================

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

    // ==================== HOLD LEFT-CLICK SHOOT (SINGLE & DUAL ALTERNATING) ====================

    public static void handleShootInput(ServerWorld world, ServerPlayerEntity player) {
        ItemStack mainStack = player.getMainHandStack();
        if (!(mainStack.getItem() instanceof HellsingGunItem mainGun)) {
            return;
        }

        boolean dual = HellsingGunsMod.isDualWielding(player);
        ItemStack offStack = dual ? player.getOffHandStack() : ItemStack.EMPTY;
        HellsingGunItem offGun = dual ? (HellsingGunItem) offStack.getItem() : null;

        NbtCompound mainNbt = mainStack.getOrCreateNbt();
        NbtCompound offNbt = dual ? offStack.getOrCreateNbt() : null;

        if (mainNbt.getBoolean(NBT_RELOADING) || mainNbt.getInt(NBT_COOLDOWN) > 0) {
            return;
        }
        if (dual && (offNbt.getBoolean(NBT_RELOADING) || offNbt.getInt(NBT_COOLDOWN) > 0)) {
            return;
        }

        // Cancel inspect instantaneously so left-click fires with zero delay
        if (mainNbt.getBoolean(NBT_INSPECTING) || (dual && offNbt.getBoolean(NBT_INSPECTING))) {
            cancelInspect(world, player, mainStack, offStack, dual, true);
        }

        Hand firingHand = Hand.MAIN_HAND;
        ItemStack firingStack = mainStack;
        HellsingGunItem firingGun = mainGun;

        if (dual) {
            int mainAmmo = getAmmo(mainStack, mainGun.gunType);
            int offAmmo = getAmmo(offStack, offGun.gunType);
            if (mainAmmo <= 0 && offAmmo <= 0) {
                playEmptyClickSound(world, player);
                mainNbt.putInt(NBT_COOLDOWN, 8);
                offNbt.putInt(NBT_COOLDOWN, 8);
                player.sendMessage(Text.translatable("message.hellsing_guns.empty").formatted(Formatting.RED), true);
                return;
            }

            boolean preferOff = mainNbt.getBoolean(NBT_NEXT_OFFHAND);
            if (preferOff && offAmmo > 0) {
                firingHand = Hand.OFF_HAND;
                firingStack = offStack;
                firingGun = offGun;
                mainNbt.putBoolean(NBT_NEXT_OFFHAND, false);
            } else if (!preferOff && mainAmmo > 0) {
                firingHand = Hand.MAIN_HAND;
                firingStack = mainStack;
                firingGun = mainGun;
                mainNbt.putBoolean(NBT_NEXT_OFFHAND, true);
            } else if (mainAmmo > 0) {
                firingHand = Hand.MAIN_HAND;
                firingStack = mainStack;
                firingGun = mainGun;
                mainNbt.putBoolean(NBT_NEXT_OFFHAND, true);
            } else {
                firingHand = Hand.OFF_HAND;
                firingStack = offStack;
                firingGun = offGun;
                mainNbt.putBoolean(NBT_NEXT_OFFHAND, false);
            }
        } else {
            if (getAmmo(mainStack, mainGun.gunType) <= 0) {
                playEmptyClickSound(world, player);
                mainNbt.putInt(NBT_COOLDOWN, 8);
                player.sendMessage(Text.translatable("message.hellsing_guns.empty").formatted(Formatting.RED), true);
                return;
            }
        }

        // Consume 1 bullet
        GunType gt = firingGun.gunType;
        int newAmmo = getAmmo(firingStack, gt) - 1;
        setAmmo(firingStack, gt, newAmmo);

        int cd = dual ? gt.dualFireCooldown : gt.singleFireCooldown;
        mainNbt.putInt(NBT_COOLDOWN, cd);
        if (dual) {
            offNbt.putInt(NBT_COOLDOWN, cd);
        }

        // Toggle alternating clip (_a / _b) on dedicated 0-transition shoot controller
        // so GeckoLib 4 always restarts recoil from t=0 even on rapid back-to-back shots
        NbtCompound firingNbt = firingStack.getOrCreateNbt();
        boolean alt = firingNbt.getBoolean(NBT_SHOOT_ALT);
        firingNbt.putBoolean(NBT_SHOOT_ALT, !alt);
        String shootAnim = dual
            ? (alt ? "dual_shoot_b" : "dual_shoot")
            : (alt ? "shoot_b" : "shoot");

        long geoId = GeoItem.getOrAssignId(firingStack, world);
        firingGun.triggerAnim(player, geoId, SHOOT_CONTROLLER_NAME, shootAnim);

        // Spawn high-velocity straight bullet
        Vec3d look = player.getRotationVec(1.0f).normalize();
        Vec3d muzzle = getMuzzleWorldPos(player, firingHand);
        HellsingBulletEntity bullet = new HellsingBulletEntity(world, player, gt.damage, gt.pierce, gt.isJackal);
        bullet.setPosition(muzzle.x, muzzle.y, muzzle.z);
        bullet.setStartPos(muzzle);
        bullet.setVelocity(look.multiply(4.6));
        world.spawnEntity(bullet);

        // Clean subtle muzzle smoke pushed forward so rapid fire never flashes orange blocks/crosses over aim
        Vec3d smokePos = muzzle.add(look.multiply(0.55));
        world.spawnParticles(ParticleTypes.SMOKE, smokePos.x, smokePos.y, smokePos.z, 1, 0.015, 0.015, 0.015, 0.008);
        playGunshotSound(world, player, gt.isJackal);
        firingNbt.putInt(NBT_SHELL_TICKS, gt.isJackal ? 4 : 3);
        firingNbt.putBoolean(NBT_SHELL_JACKAL, gt.isJackal);

        float yawSign = isRightVisualHand(player, firingHand) ? 1.0f : -1.0f;
        HellsingNetworking.sendRecoil(player, gt.recoilPitch, yawSign * gt.recoilYaw);
        sendAmmoHud(player, mainStack, mainGun, offStack, offGun, dual, Formatting.GOLD);
    }

    // ==================== R-KEY INVERTED CROSS RELOAD (NO MAGAZINE SWAP!) ====================

    public static void handleReloadInput(ServerWorld world, ServerPlayerEntity player) {
        ItemStack mainStack = player.getMainHandStack();
        if (!(mainStack.getItem() instanceof HellsingGunItem mainGun)) {
            return;
        }

        boolean dual = HellsingGunsMod.isDualWielding(player);
        ItemStack offStack = dual ? player.getOffHandStack() : ItemStack.EMPTY;
        HellsingGunItem offGun = dual ? (HellsingGunItem) offStack.getItem() : null;

        NbtCompound mainNbt = mainStack.getOrCreateNbt();
        NbtCompound offNbt = dual ? offStack.getOrCreateNbt() : null;

        if (mainNbt.getBoolean(NBT_RELOADING) || (dual && offNbt.getBoolean(NBT_RELOADING))) {
            return;
        }

        if (mainNbt.getBoolean(NBT_INSPECTING) || (dual && offNbt.getBoolean(NBT_INSPECTING))) {
            cancelInspect(world, player, mainStack, offStack, dual, true);
        }

        boolean mainNeeds = getAmmo(mainStack, mainGun.gunType) < mainGun.gunType.maxAmmo;
        boolean offNeeds = dual && getAmmo(offStack, offGun.gunType) < offGun.gunType.maxAmmo;
        if (!mainNeeds && !offNeeds) {
            sendAmmoHud(player, mainStack, mainGun, offStack, offGun, dual, Formatting.GREEN);
            return;
        }

        int totalTicks = dual ? DUAL_RELOAD_TICKS : SINGLE_RELOAD_TICKS;

        mainNbt.putBoolean(NBT_RELOADING, true);
        mainNbt.putInt(NBT_RELOAD_TICKS, totalTicks);
        mainNbt.putInt(NBT_RELOAD_TOTAL, totalTicks);
        mainNbt.putBoolean(NBT_RELOAD_DUAL, dual);
        mainNbt.putInt(NBT_COOLDOWN, 0);
        mainNbt.putInt(NBT_SHELL_TICKS, 0);

        long mainId = GeoItem.getOrAssignId(mainStack, world);
        if (dual) {
            offNbt.putBoolean(NBT_RELOADING, true);
            offNbt.putInt(NBT_RELOAD_TICKS, totalTicks);
            offNbt.putInt(NBT_RELOAD_TOTAL, totalTicks);
            offNbt.putBoolean(NBT_RELOAD_DUAL, true);
            offNbt.putInt(NBT_COOLDOWN, 0);
            offNbt.putInt(NBT_SHELL_TICKS, 0);

            String mainAnim = isRightVisualHand(player, Hand.MAIN_HAND) ? "reload_right" : "reload_left";
            String offAnim = isRightVisualHand(player, Hand.OFF_HAND) ? "reload_right" : "reload_left";
            mainGun.triggerAnim(player, mainId, CONTROLLER_NAME, mainAnim);
            long offId = GeoItem.getOrAssignId(offStack, world);
            offGun.triggerAnim(player, offId, CONTROLLER_NAME, offAnim);
        } else {
            mainGun.triggerAnim(player, mainId, CONTROLLER_NAME, "reload");
        }

        // Anime-style coat sweep & crisp gun spin/draw sound
        playReloadStartSound(world, player);
        player.sendMessage(Text.translatable("message.hellsing_guns.reloading").formatted(Formatting.DARK_RED), true);
    }

    // ==================== G-KEY MIRAGE-STYLE INSPECT + ALUCARD MONOLOGUE ====================

    public static void handleInspectInput(ServerWorld world, ServerPlayerEntity player) {
        ItemStack mainStack = player.getMainHandStack();
        if (!(mainStack.getItem() instanceof HellsingGunItem mainGun)) {
            return;
        }

        boolean dual = HellsingGunsMod.isDualWielding(player);
        ItemStack offStack = dual ? player.getOffHandStack() : ItemStack.EMPTY;
        HellsingGunItem offGun = dual ? (HellsingGunItem) offStack.getItem() : null;

        NbtCompound mainNbt = mainStack.getOrCreateNbt();
        NbtCompound offNbt = dual ? offStack.getOrCreateNbt() : null;

        if (mainNbt.getBoolean(NBT_RELOADING) || (dual && offNbt.getBoolean(NBT_RELOADING))) {
            return;
        }

        // Pressing G again while inspecting toggles it off cleanly
        if (mainNbt.getBoolean(NBT_INSPECTING) || (dual && offNbt.getBoolean(NBT_INSPECTING))) {
            cancelInspect(world, player, mainStack, offStack, dual, true);
            return;
        }

        mainNbt.putBoolean(NBT_INSPECTING, true);
        mainNbt.putInt(NBT_INSPECT_TICKS, INSPECT_TICKS);
        mainNbt.putInt(NBT_INSPECT_TOTAL, INSPECT_TICKS);
        mainNbt.putBoolean(NBT_INSPECT_DUAL, dual);
        mainNbt.putInt(NBT_COOLDOWN, 0);

        long mainId = GeoItem.getOrAssignId(mainStack, world);
        mainGun.triggerAnim(player, mainId, CONTROLLER_NAME, "inspect");

        if (dual && offGun != null) {
            offNbt.putBoolean(NBT_INSPECTING, true);
            offNbt.putInt(NBT_INSPECT_TICKS, INSPECT_TICKS);
            offNbt.putInt(NBT_INSPECT_TOTAL, INSPECT_TICKS);
            offNbt.putBoolean(NBT_INSPECT_DUAL, true);
            offNbt.putInt(NBT_COOLDOWN, 0);

            long offId = GeoItem.getOrAssignId(offStack, world);
            offGun.triggerAnim(player, offId, CONTROLLER_NAME, "inspect");
        }

        // Controllable non-positional voice line on inspecting player + controllable 3D audio for nearby players
        HellsingNetworking.sendInspectSound(player, true);
        HellsingNetworking.sendInspectSoundWorld(world, player, true);
        player.sendMessage(Text.translatable("message.hellsing_guns.inspecting").formatted(Formatting.DARK_RED), true);
    }

    private static void cancelInspect(
        ServerWorld world, ServerPlayerEntity player,
        ItemStack mainStack, ItemStack offStack, boolean dual, boolean notifyClientSound
    ) {
        clearInspectState(mainStack);
        if (mainStack.getItem() instanceof HellsingGunItem mg) {
            long mainId = GeoItem.getOrAssignId(mainStack, world);
            mg.triggerAnim(player, mainId, CONTROLLER_NAME, "reset");
        }
        if (dual && !offStack.isEmpty()) {
            clearInspectState(offStack);
            if (offStack.getItem() instanceof HellsingGunItem og) {
                long offId = GeoItem.getOrAssignId(offStack, world);
                og.triggerAnim(player, offId, CONTROLLER_NAME, "reset");
            }
        }
        if (notifyClientSound) {
            HellsingNetworking.sendInspectSound(player, false);
            HellsingNetworking.sendInspectSoundWorld(world, player, false);
        }
    }

    // ==================== INVENTORY TICK: RELOAD TIMER & AUDIO CUES ====================

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (world.isClient || !(entity instanceof ServerPlayerEntity player)) {
            return;
        }
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) {
            return;
        }

        int cd = nbt.getInt(NBT_COOLDOWN);
        if (cd > 0) {
            nbt.putInt(NBT_COOLDOWN, cd - 1);
        }

        int shellTicks = nbt.getInt(NBT_SHELL_TICKS);
        if (shellTicks > 0) {
            if (shellTicks == 1) {
                playShellCasingSound((ServerWorld) world, player, nbt.getBoolean(NBT_SHELL_JACKAL));
            }
            nbt.putInt(NBT_SHELL_TICKS, shellTicks - 1);
        }

        if (nbt.getBoolean(NBT_INSPECTING)) {
            boolean isMainI = (stack == player.getMainHandStack());
            boolean isOffI = (stack == player.getOffHandStack());
            boolean wasDualI = nbt.getBoolean(NBT_INSPECT_DUAL);
            boolean nowDualI = HellsingGunsMod.isDualWielding(player);

            boolean phantomOff = isOffI && wasDualI && nowDualI && !isInspecting(player.getMainHandStack());
            boolean phantomMain = isMainI && wasDualI && nowDualI && !isInspecting(player.getOffHandStack());
            if ((!isMainI && !isOffI) || (wasDualI != nowDualI) || phantomOff || phantomMain) {
                clearInspectState(stack);
                ServerWorld swCancel = (ServerWorld) world;
                long cancelId = GeoItem.getOrAssignId(stack, swCancel);
                this.triggerAnim(player, cancelId, CONTROLLER_NAME, "reset");
                HellsingNetworking.sendInspectSound(player, false);
                HellsingNetworking.sendInspectSoundWorld(swCancel, player, false);
            } else if (!(isOffI && wasDualI)) {
                int remI = nbt.getInt(NBT_INSPECT_TICKS) - 1;
                nbt.putInt(NBT_INSPECT_TICKS, Math.max(0, remI));
                if (wasDualI && nowDualI) {
                    player.getOffHandStack().getOrCreateNbt().putInt(NBT_INSPECT_TICKS, Math.max(0, remI));
                }
                int totalI = Math.max(1, nbt.getInt(NBT_INSPECT_TOTAL));
                int elapsedI = totalI - remI;
                ServerWorld swI = (ServerWorld) world;

                // 6-phase mechanical Foley cues synced to Alucard - The Crimson Ritual (9.0s = 180 ticks)
                if (elapsedI == 1) {
                    swI.playSound(null, player.getX(), player.getY(), player.getZ(),
                        HellsingGunsMod.SOUND_RELOAD_START, SoundCategory.PLAYERS, 0.55f, 1.05f);
                } else if (elapsedI == 44) { // 2.20s Casull stop click
                    swI.playSound(null, player.getX(), player.getY(), player.getZ(),
                        HellsingGunsMod.SOUND_EMPTY_CLICK, SoundCategory.PLAYERS, 0.55f, 1.35f);
                } else if (elapsedI == 74) { // 3.70s Jackal spin mechanical click
                    swI.playSound(null, player.getX(), player.getY(), player.getZ(),
                        HellsingGunsMod.SOUND_EMPTY_CLICK, SoundCategory.PLAYERS, 0.65f, 1.15f);
                } else if (elapsedI == 85) { // 4.25s Dual spin swish/metallic ring (Casull)
                    swI.playSound(null, player.getX(), player.getY(), player.getZ(),
                        HellsingGunsMod.SOUND_SHELL_CASULL, SoundCategory.PLAYERS, 0.42f, 1.18f);
                } else if (elapsedI == 93) { // 4.65s Dual spin swish/metallic ring (Jackal)
                    swI.playSound(null, player.getX(), player.getY(), player.getZ(),
                        HellsingGunsMod.SOUND_SHELL_JACKAL, SoundCategory.PLAYERS, 0.46f, 1.12f);
                } else if (elapsedI == 105) { // 5.25s Dual spin catch click
                    swI.playSound(null, player.getX(), player.getY(), player.getZ(),
                        HellsingGunsMod.SOUND_EMPTY_CLICK, SoundCategory.PLAYERS, 0.72f, 0.95f);
                } else if (elapsedI == 118) { // 5.90s Reverse Cross deep metallic clash/lock
                    swI.playSound(null, player.getX(), player.getY(), player.getZ(),
                        HellsingGunsMod.SOUND_RELOAD_CROSS_LOCK, SoundCategory.PLAYERS, 0.92f, 0.94f);
                } else if (elapsedI == 130) { // 6.50s Crimson ritual pulse during Reverse Cross hold
                    swI.playSound(null, player.getX(), player.getY(), player.getZ(),
                        HellsingGunsMod.SOUND_RELOAD_PULSE, SoundCategory.PLAYERS, 0.75f, 0.96f);
                } else if (elapsedI == 174) { // 8.70s Final deep metallic click
                    swI.playSound(null, player.getX(), player.getY(), player.getZ(),
                        HellsingGunsMod.SOUND_RELOAD_FINISH, SoundCategory.PLAYERS, 0.75f, 0.85f);
                }

                if (remI <= 0) {
                    clearInspectState(stack);
                    if (wasDualI && nowDualI) {
                        clearInspectState(player.getOffHandStack());
                    }
                    HellsingNetworking.sendInspectSound(player, false);
                    HellsingNetworking.sendInspectSoundWorld(swI, player, false);
                }
            }
        }

        if (!nbt.getBoolean(NBT_RELOADING)) {
            return;
        }

        boolean isMain = (stack == player.getMainHandStack());
        boolean isOff = (stack == player.getOffHandStack());

        // Cancel reload if player swaps the gun away from their hands
        if (!isMain && !isOff) {
            clearReloadState(stack);
            return;
        }

        // Cancel phantom dual reload immediately if either gun was swapped/dropped
        boolean wasDual = nbt.getBoolean(NBT_RELOAD_DUAL);
        if (wasDual && !HellsingGunsMod.isDualWielding(player)) {
            clearReloadState(stack);
            return;
        }
        // Only the main-hand stack drives synchronized tick progression when dual-wielding
        if (isOff && wasDual) {
            return;
        }

        int remaining = nbt.getInt(NBT_RELOAD_TICKS) - 1;
        int total = Math.max(1, nbt.getInt(NBT_RELOAD_TOTAL));
        int elapsed = total - remaining;
        nbt.putInt(NBT_RELOAD_TICKS, Math.max(0, remaining));

        if (wasDual && HellsingGunsMod.isDualWielding(player)) {
            player.getOffHandStack().getOrCreateNbt().putInt(NBT_RELOAD_TICKS, Math.max(0, remaining));
        }

        ServerWorld sw = (ServerWorld) world;

        // Crisp slide catch click during spin-in at ~0.4s (tick 8)
        if (elapsed == 8) {
            sw.playSound(null, player.getX(), player.getY(), player.getZ(),
                HellsingGunsMod.SOUND_EMPTY_CLICK, SoundCategory.PLAYERS, 0.40f, 1.35f);
        }

        // Cross lock-in + Crimson Inverted Pentagram activation at ~0.85s (tick 17)
        if (elapsed == 17) {
            playReloadCrossLockSound(sw, player);
        }

        // Ominous dark ritual heartbeat pulse during pentagram hold
        if ((wasDual && (elapsed == 34 || elapsed == 52)) || (!wasDual && elapsed == 34)) {
            playReloadPulseSound(sw, player);
        }

        // Complete reload!
        if (remaining <= 0) {
            setAmmo(stack, this.gunType, this.gunType.maxAmmo);
            clearReloadState(stack);

            ItemStack offStack = ItemStack.EMPTY;
            HellsingGunItem offGun = null;
            if (wasDual && HellsingGunsMod.isDualWielding(player)) {
                offStack = player.getOffHandStack();
                offGun = (HellsingGunItem) offStack.getItem();
                setAmmo(offStack, offGun.gunType, offGun.gunType.maxAmmo);
                clearReloadState(offStack);
            }

            playReloadFinishSound(sw, player);
            sendAmmoHud(player, stack, this, offStack, offGun, wasDual && offGun != null, Formatting.GREEN);
        }
    }

    private static void clearReloadState(ItemStack stack) {
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(NBT_RELOADING, false);
        nbt.putInt(NBT_RELOAD_TICKS, 0);
        nbt.putBoolean(NBT_RELOAD_DUAL, false);
    }

    private static void clearInspectState(ItemStack stack) {
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(NBT_INSPECTING, false);
        nbt.putInt(NBT_INSPECT_TICKS, 0);
        nbt.putBoolean(NBT_INSPECT_DUAL, false);
    }

    // ==================== CUSTOM HELLSING ANIME SOUND EFFECTS ====================

    private static void playGunshotSound(ServerWorld world, ServerPlayerEntity player, boolean isJackal) {
        double x = player.getX(), y = player.getY(), z = player.getZ();
        world.playSound(
            null, x, y, z,
            isJackal ? HellsingGunsMod.SOUND_JACKAL_SHOOT : HellsingGunsMod.SOUND_CASULL_SHOOT,
            SoundCategory.PLAYERS,
            isJackal ? 1.15f : 1.00f,
            0.97f + world.random.nextFloat() * 0.06f
        );
    }

    private static void playShellCasingSound(ServerWorld world, ServerPlayerEntity player, boolean isJackal) {
        double x = player.getX(), y = player.getY(), z = player.getZ();
        world.playSound(
            null, x, y, z,
            isJackal ? HellsingGunsMod.SOUND_SHELL_JACKAL : HellsingGunsMod.SOUND_SHELL_CASULL,
            SoundCategory.PLAYERS,
            isJackal ? 0.55f : 0.48f,
            0.95f + world.random.nextFloat() * 0.10f
        );
    }

    private static void playEmptyClickSound(ServerWorld world, ServerPlayerEntity player) {
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
            HellsingGunsMod.SOUND_EMPTY_CLICK, SoundCategory.PLAYERS, 0.85f, 1.0f);
    }

    private static void playReloadStartSound(ServerWorld world, ServerPlayerEntity player) {
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
            HellsingGunsMod.SOUND_RELOAD_START, SoundCategory.PLAYERS, 0.90f, 1.0f);
    }

    private static void playReloadCrossLockSound(ServerWorld world, ServerPlayerEntity player) {
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
            HellsingGunsMod.SOUND_RELOAD_CROSS_LOCK, SoundCategory.PLAYERS, 1.00f, 1.0f);
    }

    private static void playReloadPulseSound(ServerWorld world, ServerPlayerEntity player) {
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
            HellsingGunsMod.SOUND_RELOAD_PULSE, SoundCategory.PLAYERS, 0.80f, 1.0f);
    }

    private static void playReloadFinishSound(ServerWorld world, ServerPlayerEntity player) {
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
            HellsingGunsMod.SOUND_RELOAD_FINISH, SoundCategory.PLAYERS, 1.00f, 1.0f);
    }

    // ==================== NBT GETTERS / HUD / TOOLTIP ====================

    public static int getAmmo(ItemStack stack, GunType gt) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains(NBT_AMMO)) {
            return gt.maxAmmo;
        }
        return nbt.getInt(NBT_AMMO);
    }

    public static void setAmmo(ItemStack stack, GunType gt, int ammo) {
        stack.getOrCreateNbt().putInt(NBT_AMMO, Math.max(0, Math.min(gt.maxAmmo, ammo)));
    }

    public static boolean isReloading(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(NBT_RELOADING);
    }

    public static boolean isDualReloading(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(NBT_RELOADING) && nbt.getBoolean(NBT_RELOAD_DUAL);
    }

    public static int getReloadTotalTicks(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) {
            return SINGLE_RELOAD_TICKS;
        }
        return Math.max(1, nbt.getInt(NBT_RELOAD_TOTAL));
    }

    public static int getReloadRemainingTicks(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) {
            return 0;
        }
        return Math.max(0, nbt.getInt(NBT_RELOAD_TICKS));
    }

    /** Returns normalized reload progress [0..1], or -1 if not reloading. */
    public static float getReloadProgress(ItemStack stack) {
        return getReloadProgress(stack, 0.0f);
    }

    /** Sub-tick interpolated reload progress [0..1], or -1 if not reloading. */
    public static float getReloadProgress(ItemStack stack, float tickDelta) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(NBT_RELOADING)) {
            return -1.0f;
        }
        int total = Math.max(1, nbt.getInt(NBT_RELOAD_TOTAL));
        int remaining = Math.max(0, nbt.getInt(NBT_RELOAD_TICKS));
        float smoothRemaining = Math.max(0.0f, remaining - tickDelta);
        return MathHelper.clamp((total - smoothRemaining) / (float) total, 0.0f, 1.0f);
    }

    public static boolean isInspecting(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(NBT_INSPECTING);
    }

    public static boolean isDualInspecting(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(NBT_INSPECTING) && nbt.getBoolean(NBT_INSPECT_DUAL);
    }

    public static int getInspectTotalTicks(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) {
            return INSPECT_TICKS;
        }
        return Math.max(1, nbt.getInt(NBT_INSPECT_TOTAL));
    }

    public static int getInspectRemainingTicks(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) {
            return 0;
        }
        return Math.max(0, nbt.getInt(NBT_INSPECT_TICKS));
    }

    /** Sub-tick interpolated inspect progress [0..1], or -1 if not inspecting. */
    public static float getInspectProgress(ItemStack stack, float tickDelta) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(NBT_INSPECTING)) {
            return -1.0f;
        }
        int total = Math.max(1, nbt.getInt(NBT_INSPECT_TOTAL));
        int remaining = Math.max(0, nbt.getInt(NBT_INSPECT_TICKS));
        float smoothRemaining = Math.max(0.0f, remaining - tickDelta);
        return MathHelper.clamp((total - smoothRemaining) / (float) total, 0.0f, 1.0f);
    }

    private static void sendAmmoHud(
        ServerPlayerEntity player,
        ItemStack mainStack, HellsingGunItem mainGun,
        ItemStack offStack, @Nullable HellsingGunItem offGun,
        boolean dual, Formatting color
    ) {
        if (dual && offGun != null && !offStack.isEmpty()) {
            player.sendMessage(Text.translatable(
                "tooltip.hellsing_guns.dual_ammo",
                getAmmo(mainStack, mainGun.gunType), mainGun.gunType.maxAmmo,
                getAmmo(offStack, offGun.gunType), offGun.gunType.maxAmmo
            ).formatted(color), true);
        } else {
            player.sendMessage(Text.translatable(
                "tooltip.hellsing_guns.ammo",
                getAmmo(mainStack, mainGun.gunType), mainGun.gunType.maxAmmo
            ).formatted(color), true);
        }
    }

    private static Vec3d getMuzzleWorldPos(ServerPlayerEntity player, Hand hand) {
        Vec3d look = player.getRotationVec(1.0f).normalize();
        Vec3d right = look.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        if (right.lengthSquared() < 1.0e-6) {
            right = Vec3d.fromPolar(0.0f, player.getYaw() + 90.0f);
        } else {
            right = right.normalize();
        }
        double side = isRightVisualHand(player, hand) ? 0.30 : -0.30;
        return player.getEyePos()
            .add(look.multiply(0.85))
            .add(right.multiply(side))
            .add(0.0, -0.14, 0.0);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.hellsing_guns.ammo", getAmmo(stack, this.gunType), this.gunType.maxAmmo)
            .formatted(Formatting.GOLD));
        tooltip.add(Text.translatable(
            this.gunType.isJackal ? "tooltip.hellsing_guns.jackal_lore" : "tooltip.hellsing_guns.casull_lore"
        ).formatted(Formatting.DARK_RED));
        tooltip.add(Text.translatable("tooltip.hellsing_guns.controls").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("Build v1.0.17").formatted(Formatting.DARK_GRAY));
    }

    // ==================== GECKOLIB 4 CONTROLLERS ====================

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, CONTROLLER_NAME, 1, state -> PlayState.STOP)
            .triggerableAnim("reload", this.animReload)
            .triggerableAnim("reload_right", this.animReloadRight)
            .triggerableAnim("reload_left", this.animReloadLeft)
            .triggerableAnim("inspect", this.animInspect)
            .triggerableAnim("reset", this.animReset));

        controllers.add(new AnimationController<>(this, SHOOT_CONTROLLER_NAME, 0, state -> PlayState.STOP)
            .triggerableAnim("shoot", this.animShootA)
            .triggerableAnim("shoot_b", this.animShootB)
            .triggerableAnim("dual_shoot", this.animDualShootA)
            .triggerableAnim("dual_shoot_b", this.animDualShootB));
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
