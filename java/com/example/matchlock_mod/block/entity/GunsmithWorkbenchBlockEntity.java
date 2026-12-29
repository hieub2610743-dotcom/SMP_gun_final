package com.example.matchlock_mod.block.entity;

import com.example.matchlock_mod.MatchlockMod;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

public class GunsmithWorkbenchBlockEntity extends BlockEntity implements GeoBlockEntity {
    public static final String CRAFT_CONTROLLER = "craft_controller";
    public static final String CRAFT_ANIM_KEY = "craft";

    private static final RawAnimation IDLE_ANIM =
        RawAnimation.begin().thenLoop("animation.gunsmith_workbench.idle");
    private static final RawAnimation CRAFT_ANIM =
        RawAnimation.begin().thenPlay("animation.gunsmith_workbench.craft");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public GunsmithWorkbenchBlockEntity(BlockPos pos, BlockState state) {
        super(MatchlockMod.GUNSMITH_WORKBENCH_BE, pos, state);
    }

    public void triggerCraftAnimation() {
        this.triggerAnim(CRAFT_CONTROLLER, CRAFT_ANIM_KEY);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle_controller", 0, state -> {
            state.getController().setAnimation(IDLE_ANIM);
            return PlayState.CONTINUE;
        }));
        controllers.add(
            new AnimationController<>(this, CRAFT_CONTROLLER, 0, state -> PlayState.STOP)
                .triggerableAnim(CRAFT_ANIM_KEY, CRAFT_ANIM)
        );
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }
}
