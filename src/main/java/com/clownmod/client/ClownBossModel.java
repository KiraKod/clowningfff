package com.clownmod.client;

import com.clownmod.ClownMod;
import com.clownmod.entity.ClownBossEntity;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/**
 * Clown filiforme : torse articulé (penche, respire, se plie), bras interminables à longs doigts,
 * énormes chaussures, collerette et un totem de 4 têtes. Chaque tête a une mâchoire mobile.
 */
public class ClownBossModel extends EntityModel<ClownBossEntity> {
    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(ClownMod.MOD_ID, "clown_boss"), "main");

    private final ModelPart root;
    private final ModelPart torso, headPivot;
    private final ModelPart rightArm, leftArm, rightLeg, leftLeg;
    private final ModelPart[] jaws = new ModelPart[4];

    public ClownBossModel(ModelPart root) {
        this.root = root;
        this.torso = root.getChild("torso");
        this.headPivot = torso.getChild("head_pivot");
        this.rightArm = torso.getChild("right_arm");
        this.leftArm = torso.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
        for (int i = 0; i < 4; i++) {
            jaws[i] = headPivot.getChild("head" + i).getChild("jaw");
        }
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();

        // ---- jambes fines + énormes chaussures
        root.addChild("right_leg", ModelPartBuilder.create()
                        .uv(72, 32).cuboid(-1, 0, -1, 2, 14, 2)
                        .uv(0, 64).cuboid(-2, 11, -6, 4, 3, 8),
                ModelTransform.pivot(-2.5f, 10, 0));
        root.addChild("left_leg", ModelPartBuilder.create()
                        .uv(80, 32).cuboid(-1, 0, -1, 2, 14, 2)
                        .uv(0, 64).cuboid(-2, 11, -6, 4, 3, 8),
                ModelTransform.pivot(2.5f, 10, 0));

        // ---- torse articulé (pivot = hanches)
        ModelPartData torso = root.addChild("torso", ModelPartBuilder.create(), ModelTransform.pivot(0, 10, 0));

        torso.addChild("body", ModelPartBuilder.create()
                        .uv(0, 32).cuboid(-4, -6, -2, 8, 16, 4)
                        .uv(0, 52).cuboid(-6, -9, -4, 12, 3, 8)
                        .uv(24, 64).cuboid(-1, -3, -3, 2, 2, 1)
                        .uv(24, 64).cuboid(-1, 1, -3, 2, 2, 1)
                        .uv(24, 64).cuboid(-1, 5, -3, 2, 2, 1),
                ModelTransform.pivot(0, -10, 0));

        // bras trop longs + gants + 3 longs doigts
        torso.addChild("right_arm", ModelPartBuilder.create()
                        .uv(40, 32).cuboid(-1, -2, -1, 2, 18, 2)
                        .uv(56, 32).cuboid(-2, 15, -2, 4, 4, 4)
                        .uv(88, 32).cuboid(-1.5f, 19, -1.5f, 1, 5, 1)
                        .uv(88, 32).cuboid(0.5f, 19, -1.5f, 1, 5, 1)
                        .uv(88, 32).cuboid(-0.5f, 19, 0.5f, 1, 5, 1),
                ModelTransform.pivot(-5, -16, 0));
        torso.addChild("left_arm", ModelPartBuilder.create()
                        .uv(48, 32).cuboid(-1, -2, -1, 2, 18, 2)
                        .uv(56, 32).cuboid(-2, 15, -2, 4, 4, 4)
                        .uv(88, 32).cuboid(-1.5f, 19, -1.5f, 1, 5, 1)
                        .uv(88, 32).cuboid(0.5f, 19, -1.5f, 1, 5, 1)
                        .uv(88, 32).cuboid(-0.5f, 19, 0.5f, 1, 5, 1),
                ModelTransform.pivot(5, -16, 0));

        // ---- totem de 4 têtes
        ModelPartData pivot = torso.addChild("head_pivot", ModelPartBuilder.create(), ModelTransform.pivot(0, -19, 0));
        for (int i = 0; i < 4; i++) {
            int u = i * 32;
            float dy = -i * 0.02f; // évite le z-fighting entre les dessus des têtes
            ModelPartData head = pivot.addChild("head" + i, ModelPartBuilder.create()
                            .uv(u, 0).cuboid(-4, -8 + dy, -9, 8, 8, 8)                 // crâne
                            .uv(u, 16).cuboid(-4.5f, -6, -10, 9, 4, 1)                 // masque
                            .uv(u + 20, 16).cuboid(-1, -4.5f, -12, 2, 2, 2)            // gros nez
                            .uv(u + 12, 22).cuboid(-3, -2.5f, -10, 6, 1, 1)            // dents du haut
                            .uv(u, 22).cuboid(-6, -13, -7, 2, 5, 3)                    // pic gauche
                            .uv(u, 22).cuboid(4, -13, -7, 2, 5, 3),                    // pic droit
                    ModelTransform.rotation(0, i * MathHelper.HALF_PI, 0));
            // mâchoire mobile (charnière à l'intérieur du crâne)
            head.addChild("jaw", ModelPartBuilder.create()
                            .uv(u + 10, 24).cuboid(-3.5f, 0, -3.5f, 7, 2, 4),
                    ModelTransform.pivot(0, -1.5f, -6));
        }
        return TexturedModelData.of(data, 128, 128);
    }

    private static float clamp01(float v) { return MathHelper.clamp(v, 0f, 1f); }

    @Override
    public void setAngles(ClownBossEntity e, float limbAngle, float limbDistance,
                          float t, float headYaw, float headPitch) {
        float td = t - e.age;
        float angle = MathHelper.lerp(td, e.prevHeadAngle, e.headAngle);
        int emo = e.getEmotion();
        int act = e.getAction();
        float a = e.actionAge + td;
        boolean turning = e.isHeadTurning();
        boolean airborne = !e.isOnGround();

        // ================= TORSE : posture par émotion + respiration =================
        float lean = switch (emo) {
            case 0 -> -0.08f;
            case 1 -> 0.22f;
            case 2 -> 0.38f;
            default -> 0.10f + MathHelper.sin(t * 0.7f) * 0.06f;
        };
        torso.pitch = lean + MathHelper.sin(t * 0.08f) * 0.03f;
        torso.roll = MathHelper.sin(t * 0.05f) * 0.03f;
        torso.yaw = 0f;
        torso.pivotY = 10f;

        // ================= BRAS : pose par émotion =================
        float sway = MathHelper.sin(t * 0.07f) * 0.06f;
        float rp, lp, rr, lr;
        switch (emo) {
            case 0 -> { // joie : bras qui s'agitent
                rp = -1.2f + MathHelper.sin(t * 0.3f) * 0.7f;
                lp = -1.2f + MathHelper.sin(t * 0.3f + 3.14f) * 0.7f;
                rr = 0.5f; lr = -0.5f;
            }
            case 1 -> { // colère : bras tendus
                rp = -1.45f + sway; lp = -1.45f - sway; rr = 0.12f; lr = -0.12f;
            }
            case 2 -> { // tristesse : bras ballants
                rp = 0.25f + sway; lp = 0.25f - sway; rr = 0.05f; lr = -0.05f;
            }
            default -> { // folie : tressautements
                rp = -0.6f + MathHelper.sin(t * 1.7f) * 0.5f;
                lp = -0.6f + MathHelper.cos(t * 2.1f) * 0.5f;
                rr = 0.3f + MathHelper.sin(t * 2.7f) * 0.3f;
                lr = -0.3f - MathHelper.cos(t * 2.3f) * 0.3f;
            }
        }
        float swing = MathHelper.cos(limbAngle * 0.6662f) * 1.1f * limbDistance;
        rp += -swing * 0.5f;
        lp += swing * 0.5f;
        float legSpread = 0f;

        // ================= ACTIONS (priorité sur la pose de base) =================
        if (turning) {
            rp = lp = -2.7f; rr = 0.35f; lr = -0.35f;
            torso.pitch = -0.15f;
        } else if (act == ClownBossEntity.ACT_WINDUP) {          // accroupi avant le bond
            float p = clamp01(a / 12f);
            torso.pitch += 0.7f * p;
            torso.pivotY = 10f + 3.5f * p;
            rp = lp = 0.9f * p; rr = 0.2f; lr = -0.2f;
        } else if (act == ClownBossEntity.ACT_SLAM) {            // réception : écrasement
            float p = clamp01(a / 10f);
            torso.pitch += 0.9f * (1f - p);
            torso.pivotY = 10f + 3f * (1f - p);
            rp = lp = MathHelper.lerp(p, 0.6f, 0.0f);
        } else if (act == ClownBossEntity.ACT_CAST) {            // lancer : recul puis détente
            float p = clamp01(a / 12f);
            if (p < 0.6f) {
                float q = p / 0.6f;
                rp = lp = -2.6f * q; torso.pitch -= 0.3f * q;
            } else {
                rp = lp = -1.4f; torso.pitch += 0.25f;
            }
        } else if (act == ClownBossEntity.ACT_CRY) {             // pleurs : mains au visage, secousses
            rp = lp = -2.4f; rr = 0.1f; lr = -0.1f;
            torso.pitch += 0.35f;
            torso.roll = MathHelper.sin(t * 2.2f) * 0.07f;
        } else if (act == ClownBossEntity.ACT_TELE) {            // folie : convulsions
            torso.roll = MathHelper.sin(a * 2.5f) * 0.25f;
            rp = -1.0f + MathHelper.sin(a * 3f) * 1.0f;
            lp = -1.0f + MathHelper.cos(a * 3f) * 1.0f;
        } else if (airborne) {                                    // en l'air après le bond
            rp = lp = -2.5f; rr = 0.6f; lr = -0.6f;
            legSpread = 0.5f;
            torso.pitch -= 0.15f;
        }

        rightArm.pitch = rp; leftArm.pitch = lp;
        rightArm.roll = rr;  leftArm.roll = lr;
        rightArm.yaw = 0f;   leftArm.yaw = 0f;
        rightLeg.pitch = swing + legSpread;
        leftLeg.pitch = -swing - legSpread;

        // ================= TÊTES : rotation + inclinaison + oscillation d'arrêt =================
        headPivot.yaw = -angle * MathHelper.RADIANS_PER_DEGREE;
        float roll = MathHelper.sin(t * 0.05f) * 0.07f;
        if (emo == 2) roll += 0.18f;
        if ((t % 47f) < 1.5f) roll += 0.14f;
        if (emo == 3) roll += MathHelper.sin(t * 1.3f) * 0.05f;
        float settle = e.settleAge + td;
        if (settle < 45f) {
            roll += MathHelper.sin(settle * 1.1f) * 0.16f * (float) Math.exp(-settle * 0.12f);
        }
        headPivot.roll = roll;
        headPivot.pitch = 0f;

        // ================= MÂCHOIRES =================
        float open = switch (emo) {
            case 0 -> 0.30f + 0.30f * Math.abs(MathHelper.sin(t * 0.8f));     // fou rire
            case 1 -> 0.28f;
            case 2 -> 0.12f + 0.05f * MathHelper.sin(t * 0.1f);
            default -> 0.45f * Math.abs(MathHelper.sin(t * 2.2f));            // claquement de dents
        };
        if (act == ClownBossEntity.ACT_SLAM || act == ClownBossEntity.ACT_CAST || act == ClownBossEntity.ACT_CRY) {
            open = 0.85f;                                                      // hurlement
        } else if (act == ClownBossEntity.ACT_WINDUP || act == ClownBossEntity.ACT_TELE) {
            open = 0.6f;
        }
        for (int i = 0; i < 4; i++) {
            jaws[i].pitch = (i == emo) ? open : 0.04f;
        }
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, int color) {
        this.root.render(matrices, vertices, light, overlay, color);
    }
}
