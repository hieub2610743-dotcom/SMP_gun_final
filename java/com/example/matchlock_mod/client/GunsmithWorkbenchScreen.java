package com.example.matchlock_mod.client;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.screen.GunsmithWorkbenchScreenHandler;
import com.example.matchlock_mod.screen.GunsmithWorkbenchScreenHandler.GunsmithRecipe;
import com.example.matchlock_mod.screen.GunsmithWorkbenchScreenHandler.IngredientSpec;
import com.example.matchlock_mod.screen.GunsmithWorkbenchScreenHandler.MaintenanceAction;
import com.example.matchlock_mod.screen.GunsmithWorkbenchScreenHandler.MaintenancePlan;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.List;

public class GunsmithWorkbenchScreen extends HandledScreen<GunsmithWorkbenchScreenHandler> {
    private static final Identifier TEXTURE =
        new Identifier(MatchlockMod.MOD_ID, "textures/gui/gunsmith_workbench.png");

    private static final int LIST_X = 10;
    private static final int LIST_Y = 21;
    private static final int ROW_W = 92;
    private static final int ROW_H = 24;

    private int selectedIndex = 0;
    private ButtonWidget craftButton;
    private ButtonWidget maintainButton;

    public GunsmithWorkbenchScreen(
        GunsmithWorkbenchScreenHandler handler,
        PlayerInventory inventory,
        Text title
    ) {
        super(handler, inventory, title);
        this.backgroundWidth = 230;
        this.backgroundHeight = 222;
        this.titleX = 10;
        this.titleY = 6;
        this.playerInventoryTitleX = 34;
        this.playerInventoryTitleY = 128;
    }

    @Override
    protected void init() {
        super.init();
        this.craftButton = this.addDrawableChild(
            ButtonWidget.builder(
                Text.translatable("gui.matchlock_mod.craft"),
                btn -> {
                    if (this.client != null && this.client.interactionManager != null) {
                        this.client.interactionManager.clickButton(this.handler.syncId, this.selectedIndex);
                    }
                }
            ).dimensions(this.x + 113, this.y + 100, 48, 18).build()
        );
        this.maintainButton = this.addDrawableChild(
            ButtonWidget.builder(
                Text.translatable("gui.matchlock_mod.maintain"),
                btn -> {
                    if (this.client != null && this.client.interactionManager != null) {
                        this.client.interactionManager.clickButton(
                            this.handler.syncId,
                            GunsmithWorkbenchScreenHandler.MAINTAIN_BUTTON_ID
                        );
                    }
                }
            ).dimensions(this.x + 163, this.y + 100, 56, 18).build()
        );
        updateButtonStates();
    }

    private void updateButtonStates() {
        if (this.client == null || this.client.player == null) {
            return;
        }
        if (this.craftButton != null) {
            GunsmithRecipe recipe = GunsmithWorkbenchScreenHandler.getRecipes().get(this.selectedIndex);
            this.craftButton.active = GunsmithWorkbenchScreenHandler.canCraft(this.client.player, recipe);
        }
        if (this.maintainButton != null) {
            MaintenancePlan plan = GunsmithWorkbenchScreenHandler.findMaintenancePlan(this.client.player);
            this.maintainButton.active = plan.isReady();
        }
    }

