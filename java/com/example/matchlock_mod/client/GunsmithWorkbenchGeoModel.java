package com.example.matchlock_mod.client;

import com.example.matchlock_mod.MatchlockMod;
import com.example.matchlock_mod.block.entity.GunsmithWorkbenchBlockEntity;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.GeoModel;

public class GunsmithWorkbenchGeoModel extends GeoModel<GunsmithWorkbenchBlockEntity> {
    private static final Identifier MODEL =
        new Identifier(MatchlockMod.MOD_ID, "geo/gunsmith_workbench.geo.json");
    private static final Identifier TEXTURE =
        new Identifier(MatchlockMod.MOD_ID, "textures/block/gunsmith_workbench.png");
    private static final Identifier ANIMATIONS =
        new Identifier(MatchlockMod.MOD_ID, "animations/gunsmith_workbench.animation.json");

    @Override
    public Identifier getModelResource(GunsmithWorkbenchBlockEntity animatable) {
        return MODEL;
    }

    @Override
    public Identifier getTextureResource(GunsmithWorkbenchBlockEntity animatable) {
        return TEXTURE;
    }

    @Override
    public Identifier getAnimationResource(GunsmithWorkbenchBlockEntity animatable) {
        return ANIMATIONS;
    }
}
