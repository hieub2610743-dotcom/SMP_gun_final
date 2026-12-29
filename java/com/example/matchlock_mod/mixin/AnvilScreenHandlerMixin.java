package com.example.matchlock_mod.mixin;

import com.example.matchlock_mod.MatchlockMod;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.ForgingScreenHandler;
import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.ScreenHandlerType;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilScreenHandler.class)
public abstract class AnvilScreenHandlerMixin extends ForgingScreenHandler {
    @Shadow
    private int repairItemUsage;

    @Shadow
    @Final
    private Property levelCost;

    public AnvilScreenHandlerMixin(
        @Nullable ScreenHandlerType<?> type,
        int syncId,
        PlayerInventory playerInventory,
        ScreenHandlerContext context
    ) {
        super(type, syncId, playerInventory, context);
    }

    @Inject(method = "updateResult", at = @At("RETURN"))
    private void matchlockMod$ironRepairsHalfDurability(CallbackInfo ci) {
        if (this.repairItemUsage <= 0) {
            return;
        }
        ItemStack left = this.input.getStack(0);
        ItemStack right = this.input.getStack(1);
        ItemStack result = this.output.getStack(0);
        if (result.isEmpty() || left.isEmpty() || right.isEmpty()) {
            return;
        }
        if (!MatchlockMod.isFirearm(left) || !left.isDamaged() || !right.isOf(Items.IRON_INGOT)) {
            return;
        }
        if (!result.isOf(left.getItem())) {
            return;
        }

        int oldUsed = this.repairItemUsage;
        int repairPerIngot = MatchlockMod.getIronRepairAmount(left.getMaxDamage());
        int damage = left.getDamage();
        int used = 0;
        while (damage > 0 && used < right.getCount()) {
            damage = Math.max(0, damage - repairPerIngot);
            used++;
        }
        if (used <= 0) {
            return;
        }
        if (used != oldUsed || damage != result.getDamage()) {
            result.setDamage(damage);
            int newCost = Math.max(1, this.levelCost.get() - oldUsed + used);
            this.repairItemUsage = used;
            this.levelCost.set(newCost);
            this.output.setStack(0, result);
            this.sendContentUpdates();
        }
    }
}