    @Override
    protected void handledScreenTick() {
        super.handledScreenTick();
        updateButtonStates();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            List<GunsmithRecipe> recipes = GunsmithWorkbenchScreenHandler.getRecipes();
            for (int i = 0; i < recipes.size(); i++) {
                int rx = this.x + LIST_X;
                int ry = this.y + LIST_Y + i * (ROW_H + 1);
                if (mouseX >= rx && mouseX < rx + ROW_W && mouseY >= ry && mouseY < ry + ROW_H) {
                    this.selectedIndex = i;
                    updateButtonStates();
                    if (this.client != null) {
                        this.client.getSoundManager().play(
                            PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0f)
                        );
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        context.drawTexture(TEXTURE, this.x, this.y, 0, 0, this.backgroundWidth, this.backgroundHeight);

        PlayerEntity player = this.client != null ? this.client.player : null;
        List<GunsmithRecipe> recipes = GunsmithWorkbenchScreenHandler.getRecipes();

        // Left pane: blueprint list
        for (int i = 0; i < recipes.size(); i++) {
            GunsmithRecipe recipe = recipes.get(i);
            int rx = this.x + LIST_X;
            int ry = this.y + LIST_Y + i * (ROW_H + 1);
            boolean selected = (i == this.selectedIndex);
            boolean hovered = mouseX >= rx && mouseX < rx + ROW_W && mouseY >= ry && mouseY < ry + ROW_H;
            boolean craftable = player != null && GunsmithWorkbenchScreenHandler.canCraft(player, recipe);

            int bg = selected ? 0xFF6B533E : (hovered ? 0xFF544132 : 0xFF3A2C22);
            context.fill(rx, ry, rx + ROW_W, ry + ROW_H, bg);
            int border = selected ? 0xFFD4AF5A : 0xFF241B15;
            context.drawBorder(rx, ry, ROW_W, ROW_H, border);

            // Craftable indicator bar on left edge
            context.fill(rx + 1, ry + 1, rx + 3, ry + ROW_H - 1, craftable ? 0xFF55CC55 : 0xFF884444);

            ItemStack preview = recipe.createResult();
            context.drawItem(preview, rx + 5, ry + 4);
            if (recipe.outputCount() > 1) {
                context.drawItemInSlot(this.textRenderer, preview, rx + 5, ry + 4);
            }

            String label = Text.translatable(recipe.nameKey()).getString();
            String trimmed = this.textRenderer.trimToWidth(label, ROW_W - 26);
            context.drawTextWithShadow(
                this.textRenderer,
                trimmed,
                rx + 24,
                ry + 8,
                selected ? 0xFFF8E8C8 : 0xFFD8C8B8
            );
        }

        // Right pane: selected recipe details & ingredient checklist
        GunsmithRecipe selected = recipes.get(this.selectedIndex);
        int dx = this.x + 114;
        int dy = this.y + 22;

        ItemStack outStack = selected.createResult();
        context.drawItem(outStack, dx, dy);
        if (selected.outputCount() > 1) {
            context.drawItemInSlot(this.textRenderer, outStack, dx, dy);
        }

        String titleStr = this.textRenderer.trimToWidth(
            Text.translatable(selected.nameKey()).getString(),
            86
        );
        context.drawTextWithShadow(this.textRenderer, titleStr, dx + 20, dy + 1, 0xFFF8DF98);

        String statsStr = this.textRenderer.trimToWidth(
            Text.translatable(selected.statsKey()).getString(),
            86
        );
        context.drawTextWithShadow(this.textRenderer, statsStr, dx + 20, dy + 11, 0xFFB8A898);

        // Divider
        context.fill(dx, dy + 22, dx + 104, dy + 23, 0xFF2B2018);

        // Ingredients
        int rowY = dy + 26;
        boolean creative = player != null && player.getAbilities().creativeMode;
        for (IngredientSpec spec : selected.ingredients()) {
            ItemStack icon = new ItemStack(spec.displayItem());
            context.getMatrices().push();
            context.getMatrices().translate(dx, rowY - 1, 0.0f);
            context.getMatrices().scale(0.75f, 0.75f, 1.0f);
            context.drawItem(icon, 0, 0);
            context.getMatrices().pop();

            int owned = player != null
                ? GunsmithWorkbenchScreenHandler.countIngredient(player.getInventory(), spec)
                : 0;
            boolean ok = creative || owned >= spec.count();

            String countText = creative ? ("x" + spec.count()) : (owned + "/" + spec.count());
            int countW = this.textRenderer.getWidth(countText);
            int maxNameW = Math.max(24, 104 - 15 - countW - 4);

            String rawName = spec.labelKey() != null
                ? Text.translatable(spec.labelKey()).getString()
                : icon.getName().getString();
            String itemName = this.textRenderer.trimToWidth(rawName, maxNameW);
            context.drawTextWithShadow(this.textRenderer, itemName, dx + 15, rowY + 1, 0xFFE6DCCE);

            context.drawTextWithShadow(
                this.textRenderer,
                countText,
                dx + 104 - countW,
                rowY + 1,
                ok ? 0xFF66EE66 : 0xFFFF6666
            );
            rowY += 13;
        }
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        context.drawTextWithShadow(this.textRenderer, this.title, this.titleX, this.titleY, 0xFFF5E6CC);
        context.drawText(
            this.textRenderer,
            this.playerInventoryTitle,
            this.playerInventoryTitleX,
            this.playerInventoryTitleY,
            0xFFD8C8B8,
            false
        );
    }

    private Text buildMaintainTooltip(PlayerEntity player) {
        MaintenancePlan plan = GunsmithWorkbenchScreenHandler.findMaintenancePlan(player);
        if (plan.action() == MaintenanceAction.NONE) {
            return Text.translatable("gui.matchlock_mod.maintain.none");
        }
        return switch (plan.action()) {
            case REPAIR_MUSKET -> Text.translatable(
                plan.affordable()
                    ? "gui.matchlock_mod.maintain.repair_ready"
                    : "gui.matchlock_mod.maintain.repair_missing",
                plan.currentValue(),
                plan.maxValue(),
                plan.repairGain()
            );
            case REPAIR_PISTOL -> Text.translatable(
                plan.affordable()
                    ? "gui.matchlock_mod.maintain.repair_pistol_ready"
                    : "gui.matchlock_mod.maintain.repair_pistol_missing",
                plan.currentValue(),
                plan.maxValue(),
                plan.repairGain()
            );
            case RELOAD_PISTOL -> Text.translatable(
                plan.affordable()
                    ? "gui.matchlock_mod.maintain.reload_pistol_ready"
                    : "gui.matchlock_mod.maintain.reload_missing",
                plan.currentValue(),
                plan.maxValue(),
                plan.costCount()
            );
            case RELOAD_MUSKET -> Text.translatable(
                plan.affordable()
                    ? "gui.matchlock_mod.maintain.reload_musket_ready"
                    : "gui.matchlock_mod.maintain.reload_missing",
                0,
                1,
                1
            );
            default -> Text.translatable("gui.matchlock_mod.maintain.none");
        };
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
        this.drawMouseoverTooltip(context, mouseX, mouseY);
        if (this.maintainButton != null
            && this.maintainButton.isHovered()
            && this.client != null
            && this.client.player != null) {
            context.drawTooltip(this.textRenderer, buildMaintainTooltip(this.client.player), mouseX, mouseY);
        }
    }
}
