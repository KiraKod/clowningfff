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
        this.addFeature(new ClownEyesFeature(this));
    }

    @Override
    public Identifier getTexture(ClownBossEntity entity) {
        return TEXTURE;
    }

    /** Écrasement / étirement pendant le bond, gonflement pendant la transformation, taille accrue en rage. */
    @Override
    protected void scale(ClownBossEntity e, MatrixStack matrices, float tickDelta) {
        float sy = 1.0f, sxz = 1.0f;
        int act = e.getAction();
        int rs = e.getRageState();
        float a = e.actionAge + tickDelta;
        if (rs == 1) {
            float p = Math.min(a / (float) ClownBossEntity.TRANSFORM_TIME, 1f);
            float shake = (float) Math.sin((e.age + tickDelta) * 3.5f) * 0.02f * p;
            sxz += 0.12f * p + shake;
            sy += 0.08f * p;
        } else if (rs == 2) {
            sxz += 0.12f;
            sy += 0.12f;
            if (act == ClownBossEntity.ACT_SCREAM) { sy += 0.05f; sxz += 0.03f; }
        } else if (act == ClownBossEntity.ACT_WINDUP) {
            float p = Math.min(a / 12f, 1f);
            sy -= 0.12f * p; sxz += 0.08f * p;
        } else if (act == ClownBossEntity.ACT_SLAM) {
            float p = Math.min(a / 10f, 1f);
            sy -= 0.14f * (1f - p); sxz += 0.10f * (1f - p);
        } else if (!e.isOnGround() && e.getVelocity().y > 0.1) {
            sy += 0.08f; sxz -= 0.04f;
        }
        matrices.scale(1.5f * sxz, 1.5f * sy, 1.5f * sxz);
    }
}
