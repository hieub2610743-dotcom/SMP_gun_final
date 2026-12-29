package com.example.matchlock_mod.client;

import com.example.matchlock_mod.block.entity.GunsmithWorkbenchBlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public class GunsmithWorkbenchRenderer extends GeoBlockRenderer<GunsmithWorkbenchBlockEntity> {
    public GunsmithWorkbenchRenderer(BlockEntityRendererFactory.Context context) {
        super(new GunsmithWorkbenchGeoModel());
    }

    @Override
    public boolean rendersOutsideBoundingBox(GunsmithWorkbenchBlockEntity blockEntity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return 96;
    }
}
