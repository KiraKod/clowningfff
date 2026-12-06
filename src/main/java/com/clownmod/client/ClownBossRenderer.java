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
        float sink = 0f, shake = 0f;
        int act = e.getAction();
        int rs = e.getRageState();
        float a = e.actionAge + tickDelta;
        if (rs == 1) {
            float p = Math.min(a / (float) ClownBossEntity.TRANSFORM_TIME, 1f);
            float pulse = (float) Math.sin((e.age + tickDelta) * 3.5f) * 0.02f * p;
            sxz += 0.12f * p + pulse;
            sy += 0.08f * p;
        } else if (rs == 2) {
            sxz += 0.12f;
            sy += 0.12f;
            if (act == ClownBossEntity.ACT_SCREAM) { sy += 0.05f; sxz += 0.03f; }
        } else if (act == ClownBossEntity.ACT_SPAWN) {
            if (a < 50f) {                                   // il remonte lentement de sous terre en tremblant
                float p = a / 50f;
                float q = p * p * (3f - 2f * p);
                sink = 3.9f * (1f - q);
                shake = (float) Math.sin((e.age + tickDelta) * 1.9f) * 0.04f * (1f - q);
            } else if (a < 66f) {                            // bond de diable à ressort : étirement puis écrasement
                float q = (a - 50f) / 16f;
                float s = (float) Math.sin(Math.PI * q);
                sink = -0.9f * s;
                sy += 0.3f * s - (q > 0.75f ? 0.14f * (q - 0.75f) / 0.25f * (1f - Math.max(0f, q - 0.9f) * 10f) : 0f);
                sxz -= 0.10f * s;
            }
        } else if (act == ClownBossEntity.ACT_WINDUP) {
            float p = Math.min(a / 12f, 1f);
            sy -= 0.12f * p; sxz += 0.08f * p;
        } else if (act == ClownBossEntity.ACT_SLAM) {
            float p = Math.min(a / 10f, 1f);
            sy -= 0.14f * (1f - p); sxz += 0.10f * (1f - p);
        } else if (!e.isOnGround() && e.getVelocity().y > 0.1) {
            sy += 0.08f; sxz -= 0.04f;
        }
        if (sink != 0f || shake != 0f) matrices.translate(shake, sink, 0.0f);
        matrices.scale(1.5f * sxz, 1.5f * sy, 1.5f * sxz);
    }
}
