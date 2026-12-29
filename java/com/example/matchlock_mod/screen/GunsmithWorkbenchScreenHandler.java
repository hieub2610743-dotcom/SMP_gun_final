package com.example.matchlock_mod.screen;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.block.entity.GunsmithWorkbenchBlockEntity;
import com.example.matchlock_mod.item.RepeatingFlintlockPistolItem;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class GunsmithWorkbenchScreenHandler extends ScreenHandler {
    public static final int MAINTAIN_BUTTON_ID = 100;

    public enum MaintenanceAction {
        NONE,
        REPAIR_MUSKET,
        REPAIR_PISTOL,
        RELOAD_PISTOL,
        RELOAD_MUSKET
    }

    public record MaintenancePlan(
        MaintenanceAction action,
        ItemStack targetStack,
        int costCount,
        int currentValue,
        int maxValue,
        boolean affordable
    ) {
        public static final MaintenancePlan EMPTY =
            new MaintenancePlan(MaintenanceAction.NONE, ItemStack.EMPTY, 0, 0, 0, false);

        public boolean isReady() {
            return this.action != MaintenanceAction.NONE && this.affordable;
        }

        public int repairGain() {
            int missing = Math.max(0, this.maxValue - this.currentValue);
            return Math.min(missing, MatchlockMod.getIronRepairAmount(this.maxValue));
        }
    }

    public record IngredientSpec(
        @Nullable Item item,
        @Nullable TagKey<Item> tag,
        Item displayItem,
        @Nullable String labelKey,
        int count
    ) {
        public static IngredientSpec of(Item item, int count) {
            return new IngredientSpec(item, null, item, null, count);
        }

        public static IngredientSpec ofTag(TagKey<Item> tag, Item displayItem, String labelKey, int count) {
            return new IngredientSpec(null, tag, displayItem, labelKey, count);
        }

        public boolean matches(ItemStack stack) {
            if (stack.isEmpty()) {
                return false;
            }
            if (this.tag != null) {
                return stack.isIn(this.tag);
            }
            return this.item != null && stack.isOf(this.item);
        }
    }

    public record GunsmithRecipe(
        String id,
        String nameKey,
        String statsKey,
        Item outputItem,
        int outputCount,
        List<IngredientSpec> ingredients
    ) {
        public ItemStack createResult() {
            return new ItemStack(outputItem, outputCount);
        }
    }

    private static List<GunsmithRecipe> recipesCache;

    public static List<GunsmithRecipe> getRecipes() {
        if (recipesCache == null) {
            recipesCache = List.of(
                new GunsmithRecipe(
                    "matchlock_musket",
                    "item.matchlock_mod.matchlock_musket",
                    "gui.matchlock_mod.recipe.musket_stats",
                    MatchlockMod.MATCHLOCK_MUSKET,
                    1,
                    List.of(
                        IngredientSpec.of(Items.IRON_INGOT, 20),
                        IngredientSpec.of(Items.COPPER_INGOT, 20),
                        IngredientSpec.ofTag(ItemTags.PLANKS, Items.OAK_PLANKS, "gui.matchlock_mod.ingredient.any_planks", 20),
                        IngredientSpec.of(Items.FLINT_AND_STEEL, 1)
                    )
                ),
                new GunsmithRecipe(
                    "repeating_flintlock_pistol",
                    "item.matchlock_mod.repeating_flintlock_pistol",
                    "gui.matchlock_mod.recipe.pistol_stats",
                    MatchlockMod.REPEATING_FLINTLOCK_PISTOL,
                    1,
                    List.of(
                        IngredientSpec.of(Items.IRON_INGOT, 10),
                        IngredientSpec.of(Items.GOLD_INGOT, 5),
                        IngredientSpec.of(Items.FLINT_AND_STEEL, 1),
                        IngredientSpec.ofTag(ItemTags.PLANKS, Items.OAK_PLANKS, "gui.matchlock_mod.ingredient.any_planks", 5)
                    )
                ),
                new GunsmithRecipe(
                    "copper_ammo_8",
                    "gui.matchlock_mod.recipe.ammo_8",
                    "gui.matchlock_mod.recipe.ammo_stats",
                    MatchlockMod.COPPER_AMMO_ITEM,
                    8,
                    List.of(
                        IngredientSpec.of(Items.COPPER_INGOT, 1),
                        IngredientSpec.of(Items.GUNPOWDER, 1),
                        IngredientSpec.of(Items.PAPER, 1)
                    )
                ),
                new GunsmithRecipe(
                    "copper_ammo_32",
                    "gui.matchlock_mod.recipe.ammo_32",
                    "gui.matchlock_mod.recipe.ammo_bulk_stats",
                    MatchlockMod.COPPER_AMMO_ITEM,
                    32,
                    List.of(
                        IngredientSpec.of(Items.COPPER_INGOT, 4),
                        IngredientSpec.of(Items.GUNPOWDER, 4),
                        IngredientSpec.of(Items.PAPER, 4)
                    )
                )
            );
        }
        return recipesCache;
    }

    private final ScreenHandlerContext context;

    public GunsmithWorkbenchScreenHandler(int syncId, PlayerInventory playerInventory) {
        this(syncId, playerInventory, ScreenHandlerContext.EMPTY);
    }

    public GunsmithWorkbenchScreenHandler(
        int syncId,
        PlayerInventory playerInventory,
        ScreenHandlerContext context
    ) {
        super(MatchlockMod.GUNSMITH_WORKBENCH_SCREEN_HANDLER, syncId);
        this.context = context;

        // 27 main inventory slots (aligned with GUI texture at x=34, y=140)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 34 + col * 18, 140 + row * 18));
            }
        }
        // 9 hotbar slots (y=198)
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 34 + col * 18, 198));
        }
    }

    public static int countIngredient(PlayerInventory inv, IngredientSpec spec) {
        int total = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (spec.matches(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    public static int countItem(PlayerInventory inv, Item item) {
        int total = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isOf(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void consumeItem(PlayerInventory inv, Item item, int amount) {
        int remaining = amount;
        for (int i = 0; i < inv.size() && remaining > 0; i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isOf(item)) {
                int take = Math.min(remaining, stack.getCount());
                stack.decrement(take);
                remaining -= take;
            }
        }
        inv.markDirty();
    }

    public static int countTag(PlayerInventory inv, TagKey<Item> tag) {
        int total = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isIn(tag)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static void consumeTag(PlayerInventory inv, TagKey<Item> tag, int amount) {
        int remaining = amount;
        for (int i = 0; i < inv.size() && remaining > 0; i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isIn(tag)) {
                int take = Math.min(remaining, stack.getCount());
                stack.decrement(take);
                remaining -= take;
            }
        }
        inv.markDirty();
    }

    private static List<ItemStack> getCandidateStacks(PlayerEntity player) {
        List<ItemStack> list = new ArrayList<>();
        ItemStack main = player.getMainHandStack();
        ItemStack off = player.getOffHandStack();
        if (!main.isEmpty()) {
            list.add(main);
        }
        if (!off.isEmpty() && off != main) {
            list.add(off);
        }
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.main.size(); i++) {
            ItemStack s = inv.main.get(i);
            if (!s.isEmpty() && s != main && s != off) {
                list.add(s);
            }
        }
        return list;
    }

    public static MaintenancePlan findMaintenancePlan(PlayerEntity player) {
        boolean creative = player.getAbilities().creativeMode;
        PlayerInventory inv = player.getInventory();
        List<ItemStack> stacks = getCandidateStacks(player);

        // Priority 1: Repair a damaged firearm (1 Iron Ingot -> +50% max durability)
        int ironCount = countItem(inv, Items.IRON_INGOT);
        for (ItemStack stack : stacks) {
            if (!stack.isDamaged()) {
                continue;
            }
            if (stack.isOf(MatchlockMod.MATCHLOCK_MUSKET)
                && !MatchlockMod.MatchlockMusketItem.isReloading(stack)) {
                int cur = stack.getMaxDamage() - stack.getDamage();
                int max = stack.getMaxDamage();
                return new MaintenancePlan(
                    MaintenanceAction.REPAIR_MUSKET,
                    stack,
                    1,
                    cur,
                    max,
                    creative || ironCount >= 1
                );
            }
            if (stack.isOf(MatchlockMod.REPEATING_FLINTLOCK_PISTOL)
                && !RepeatingFlintlockPistolItem.isReloading(stack)) {
                int cur = stack.getMaxDamage() - stack.getDamage();
                int max = stack.getMaxDamage();
                return new MaintenancePlan(
                    MaintenanceAction.REPAIR_PISTOL,
                    stack,
                    1,
                    cur,
                    max,
                    creative || ironCount >= 1
                );
            }
        }

        // Priority 2: Quick-load Repeating Flintlock Pistol
        int ammoCount = countTag(inv, MatchlockMod.MUSKET_AMMO);
        for (ItemStack stack : stacks) {
            if (stack.isOf(MatchlockMod.REPEATING_FLINTLOCK_PISTOL)
                && !RepeatingFlintlockPistolItem.isReloading(stack)) {
                int curAmmo = RepeatingFlintlockPistolItem.getAmmo(stack);
                int missing = RepeatingFlintlockPistolItem.MAX_AMMO - curAmmo;
                if (missing > 0) {
                    int loadAmount = creative ? missing : Math.min(missing, ammoCount);
                    return new MaintenancePlan(
                        MaintenanceAction.RELOAD_PISTOL,
                        stack,
                        loadAmount > 0 ? loadAmount : missing,
                        curAmmo,
                        RepeatingFlintlockPistolItem.MAX_AMMO,
                        creative || ammoCount > 0
                    );
                }
            }
        }

        // Priority 3: Quick-load an unloaded Matchlock Musket
        for (ItemStack stack : stacks) {
            if (stack.isOf(MatchlockMod.MATCHLOCK_MUSKET)
                && !MatchlockMod.MatchlockMusketItem.isLoaded(stack)
                && !MatchlockMod.MatchlockMusketItem.isReloading(stack)) {
                return new MaintenancePlan(
                    MaintenanceAction.RELOAD_MUSKET,
                    stack,
                    1,
                    0,
                    1,
                    creative || ammoCount >= 1
                );
            }
        }

        return MaintenancePlan.EMPTY;
    }

    public static boolean canCraft(PlayerEntity player, GunsmithRecipe recipe) {
        if (player.getAbilities().creativeMode) {
            return true;
        }
        PlayerInventory inv = player.getInventory();
        for (IngredientSpec spec : recipe.ingredients()) {
            if (countIngredient(inv, spec) < spec.count()) {
                return false;
            }
        }
        return true;
    }

    private static void consumeIngredients(PlayerInventory inv, GunsmithRecipe recipe) {
        for (IngredientSpec spec : recipe.ingredients()) {
            int remaining = spec.count();
            for (int i = 0; i < inv.size() && remaining > 0; i++) {
                ItemStack stack = inv.getStack(i);
                if (spec.matches(stack)) {
                    int take = Math.min(remaining, stack.getCount());
                    stack.decrement(take);
                    remaining -= take;
                }
            }
        }
        inv.markDirty();
    }

    private void playWorkbenchFeedback(boolean repair, boolean quickReload) {
        this.context.run((world, pos) -> {
            if (repair) {
                world.playSound(null, pos, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.75f, 1.15f);
            } else if (quickReload) {
                world.playSound(null, pos, SoundEvents.ITEM_CROSSBOW_LOADING_END, SoundCategory.BLOCKS, 0.85f, 1.1f);
            } else {
                world.playSound(null, pos, SoundEvents.BLOCK_SMITHING_TABLE_USE, SoundCategory.BLOCKS, 0.85f, 1.0f);
            }

            BlockEntity be = world.getBlockEntity(pos);
            if (be instanceof GunsmithWorkbenchBlockEntity workbenchBe) {
                workbenchBe.triggerCraftAnimation();
            }

            if (world instanceof ServerWorld serverWorld) {
                double cx = pos.getX() + 0.5;
                double cy = pos.getY() + 1.15;
                double cz = pos.getZ() + 0.5;
                serverWorld.spawnParticles(ParticleTypes.CRIT, cx, cy, cz, 8, 0.45, 0.15, 0.35, 0.08);
                serverWorld.spawnParticles(ParticleTypes.SMOKE, cx, cy, cz, 5, 0.35, 0.10, 0.25, 0.02);
                if (repair) {
                    serverWorld.spawnParticles(ParticleTypes.WAX_ON, cx, cy + 0.1, cz, 8, 0.40, 0.20, 0.30, 0.05);
                }
            }
        });
    }

    @Override
    public boolean onButtonClick(PlayerEntity player, int id) {
        if (id == MAINTAIN_BUTTON_ID) {
            MaintenancePlan plan = findMaintenancePlan(player);
            if (!plan.isReady()) {
                this.context.run((world, pos) ->
                    world.playSound(null, pos, SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.BLOCKS, 0.7f, 1.0f)
                );
                return false;
            }
            boolean creative = player.getAbilities().creativeMode;
            PlayerInventory inv = player.getInventory();
            switch (plan.action()) {
                case REPAIR_MUSKET, REPAIR_PISTOL -> {
                    if (!creative) {
                        consumeItem(inv, Items.IRON_INGOT, plan.costCount());
                    }
                    ItemStack target = plan.targetStack();
                    int repairAmount = MatchlockMod.getIronRepairAmount(target.getMaxDamage());
                    target.setDamage(Math.max(0, target.getDamage() - repairAmount));
                    inv.markDirty();
                    this.sendContentUpdates();
                    player.playerScreenHandler.sendContentUpdates();
                    playWorkbenchFeedback(true, false);
                    return true;
                }
                case RELOAD_PISTOL -> {
                    int load = plan.costCount();
                    if (!creative) {
                        consumeTag(inv, MatchlockMod.MUSKET_AMMO, load);
                    }
                    RepeatingFlintlockPistolItem.setAmmo(plan.targetStack(), plan.currentValue() + load);
                    inv.markDirty();
                    this.sendContentUpdates();
                    player.playerScreenHandler.sendContentUpdates();
                    playWorkbenchFeedback(false, true);
                    return true;
                }
                case RELOAD_MUSKET -> {
                    if (!creative) {
                        consumeTag(inv, MatchlockMod.MUSKET_AMMO, 1);
                    }
                    MatchlockMod.MatchlockMusketItem.setLoaded(plan.targetStack(), true);
                    inv.markDirty();
                    this.sendContentUpdates();
                    player.playerScreenHandler.sendContentUpdates();
                    playWorkbenchFeedback(false, true);
                    return true;
                }
                default -> {
                    return false;
                }
            }
        }

        List<GunsmithRecipe> recipes = getRecipes();
        if (id < 0 || id >= recipes.size()) {
            return false;
        }
        GunsmithRecipe recipe = recipes.get(id);
        if (!canCraft(player, recipe)) {
            this.context.run((world, pos) ->
                world.playSound(null, pos, SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.BLOCKS, 0.7f, 1.0f)
            );
            return false;
        }
        if (!player.getAbilities().creativeMode) {
            consumeIngredients(player.getInventory(), recipe);
        }
        player.getInventory().offerOrDrop(recipe.createResult());
        this.sendContentUpdates();
        player.playerScreenHandler.sendContentUpdates();
        playWorkbenchFeedback(false, false);
        return true;
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slotIndex) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(slotIndex);
        if (slot != null && slot.hasStack()) {
            ItemStack current = slot.getStack();
            result = current.copy();
            if (slotIndex < 27) {
                if (!this.insertItem(current, 27, 36, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.insertItem(current, 0, 27, false)) {
                return ItemStack.EMPTY;
            }
            if (current.isEmpty()) {
                slot.setStack(ItemStack.EMPTY);
            } else {
                slot.markDirty();
            }
        }
        return result;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        return canUse(this.context, player, MatchlockMod.GUNSMITH_WORKBENCH_BLOCK);
    }
}
