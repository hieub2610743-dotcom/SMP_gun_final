package com.example.matchlock_mod.client;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.config.MatchlockModConfig;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class MatchlockConfigScreen extends Screen {
    private final Screen parent;
    private MatchlockModConfig draft;
    private int currentTab = 0; // 0: Ballistics, 1: Reload & Hand, 2: Aim & Inspect, 3: Arms & Scale
    private final List<LabelItem> labels = new ArrayList<>();
    private final List<Runnable> pendingParsers = new ArrayList<>();

    private record LabelItem(Text text, int x, int y) {}

    public MatchlockConfigScreen(Screen parent) {
        super(Text.translatable("config.matchlock_mod.title"));
        this.parent = parent;
        this.draft = MatchlockModConfig.get().copy();
    }

    @Override
    protected void init() {
        this.labels.clear();
        this.pendingParsers.clear();

        int cx = this.width / 2;

        // 4 compact tabs (388 px total width, fits 854x480 at GUI scale 2)
        String[] tabKeys = {
            "config.matchlock_mod.tab.ballistics",
            "config.matchlock_mod.tab.reload_hand",
            "config.matchlock_mod.tab.aim_inspect",
            "config.matchlock_mod.tab.arms_scale"
        };
        int tabW = 94;
        int tabGap = 4;
        int startTabX = cx - (tabW * 4 + tabGap * 3) / 2;
        for (int i = 0; i < 4; i++) {
            final int tabIdx = i;
            Text title = (currentTab == i)
                ? Text.translatable("config.matchlock_mod.tab.active", Text.translatable(tabKeys[i]))
                : Text.translatable(tabKeys[i]);
            this.addDrawableChild(ButtonWidget.builder(title, b -> switchTab(tabIdx))
                .dimensions(startTabX + i * (tabW + tabGap), 24, tabW, 18).build());
        }

        int y = 49;
        int stepY = 19;

        if (currentTab == 0) {
            addFloatRow("config.matchlock_mod.bullet_speed", y, 0.5f,
                () -> draft.bulletSpeed, v -> draft.bulletSpeed = v); y += stepY;
            addFloatRow("config.matchlock_mod.bullet_damage", y, 1.0f,
                () -> draft.bulletDamage, v -> draft.bulletDamage = v); y += stepY;
            addIntRow("config.matchlock_mod.bullet_max_age_ticks", y, 5,
                () -> draft.bulletMaxAgeTicks, v -> draft.bulletMaxAgeTicks = v); y += stepY;
            addFloatRow("config.matchlock_mod.aim_spread", y, 0.05f,
                () -> draft.aimSpread, v -> draft.aimSpread = v); y += stepY;
            addFloatRow("config.matchlock_mod.hip_spread", y, 0.05f,
                () -> draft.hipSpread, v -> draft.hipSpread = v); y += stepY;
            addFloatRow("config.matchlock_mod.aim_recoil_pitch", y, 0.1f,
                () -> draft.aimRecoilPitch, v -> draft.aimRecoilPitch = v); y += stepY;
            addFloatRow("config.matchlock_mod.hip_recoil_pitch", y, 0.1f,
                () -> draft.hipRecoilPitch, v -> draft.hipRecoilPitch = v);
        } else if (currentTab == 1) {
            addBoolRow("config.matchlock_mod.require_empty_offhand", y,
                () -> draft.requireEmptyOffhand, v -> draft.requireEmptyOffhand = v); y += stepY;
            addBoolRow("config.matchlock_mod.disable_offhand_totem", y,
                () -> draft.disableOffhandTotem, v -> draft.disableOffhandTotem = v); y += stepY;
            addBoolRow("config.matchlock_mod.disable_offhand_use", y,
                () -> draft.disableOffhandUse, v -> draft.disableOffhandUse = v); y += stepY;
            addIntRow("config.matchlock_mod.base_reload_ticks", y, 5,
                () -> draft.baseReloadTicks, v -> draft.baseReloadTicks = v); y += stepY;
            addIntRow("config.matchlock_mod.min_reload_ticks", y, 5,
                () -> draft.minReloadTicks, v -> draft.minReloadTicks = v); y += stepY;
            addIntRow("config.matchlock_mod.shot_cooldown_ticks", y, 1,
                () -> draft.shotCooldownTicks, v -> draft.shotCooldownTicks = v); y += stepY;
            addFloatRow("config.matchlock_mod.rain_misfire_chance", y, 0.05f,
                () -> draft.rainMisfireChance, v -> draft.rainMisfireChance = v);
        } else if (currentTab == 2) {
            addFloatRow("config.matchlock_mod.aim_fov_multiplier", y, 0.02f,
                () -> draft.aimFovMultiplier, v -> draft.aimFovMultiplier = v); y += stepY;
            addFloatRow("config.matchlock_mod.ads_offset_x", y, 0.01f,
                () -> draft.adsOffsetX, v -> draft.adsOffsetX = v); y += stepY;
            addFloatRow("config.matchlock_mod.ads_offset_y", y, 0.01f,
                () -> draft.adsOffsetY, v -> draft.adsOffsetY = v); y += stepY;
            addFloatRow("config.matchlock_mod.ads_offset_z", y, 0.01f,
                () -> draft.adsOffsetZ, v -> draft.adsOffsetZ = v); y += stepY;
            addFloatRow("config.matchlock_mod.inspect_offset_x", y, 0.02f,
                () -> draft.inspectOffsetX, v -> draft.inspectOffsetX = v); y += stepY;
            addFloatRow("config.matchlock_mod.inspect_offset_y", y, 0.02f,
                () -> draft.inspectOffsetY, v -> draft.inspectOffsetY = v); y += stepY;
            addFloatRow("config.matchlock_mod.inspect_offset_z", y, 0.02f,
                () -> draft.inspectOffsetZ, v -> draft.inspectOffsetZ = v);
        } else {
            // Compact 2-column, 8-row layout (dX/dY/dZ are relative tweaks around grip points)
            int armY = 48;
            int armStepY = 18;
            addFloatRowCompact(cx - 190, cx - 88, "config.matchlock_mod.gun_scale", armY, 0.04f,
                () -> draft.gunScale, v -> draft.gunScale = v);
            addFloatRowCompact(cx + 8, cx + 106, "config.matchlock_mod.arm_width_scale", armY, 0.02f,
                () -> draft.armWidthScale, v -> draft.armWidthScale = v);
            armY += armStepY;

            addFloatRowCompact(cx - 190, cx - 88, "config.matchlock_mod.arm_length_scale", armY, 0.02f,
                () -> draft.armLengthScale, v -> draft.armLengthScale = v);
            addFloatRowCompact(cx + 8, cx + 106, "config.matchlock_mod.arm_follow_strength", armY, 0.1f,
                () -> draft.armFollowStrength, v -> draft.armFollowStrength = v);
            armY += armStepY;

            addFloatRowCompact(cx - 190, cx - 88, "config.matchlock_mod.left_arm_x", armY, 0.01f,
                () -> draft.leftArmX, v -> draft.leftArmX = v);
            addFloatRowCompact(cx + 8, cx + 106, "config.matchlock_mod.right_arm_x", armY, 0.01f,
                () -> draft.rightArmX, v -> draft.rightArmX = v);
            armY += armStepY;

            addFloatRowCompact(cx - 190, cx - 88, "config.matchlock_mod.left_arm_y", armY, 0.01f,
                () -> draft.leftArmY, v -> draft.leftArmY = v);
            addFloatRowCompact(cx + 8, cx + 106, "config.matchlock_mod.right_arm_y", armY, 0.01f,
                () -> draft.rightArmY, v -> draft.rightArmY = v);
            armY += armStepY;

            addFloatRowCompact(cx - 190, cx - 88, "config.matchlock_mod.left_arm_z", armY, 0.01f,
                () -> draft.leftArmZ, v -> draft.leftArmZ = v);
            addFloatRowCompact(cx + 8, cx + 106, "config.matchlock_mod.right_arm_z", armY, 0.01f,
                () -> draft.rightArmZ, v -> draft.rightArmZ = v);
            armY += armStepY;

            addFloatRowCompact(cx - 190, cx - 88, "config.matchlock_mod.left_arm_rot_x", armY, 2.0f,
                () -> draft.leftArmRotX, v -> draft.leftArmRotX = v);
            addFloatRowCompact(cx + 8, cx + 106, "config.matchlock_mod.right_arm_rot_x", armY, 2.0f,
                () -> draft.rightArmRotX, v -> draft.rightArmRotX = v);
            armY += armStepY;

            addFloatRowCompact(cx - 190, cx - 88, "config.matchlock_mod.left_arm_rot_y", armY, 2.0f,
                () -> draft.leftArmRotY, v -> draft.leftArmRotY = v);
            addFloatRowCompact(cx + 8, cx + 106, "config.matchlock_mod.right_arm_rot_y", armY, 2.0f,
                () -> draft.rightArmRotY, v -> draft.rightArmRotY = v);
            armY += armStepY;

            addIntRow("config.matchlock_mod.misfire_cooldown_ticks", armY, 1,
                () -> draft.misfireCooldownTicks, v -> draft.misfireCooldownTicks = v);
        }

        int btnY = this.height - 25;
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("config.matchlock_mod.button.save"), b -> applyAndSave())
            .dimensions(cx - 190, btnY, 102, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("config.matchlock_mod.button.reload"), b -> {
            MatchlockModConfig.load();
            this.draft = MatchlockModConfig.get().copy();
            this.clearChildren();
            this.init();
        }).dimensions(cx - 82, btnY, 88, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("config.matchlock_mod.button.defaults"), b -> {
            this.draft = new MatchlockModConfig();
            this.clearChildren();
            this.init();
        }).dimensions(cx + 12, btnY, 80, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("config.matchlock_mod.button.close"), b -> {
            if (this.client != null) {
                this.client.setScreen(this.parent);
            }
        }).dimensions(cx + 98, btnY, 92, 18).build());
    }

    private void switchTab(int tab) {
        commitPendingInputs();
        this.currentTab = tab;
        this.clearChildren();
        this.init();
    }

    private void commitPendingInputs() {
        for (Runnable r : pendingParsers) {
            r.run();
        }
        draft.sanitize();
    }

    private void applyAndSave() {
        commitPendingInputs();
        MatchlockModConfig.setAndSave(draft.copy());
        if (this.client != null && this.client.getNetworkHandler() != null) {
            PacketByteBuf buf = draft.writeToPacket(PacketByteBufs.create());
            ClientPlayNetworking.send(MatchlockMod.CONFIG_UPDATE_PACKET_ID, buf);
        }
        if (this.client != null && this.client.player != null) {
            this.client.player.sendMessage(
                Text.translatable("config.matchlock_mod.saved").formatted(Formatting.GREEN),
                true
            );
        }
        this.clearChildren();
        this.init();
    }

    private static Text toggleText(boolean value) {
        return Text.translatable(
            value ? "config.matchlock_mod.toggle.on" : "config.matchlock_mod.toggle.off"
        ).formatted(value ? Formatting.GREEN : Formatting.RED);
    }

    private void addBoolRow(String labelKey, int y, Supplier<Boolean> getter, Consumer<Boolean> setter) {
        int leftX = this.width / 2 - 190;
        int rightX = this.width / 2 + 54;
        this.labels.add(new LabelItem(Text.translatable(labelKey), leftX, y + 4));
        boolean cur = getter.get();
        this.addDrawableChild(ButtonWidget.builder(
            toggleText(cur),
            btn -> {
                boolean next = !getter.get();
                setter.accept(next);
                btn.setMessage(toggleText(next));
            }
        ).dimensions(rightX, y, 136, 16).build());
    }

    private void addFloatRow(String labelKey, int y, float step, Supplier<Float> getter, Consumer<Float> setter) {
        int leftX = this.width / 2 - 190;
        int rightX = this.width / 2 + 54;
        this.labels.add(new LabelItem(Text.translatable(labelKey), leftX, y + 4));
        addFloatControl(rightX, y, 92, step, getter, setter);
    }

    private void addFloatRowCompact(int labelX, int ctrlX, String labelKey, int y, float step,
                                    Supplier<Float> getter, Consumer<Float> setter) {
        this.labels.add(new LabelItem(Text.translatable(labelKey), labelX, y + 4));
        addFloatControl(ctrlX, y, 50, step, getter, setter);
    }

    private void addFloatControl(int rightX, int y, int fieldW, float step,
                                 Supplier<Float> getter, Consumer<Float> setter) {
        TextFieldWidget field = new TextFieldWidget(this.textRenderer, rightX + 20, y, fieldW, 16, Text.empty());
        field.setMaxLength(16);
        field.setText(formatFloat(getter.get()));
        this.addDrawableChild(field);

        this.pendingParsers.add(() -> {
            try {
                setter.accept(Float.parseFloat(field.getText().trim().replace(',', '.')));
            } catch (NumberFormatException ignored) {
            }
        });

        this.addDrawableChild(ButtonWidget.builder(Text.literal("-"), b -> {
            try {
                float val = Float.parseFloat(field.getText().trim().replace(',', '.')) - step;
                setter.accept(val);
                draft.sanitize();
                field.setText(formatFloat(getter.get()));
            } catch (NumberFormatException ignored) {
            }
        }).dimensions(rightX, y, 18, 16).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("+"), b -> {
            try {
                float val = Float.parseFloat(field.getText().trim().replace(',', '.')) + step;
                setter.accept(val);
                draft.sanitize();
                field.setText(formatFloat(getter.get()));
            } catch (NumberFormatException ignored) {
            }
        }).dimensions(rightX + 22 + fieldW, y, 18, 16).build());
    }

    private void addIntRow(String labelKey, int y, int step, Supplier<Integer> getter, Consumer<Integer> setter) {
        int leftX = this.width / 2 - 190;
        int rightX = this.width / 2 + 54;
        this.labels.add(new LabelItem(Text.translatable(labelKey), leftX, y + 4));
        addIntControl(rightX, y, 92, step, getter, setter);
    }

    private void addIntControl(int rightX, int y, int fieldW, int step,
                               Supplier<Integer> getter, Consumer<Integer> setter) {
        TextFieldWidget field = new TextFieldWidget(this.textRenderer, rightX + 20, y, fieldW, 16, Text.empty());
        field.setMaxLength(10);
        field.setText(String.valueOf(getter.get()));
        this.addDrawableChild(field);

        this.pendingParsers.add(() -> {
            try {
                setter.accept(Integer.parseInt(field.getText().trim()));
            } catch (NumberFormatException ignored) {
            }
        });

        this.addDrawableChild(ButtonWidget.builder(Text.literal("-"), b -> {
            try {
                int val = Integer.parseInt(field.getText().trim()) - step;
                setter.accept(val);
                draft.sanitize();
                field.setText(String.valueOf(getter.get()));
            } catch (NumberFormatException ignored) {
            }
        }).dimensions(rightX, y, 18, 16).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("+"), b -> {
            try {
                int val = Integer.parseInt(field.getText().trim()) + step;
                setter.accept(val);
                draft.sanitize();
                field.setText(String.valueOf(getter.get()));
            } catch (NumberFormatException ignored) {
            }
        }).dimensions(rightX + 22 + fieldW, y, 18, 16).build());
    }

    private static String formatFloat(float v) {
        return String.format(Locale.US, "%.5f", v).replaceAll("0+$", "").replaceAll("\\.$", ".0");
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 8, 0xFFFFFF);
        for (LabelItem item : labels) {
            context.drawTextWithShadow(this.textRenderer, item.text(), item.x(), item.y(), 0xE0E0E0);
        }
        context.drawCenteredTextWithShadow(
            this.textRenderer,
            Text.translatable("config.matchlock_mod.footer").formatted(Formatting.GRAY),
            this.width / 2, this.height - 37, 0xAAAAAA
        );
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
