package com.example.matchlock_mod.mixin;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.item.RepeatingFlintlockPistolItem;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Enchantment.class)
public abstract class EnchantmentMixin {
    @Inject(method = "isAcceptableItem", at = @At("HEAD"), cancellable = true)
    private void matchlock$allowGunEnchants(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        Enchantment self = (Enchantment) (Object) this;
        if (stack.getItem() instanceof MatchlockMod.MatchlockMusketItem) {
            if (self == Enchantments.POWER
                    || self == Enchantments.QUICK_CHARGE
                    || self == Enchantments.PIERCING) {
                cir.setReturnValue(true);
            }
        } else if (stack.getItem() instanceof RepeatingFlintlockPistolItem) {
            if (self == Enchantments.POWER || self == Enchantments.QUICK_CHARGE) {
                cir.setReturnValue(true);
            }
        }
    }
}
