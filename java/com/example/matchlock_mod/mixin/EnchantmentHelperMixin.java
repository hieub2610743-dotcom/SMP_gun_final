package com.example.matchlock_mod.mixin;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.item.RepeatingFlintlockPistolItem;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.EnchantmentLevelEntry;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {
    @Inject(method = "getPossibleEntries", at = @At("RETURN"))
    private static void matchlock$addGunEnchants(
        int power,
        ItemStack stack,
        boolean treasureAllowed,
        CallbackInfoReturnable<List<EnchantmentLevelEntry>> cir
    ) {
        Enchantment[] allowed;
        if (stack.getItem() instanceof MatchlockMod.MatchlockMusketItem) {
            allowed = new Enchantment[] {
                Enchantments.POWER,
                Enchantments.QUICK_CHARGE,
                Enchantments.PIERCING
            };
        } else if (stack.getItem() instanceof RepeatingFlintlockPistolItem) {
            allowed = new Enchantment[] {
                Enchantments.POWER,
                Enchantments.QUICK_CHARGE
            };
        } else {
            return;
        }
        List<EnchantmentLevelEntry> entries = cir.getReturnValue();
        for (Enchantment enchantment : allowed) {
            if ((enchantment.isTreasure() && !treasureAllowed) || !enchantment.isAvailableForRandomSelection()) {
                continue;
            }
            for (int lvl = enchantment.getMaxLevel(); lvl >= enchantment.getMinLevel(); lvl--) {
                if (power >= enchantment.getMinPower(lvl) && power <= enchantment.getMaxPower(lvl)) {
                    entries.add(new EnchantmentLevelEntry(enchantment, lvl));
                    break;
                }
            }
        }
    }
}
