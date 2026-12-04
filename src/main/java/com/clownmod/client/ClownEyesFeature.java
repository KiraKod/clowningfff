package com.clownmod.client;

import com.clownmod.ClownMod;
import com.clownmod.entity.ClownBossEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.feature.EyesFeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.util.Identifier;

/** Yeux qui brillent dans le noir (texture clown_boss_glow.png). */
public class ClownEyesFeature extends EyesFeatureRenderer<ClownBossEntity, ClownBossModel> {
    private static final RenderLayer EYES =
            RenderLayer.getEyes(Identifier.of(ClownMod.MOD_ID, "textures/entity/clown_boss_glow.png"));

    public ClownEyesFeature(FeatureRendererContext<ClownBossEntity, ClownBossModel> context) {
        super(context);
    }

    @Override
    public RenderLayer getEyesTexture() {
        return EYES;
    }
}
