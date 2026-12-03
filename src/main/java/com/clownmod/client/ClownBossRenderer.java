package com.clownmod.client;

import com.clownmod.ClownMod;
import com.clownmod.entity.ClownBossEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

public class ClownBossRenderer extends MobEntityRenderer<ClownBossEntity, ClownBossModel> {
    private static final Identifier TEXTURE =
            Identifier.of(ClownMod.MOD_ID, "textures/entity/clown_boss.png");

    public ClownBossRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new ClownBossModel(ctx.getPart(ClownBossModel.LAYER)), 1.0f);
    }

    @Override
    public Identifier getTexture(ClownBossEntity entity) {
        return TEXTURE;
    }

    @Override
    protected void scale(ClownBossEntity entity, MatrixStack matrices, float amount) {
        matrices.scale(1.5f, 1.5f, 1.5f);
    }
}
