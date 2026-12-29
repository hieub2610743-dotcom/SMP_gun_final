package com.example.matchlock_mod.util;

import com.example.matchlock_mod.MatchlockMod;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public final class GunDamageHelper {
    public record HitOutcome(boolean blocked, boolean damaged) {}

    private GunDamageHelper() {
    }

    public static boolean isGunProjectile(@Nullable Entity entity) {
        return entity instanceof MatchlockMod.CopperAmmoEntity;
    }

    public static DamageSource createRangedSource(
        World world,
        PersistentProjectileEntity projectile,
        @Nullable Entity owner
    ) {
        return world.getDamageSources().arrow(projectile, owner);
    }

    public static HitOutcome applyGunHit(
        PersistentProjectileEntity projectile,
        @Nullable Entity owner,
        Entity target,
        float damage,
        boolean resetIFrames
    ) {
        DamageSource source = createRangedSource(projectile.getWorld(), projectile, owner);
        boolean blocked = target instanceof LivingEntity living && living.blockedByShield(source);
        PlayerEntity blockingPlayer = (blocked && target instanceof PlayerEntity p) ? p : null;

        if (resetIFrames) {
            target.timeUntilRegen = 0;
        }

        boolean shouldApplyLowShieldDmg = blockingPlayer != null
            && damage > 0.0f
            && damage < 3.0f
            && !blockingPlayer.isInvulnerableTo(source)
            && blockingPlayer.isAlive();

        boolean damaged = target.damage(source, damage);

        if (shouldApplyLowShieldDmg) {
            damageShieldLowHit(blockingPlayer, damage);
        }

        return new HitOutcome(blocked, damaged && !blocked);
    }

    private static void damageShieldLowHit(PlayerEntity player, float amount) {
        ItemStack shield = player.getActiveItem();
        if (!shield.isOf(Items.SHIELD)) {
            return;
        }
        int durabilityLoss = 1 + MathHelper.floor(amount);
        Hand activeHand = player.getActiveHand();
        shield.damage(durabilityLoss, player, p -> p.sendToolBreakStatus(activeHand));
        if (shield.isEmpty()) {
            player.equipStack(
                activeHand == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND,
                ItemStack.EMPTY
            );
            player.clearActiveItem();
            player.playSound(
                SoundEvents.ITEM_SHIELD_BREAK,
                0.8f,
                0.8f + player.getWorld().random.nextFloat() * 0.4f
            );
        }
    }
}
