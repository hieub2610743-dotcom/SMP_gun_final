package com.example.matchlock_mod.client;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.item.RepeatingFlintlockPistolItem;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.GeoModel;

public class RepeatingFlintlockPistolModel extends GeoModel<RepeatingFlintlockPistolItem> {
    private static final Identifier MODEL =
        new Identifier(MatchlockMod.MOD_ID, "geo/repeating_flintlock_pistol.geo.json");
    private static final Identifier TEXTURE =
        new Identifier(MatchlockMod.MOD_ID, "textures/item/repeating_flintlock_pistol.png");
    private static final Identifier ANIMATIONS =
        new Identifier(MatchlockMod.MOD_ID, "animations/repeating_flintlock_pistol.animation.json");

    @Override
    public Identifier getModelResource(RepeatingFlintlockPistolItem animatable) {
        return MODEL;
    }

    @Override
    public Identifier getTextureResource(RepeatingFlintlockPistolItem animatable) {
        return TEXTURE;
    }

    @Override
    public Identifier getAnimationResource(RepeatingFlintlockPistolItem animatable) {
        return ANIMATIONS;
    }
}
