package com.hellsing.guns.client;

import com.hellsing.guns.HellsingGunsMod;
import com.hellsing.guns.item.HellsingGunItem;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.GeoModel;

public class HellsingGunGeoModel extends GeoModel<HellsingGunItem> {
    @Override
    public Identifier getModelResource(HellsingGunItem animatable) {
        return new Identifier(HellsingGunsMod.MOD_ID, "geo/" + animatable.getGunType().id + ".geo.json");
    }

    @Override
    public Identifier getTextureResource(HellsingGunItem animatable) {
        return new Identifier(HellsingGunsMod.MOD_ID, "textures/item/" + animatable.getGunType().id + ".png");
    }

    @Override
    public Identifier getAnimationResource(HellsingGunItem animatable) {
        return new Identifier(HellsingGunsMod.MOD_ID, "animations/" + animatable.getGunType().id + ".animation.json");
    }
}
