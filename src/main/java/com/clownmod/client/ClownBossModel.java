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
 * Clown filiforme entièrement articulé : coudes, genoux, 4 doigts par main, torse qui se plie,
 * veste en lambeaux, grosses collerettes. Totem de 4 têtes (mâchoires + sourcils mobiles),
 * et, en phase de rage, une unique tête démoniaque + une faux.
 * La table d'UV doit rester synchronisée avec tools/make_texture.py.
 */
public class ClownBossModel extends EntityModel<ClownBossEntity> {
    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(ClownMod.MOD_ID, "clown_boss"), "main");

    private final ModelPart root;
    private final ModelPart torso, headPivot, rageHead, rageJaw, rageBrowL, rageBrowR, scythe;
    private final ModelPart[] arms = new ModelPart[2];   // 0 = droit, 1 = gauche
    private final ModelPart[] fores = new ModelPart[2];
    private final ModelPart[] hands = new ModelPart[2];
    private final ModelPart[][] fingers = new ModelPart[2][4];
    private final ModelPart[] legs = new ModelPart[2];
    private final ModelPart[] shins = new ModelPart[2];
    private final ModelPart[] jaws = new ModelPart[4];
    private final ModelPart[] browsL = new ModelPart[4];
    private final ModelPart[] browsR = new ModelPart[4];

    public ClownBossModel(ModelPart root) {
        this.root = root;
        this.torso = root.getChild("torso");
        this.headPivot = torso.getChild("head_pivot");
        this.rageHead = torso.getChild("rage_head");
        this.rageJaw = rageHead.getChild("jaw");
        this.rageBrowL = rageHead.getChild("brow_l");
        this.rageBrowR = rageHead.getChild("brow_r");

        String[] sides = { "right", "left" };
        for (int s = 0; s < 2; s++) {
            arms[s] = torso.getChild(sides[s] + "_arm");
            fores[s] = arms[s].getChild("forearm");
            hands[s] = fores[s].getChild("hand");
            for (int f = 0; f < 4; f++) fingers[s][f] = hands[s].getChild("f" + f);
            legs[s] = root.getChild(sides[s] + "_leg");
            shins[s] = legs[s].getChild("shin");
        }
        this.scythe = hands[0].getChild("scythe");
        for (int i = 0; i < 4; i++) {
            ModelPart head = headPivot.getChild("head" + i);
            jaws[i] = head.getChild("jaw");
            browsL[i] = head.getChild("brow_l");
            browsR[i] = head.getChild("brow_r");
        }
    }

    // ------------------------------------------------------------------ géométrie
    private static ModelPartData addArm(ModelPartData torso, String name, float px, boolean holdsScythe) {
        ModelPartData arm = torso.addChild(name, ModelPartBuilder.create()
                .uv(0, 92).cuboid(-1, -2, -1, 2, 9, 2), ModelTransform.pivot(px, -16, 0));
        ModelPartData fore = arm.addChild("forearm", ModelPartBuilder.create()
                .uv(16, 92).cuboid(-1, 0, -1, 2, 10, 2), ModelTransform.pivot(0, 7, 0));
        ModelPartData hand = fore.addChild("hand", ModelPartBuilder.create()
                .uv(24, 92).cuboid(-2, 0, -1.5f, 4, 3, 3), ModelTransform.pivot(0, 10, 0));
        for (int f = 0; f < 4; f++) {
            hand.addChild("f" + f, ModelPartBuilder.create()
                    .uv(40, 92).cuboid(-0.5f, 0, -0.5f, 1, 4, 1), ModelTransform.pivot(-1.5f + f, 3, -1));
        }
        if (holdsScythe) {
            hand.addChild("scythe", ModelPartBuilder.create()
                            .uv(100, 92).cuboid(-1, -30, -1, 2, 40, 2)            // manche
                            .uv(110, 92).cuboid(-0.5f, -33, -6, 1, 3, 6)          // lame (arc de cercle)
                            .uv(110, 92).cuboid(-0.5f, -32, -10, 1, 3, 4)
                            .uv(110, 92).cuboid(-0.5f, -30.5f, -13, 1, 3, 3)
                            .uv(110, 92).cuboid(-0.5f, -28.5f, -15, 1, 3, 2)
                            .uv(110, 92).cuboid(-0.5f, -26, -16, 1, 2, 1),
                    ModelTransform.pivot(0, 1.5f, 0));
        }
        return hand;
    }

    private static void addLeg(ModelPartData root, String name, float px) {
        ModelPartData leg = root.addChild(name, ModelPartBuilder.create()
                .uv(48, 92).cuboid(-1, 0, -1, 2, 7, 2), ModelTransform.pivot(px, 10, 0));
        leg.addChild("shin", ModelPartBuilder.create()
                        .uv(64, 92).cuboid(-1, 0, -1, 2, 7, 2)
                        .uv(0, 106).cuboid(-2, 4, -6, 4, 3, 8)                     // énorme chaussure
                        .uv(24, 106).cuboid(-1, 4, -8, 2, 2, 2),                   // pompon d'orteil
                ModelTransform.pivot(0, 7, 0));
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();

        addLeg(root, "right_leg", -2.5f);
        addLeg(root, "left_leg", 2.5f);

        ModelPartData torso = root.addChild("torso", ModelPartBuilder.create(), ModelTransform.pivot(0, 10, 0));

        torso.addChild("body", ModelPartBuilder.create()
                        .uv(0, 60).cuboid(-4, -6, -2, 8, 16, 4)                     // tronc
                        .uv(24, 60).cuboid(-5, -7, -2.5f, 10, 12, 5)                // veste
                        .uv(54, 60).cuboid(-5, 5, -2.5f, 3, 8, 1)                   // pans de veste
                        .uv(54, 60).cuboid(2, 5, -2.5f, 3, 6, 1)
                        .uv(54, 60).cuboid(-1.5f, 5, 1.5f, 3, 9, 1)
                        .uv(54, 60).cuboid(-5.5f, 5, -0.5f, 1, 7, 3)
                        .uv(54, 60).cuboid(4.5f, 5, -0.5f, 1, 5, 3)
                        .uv(0, 80).cuboid(-6, -9, -4, 12, 3, 8)                     // collerette
                        .uv(40, 80).cuboid(-7, -10.5f, -5, 14, 2, 10)               // grosse collerette
                        .uv(88, 80).cuboid(-1, -3, -3, 2, 2, 1)                     // pompons
                        .uv(88, 80).cuboid(-1, 1, -3, 2, 2, 1)
                        .uv(88, 80).cuboid(-1, 5, -3, 2, 2, 1)
                        .uv(94, 80).cuboid(-4.5f, 6, -2.5f, 9, 2, 5),               // ceinture
                ModelTransform.pivot(0, -10, 0));

        addArm(torso, "right_arm", -5, true);
        addArm(torso, "left_arm", 5, false);

        // ---- totem des 4 têtes
        ModelPartData pivot = torso.addChild("head_pivot", ModelPartBuilder.create(), ModelTransform.pivot(0, -19, 0));
        for (int i = 0; i < 4; i++) {
            int u = i * 64;
            float dy = -i * 0.02f; // évite le z-fighting entre les dessus des têtes
            ModelPartData head = pivot.addChild("head" + i, ModelPartBuilder.create()
                            .uv(u, 0).cuboid(-4, -8 + dy, -9, 8, 8, 8)                  // crâne
                            .uv(u + 32, 0).cuboid(-4.5f, -6, -10, 9, 4, 1)              // masque
                            .uv(u + 52, 0).cuboid(-1, -4.5f, -12, 2, 2, 2)              // gros nez
                            .uv(u + 40, 6).cuboid(-3, -2.5f, -10, 6, 1, 1)              // dents du haut
                            .uv(u, 16).cuboid(-5, -12, -6, 2, 4, 2)                     // 4 pics de cheveux
                            .uv(u, 16).cuboid(-3, -14, -4, 2, 6, 2)
                            .uv(u, 16).cuboid(1, -14, -5, 2, 6, 2)
                            .uv(u, 16).cuboid(3, -12, -7, 2, 4, 2)
                            .uv(u + 8, 16).cuboid(-8, -8, -7, 4, 4, 4)                  // touffes latérales
                            .uv(u + 8, 16).cuboid(4, -8, -7, 4, 4, 4),
                    ModelTransform.rotation(0, i * MathHelper.HALF_PI, 0));
            head.addChild("jaw", ModelPartBuilder.create()
                    .uv(u + 32, 10).cuboid(-3.5f, 0, -3.5f, 7, 2, 4), ModelTransform.pivot(0, -1.5f, -6));
            head.addChild("brow_l", ModelPartBuilder.create()
                    .uv(u + 32, 6).cuboid(-3, -0.5f, -0.5f, 3, 1, 1), ModelTransform.pivot(-1, -7, -9.5f));
            head.addChild("brow_r", ModelPartBuilder.create()
                    .uv(u + 32, 6).cuboid(0, -0.5f, -0.5f, 3, 1, 1), ModelTransform.pivot(1, -7, -9.5f));
        }

        // ---- tête de rage (visible seulement en phase finale)
        ModelPartData rage = torso.addChild("rage_head", ModelPartBuilder.create()
                        .uv(0, 24).cuboid(-5, -10, -5, 10, 10, 10)                      // crâne
                        .uv(40, 24).cuboid(-5.5f, -8, -6, 11, 5, 1)                     // masque fissuré
                        .uv(64, 24).cuboid(-1.5f, -5.5f, -9, 3, 3, 3)                   // nez
                        .uv(76, 24).cuboid(-4, -2.5f, -6, 8, 2, 1)                      // dents du haut
                        .uv(30, 44).cuboid(-4.5f, -17, -4, 3, 7, 3)                     // pics de flammes
                        .uv(30, 44).cuboid(-1.5f, -20, -3, 3, 10, 3)
                        .uv(30, 44).cuboid(1.5f, -18, -4, 3, 8, 3)
                        .uv(30, 44).cuboid(-3, -16, 0, 3, 6, 3)
                        .uv(30, 44).cuboid(0, -17, 1, 3, 7, 3)
                        .uv(30, 44).cuboid(-6.5f, -11.5f, -2, 2, 3, 2)                  // corne gauche
                        .uv(30, 44).cuboid(-8, -14, -2, 2, 3, 2)
                        .uv(30, 44).cuboid(-9, -17, -2, 2, 3, 2)
                        .uv(30, 44).cuboid(-9, -20, -2, 1, 3, 2)
                        .uv(30, 44).cuboid(4.5f, -11.5f, -2, 2, 3, 2)                   // corne droite
                        .uv(30, 44).cuboid(6, -14, -2, 2, 3, 2)
                        .uv(30, 44).cuboid(7, -17, -2, 2, 3, 2)
                        .uv(30, 44).cuboid(8, -20, -2, 1, 3, 2),
                ModelTransform.pivot(0, -19, 0));
        rage.addChild("jaw", ModelPartBuilder.create()
                .uv(0, 44).cuboid(-4.5f, 0, -5, 9, 3, 6), ModelTransform.pivot(0, -1, -1));
        rage.addChild("brow_l", ModelPartBuilder.create()
                .uv(42, 44).cuboid(-4, -1, -1, 4, 2, 2), ModelTransform.pivot(-1, -8.5f, -5.5f));
        rage.addChild("brow_r", ModelPartBuilder.create()
                .uv(42, 44).cuboid(0, -1, -1, 4, 2, 2), ModelTransform.pivot(1, -8.5f, -5.5f));

        return TexturedModelData.of(data, 256, 256);
    }

    // ------------------------------------------------------------------ animation
    private static float clamp01(float v) { return MathHelper.clamp(v, 0f, 1f); }
    private static float ease(float p) { p = clamp01(p); return p * p * (3f - 2f * p); }

    @Override
    public void setAngles(ClownBossEntity e, float limbAngle, float limbDistance,
                          float t, float headYaw, float headPitch) {
        float td = t - e.age;
        float angle = MathHelper.lerp(td, e.prevHeadAngle, e.headAngle);
        int emo = e.getEmotion();
        int act = e.getAction();
        float a = e.actionAge + td;
        int rs = e.getRageState();
        boolean rage = rs == 2;
        boolean transforming = rs == 1;
        boolean turning = !rage && !transforming && e.isHeadTurning();
        boolean airborne = !e.isOnGround();
        boolean running = limbDistance > 0.7f;

        headPivot.visible = !rage;
        rageHead.visible = rage;
        scythe.visible = rage;

        // =============== TORSE : posture + respiration ===============
        float lean;
        float breathSpeed = 0.08f, breathAmp = 0.03f;
        if (rage) {
            lean = 0.45f; breathSpeed = 0.25f; breathAmp = 0.05f;
        } else {
            lean = switch (emo) {
                case 0 -> -0.08f;
                case 1 -> 0.22f;
                case 2 -> 0.38f;
                default -> 0.10f + MathHelper.sin(t * 0.7f) * 0.06f;
            };
        }
        torso.pitch = lean + MathHelper.sin(t * breathSpeed) * breathAmp;
        torso.roll = MathHelper.sin(t * 0.05f) * 0.03f;
        torso.yaw = 0f;
        float drop = 0f;          // abaissement des hanches (accroupi)
        float tilt = 0.15f;       // inclinaison de la faux

        // =============== BRAS / DOIGTS : pose de base ===============
        float rp = 0, lp = 0, rr = 0, lr = 0, rfp = -0.25f, lfp = -0.25f, rcurl = 0.4f, lcurl = 0.4f;
        float swing = MathHelper.cos(limbAngle * 0.6662f) * 1.1f * limbDistance;
        float sway = MathHelper.sin(t * 0.07f) * 0.06f;
        if (rage) {
            rp = -0.35f; lp = -0.9f; rr = 0f; lr = -0.15f; rfp = -0.45f; lfp = -0.8f; rcurl = 1.25f; lcurl = 0.6f;
            if (running) { rp = 0.5f; torso.pitch += 0.3f; tilt = 1.1f; }
        } else {
            switch (emo) {
                case 0 -> { // joie : bras qui s'agitent, coudes qui battent
                    rp = -1.2f + MathHelper.sin(t * 0.3f) * 0.7f;
                    lp = -1.2f + MathHelper.sin(t * 0.3f + 3.14f) * 0.7f;
                    rr = 0.5f; lr = -0.5f;
                    rfp = -0.5f + MathHelper.sin(t * 0.3f + 1f) * 0.5f;
                    lfp = -0.5f + MathHelper.sin(t * 0.3f + 4f) * 0.5f;
                    rcurl = lcurl = 0.1f;
                }
                case 1 -> { // colère : bras tendus, mains crispées
                    rp = -1.45f + sway; lp = -1.45f - sway; rr = 0.12f; lr = -0.12f;
                    rfp = lfp = -0.35f; rcurl = lcurl = 1.3f;
                }
                case 2 -> { // tristesse : bras ballants
                    rp = 0.25f + sway; lp = 0.25f - sway; rr = 0.05f; lr = -0.05f;
                    rfp = lfp = -0.1f; rcurl = lcurl = 0.25f;
                }
                default -> { // folie : tressautements
                    rp = -0.6f + MathHelper.sin(t * 1.7f) * 0.5f;
                    lp = -0.6f + MathHelper.cos(t * 2.1f) * 0.5f;
                    rr = 0.3f + MathHelper.sin(t * 2.7f) * 0.3f;
                    lr = -0.3f - MathHelper.cos(t * 2.3f) * 0.3f;
                    rfp = -0.8f + MathHelper.sin(t * 3.1f) * 0.6f;
                    lfp = -0.8f + MathHelper.cos(t * 2.9f) * 0.6f;
                    rcurl = lcurl = 0.9f;
                }
            }
            rp += -swing * 0.5f; lp += swing * 0.5f;
        }
        float legSpread = 0f;
        float headRoll = 0f, headYawJitter = 0f;
        float jawOpenOverride = -1f;

        // =============== ACTIONS ===============
        if (transforming) {                                         // la transformation : spasmes
            float p = clamp01(a / 120f);
            torso.pitch += 0.3f * p;
            torso.roll = MathHelper.sin(t * 3.5f) * 0.05f * (0.3f + p);
            torso.yaw = MathHelper.sin(t * 4.1f) * 0.05f * p;
            rp = lp = -2.5f; rfp = lfp = -2.0f; rr = 0.2f; lr = -0.2f;
            rcurl = lcurl = 1.4f;
            headRoll = MathHelper.sin(t * 5f) * 0.15f * p;
            headYawJitter = MathHelper.sin(t * 7f) * 0.12f * p;
            jawOpenOverride = 0.9f;
        } else if (turning) {                                       // rotation des têtes
            rp = lp = -2.7f; rr = 0.35f; lr = -0.35f; rfp = lfp = -0.2f;
            torso.pitch = -0.15f;
        } else if (act == ClownBossEntity.ACT_WINDUP) {             // accroupi avant le bond
            float p = clamp01(a / 12f);
            torso.pitch += 0.7f * p; drop = 4f * p;
            rp = lp = 0.9f * p; rr = 0.2f; lr = -0.2f; rfp = lfp = -0.8f * p;
        } else if (act == ClownBossEntity.ACT_SLAM) {               // réception
            float p = clamp01(a / 10f);
            torso.pitch += 0.9f * (1f - p); drop = 3.5f * (1f - p);
            rp = lp = MathHelper.lerp(p, 0.6f, 0.0f);
        } else if (act == ClownBossEntity.ACT_CAST) {               // lancer
            float p = clamp01(a / 12f);
            if (p < 0.6f) { float q = p / 0.6f; rp = lp = -2.6f * q; rfp = lfp = -1.2f * q; torso.pitch -= 0.3f * q; }
            else { rp = lp = -1.4f; rfp = lfp = -0.1f; torso.pitch += 0.25f; }
        } else if (act == ClownBossEntity.ACT_CRY) {                // pleurs : mains au visage
            rp = lp = -2.4f; rfp = lfp = -1.6f; rr = 0.1f; lr = -0.1f;
            torso.pitch += 0.35f; torso.roll = MathHelper.sin(t * 2.2f) * 0.07f;
        } else if (act == ClownBossEntity.ACT_TELE) {               // convulsions
            torso.roll = MathHelper.sin(a * 2.5f) * 0.25f;
            rp = -1.0f + MathHelper.sin(a * 3f) * 1.0f; lp = -1.0f + MathHelper.cos(a * 3f) * 1.0f;
        } else if (act == ClownBossEntity.ACT_SWING) {              // faux : balayage horizontal
            float p = a / 18f;
            float yaw;
            if (p < 0.7f) yaw = 0.9f * ease(p / 0.7f);
            else yaw = MathHelper.lerp(ease((p - 0.7f) / 0.2f), 0.9f, -1.0f);
            torso.yaw = yaw; torso.pitch += 0.1f; tilt = 0.1f;
            rp = -0.8f; rfp = -0.8f; lp = -1.3f; lfp = -0.6f; rr = 0f; jawOpenOverride = 0.9f;
        } else if (act == ClownBossEntity.ACT_WAVE) {               // faux : coup de haut en bas
            float p = clamp01(a / 16f);
            tilt = p < 0.55f ? MathHelper.lerp(ease(p / 0.55f), 0.15f, -1.2f)
                             : MathHelper.lerp(ease((p - 0.55f) / 0.25f), -1.2f, 1.4f);
            rp = p < 0.55f ? -2.3f : -0.9f; rfp = -0.5f; rr = 0f;
            torso.pitch += p < 0.55f ? -0.3f : 0.5f; lp = -1.2f; jawOpenOverride = 0.9f;
        } else if (act == ClownBossEntity.ACT_DASH) {               // élan avant la charge
            float p = clamp01(a / 10f);
            drop = 3.5f * p; torso.pitch += 0.6f * p; tilt = 1.0f; rp = 0.7f * p; rr = 0f;
        } else if (act == ClownBossEntity.ACT_SCREAM) {             // hurlement
            rp = -2.6f; lp = -2.6f; rfp = lfp = -0.3f; rr = 0f; lr = -0.3f; tilt = -0.2f;
            torso.pitch = -0.3f; jawOpenOverride = 1.1f; headRoll = MathHelper.sin(t * 6f) * 0.08f;
        } else if (airborne && !rage) {                              // en l'air après le bond
            rp = lp = -2.5f; rr = 0.6f; lr = -0.6f; legSpread = 0.5f; torso.pitch -= 0.15f;
        }

        // =============== application bras / doigts / faux ===============
        arms[0].pitch = rp; arms[1].pitch = lp;
        arms[0].roll = rr;  arms[1].roll = lr;
        arms[0].yaw = 0f;   arms[1].yaw = 0f;
        fores[0].pitch = rfp; fores[1].pitch = lfp;
        for (int s = 0; s < 2; s++) {
            float curl = s == 0 ? rcurl : lcurl;
            for (int f = 0; f < 4; f++) {
                fingers[s][f].pitch = -(curl * (0.8f + 0.1f * f) + MathHelper.sin(t * 0.35f + f * 1.3f + s * 2f) * 0.08f);
            }
        }
        scythe.pitch = -(torso.pitch + arms[0].pitch + fores[0].pitch) + tilt;
        scythe.yaw = 0f;
        scythe.roll = 0f;

        // =============== jambes : hanches, genoux ===============
        float kneeBase = drop > 0 ? drop * 0.38f : 0f;
        for (int s = 0; s < 2; s++) {
            float sw = s == 0 ? swing : -swing;
            legs[s].pivotY = 10f + drop;
            legs[s].pitch = sw + legSpread - kneeBase * 0.7f;
            shins[s].pitch = Math.max(0f, -sw) * 1.1f + kneeBase * 1.6f + (airborne ? 0.5f : 0f);
        }
        torso.pivotY = 10f + drop;

        // =============== têtes ===============
        float roll = MathHelper.sin(t * 0.05f) * 0.07f;
        if ((t % 47f) < 1.5f) roll += 0.14f;                          // tic
        float jaw;
        if (rage) {
            rageHead.pitch = 0.25f + MathHelper.sin(t * 0.3f) * 0.05f + headPitch * MathHelper.RADIANS_PER_DEGREE * 0.5f;
            rageHead.yaw = headYaw * MathHelper.RADIANS_PER_DEGREE * 0.6f;
            rageHead.roll = MathHelper.sin(t * 0.9f) * 0.03f + headRoll;
            float tw = (t % 37f) < 1.2f ? 0.2f : 0f;                   // tic furieux
            rageBrowL.roll = 0.6f + tw; rageBrowR.roll = -0.6f - tw;
            jaw = 0.35f + 0.1f * MathHelper.sin(t * 0.3f);
            if (jawOpenOverride >= 0f) jaw = jawOpenOverride;
            rageJaw.pitch = jaw;
        } else {
            headPivot.yaw = -angle * MathHelper.RADIANS_PER_DEGREE + headYawJitter;
            if (emo == 2) roll += 0.18f;
            if (emo == 3) roll += MathHelper.sin(t * 1.3f) * 0.05f;
            float settle = e.settleAge + td;
            if (settle < 45f) roll += MathHelper.sin(settle * 1.1f) * 0.16f * (float) Math.exp(-settle * 0.12f);
            headPivot.roll = roll + headRoll;
            headPivot.pitch = 0f;

            float open = switch (emo) {
                case 0 -> 0.30f + 0.30f * Math.abs(MathHelper.sin(t * 0.8f));
                case 1 -> 0.28f;
                case 2 -> 0.12f + 0.05f * MathHelper.sin(t * 0.1f);
                default -> 0.45f * Math.abs(MathHelper.sin(t * 2.2f));
            };
            if (act == ClownBossEntity.ACT_SLAM || act == ClownBossEntity.ACT_CAST || act == ClownBossEntity.ACT_CRY) open = 0.85f;
            else if (act == ClownBossEntity.ACT_WINDUP || act == ClownBossEntity.ACT_TELE) open = 0.6f;
            if (jawOpenOverride >= 0f) open = jawOpenOverride;
            // sourcils par tête : joie arqués, colère froncés, tristesse relevés, folie dépareillés
            float twitch = MathHelper.sin(t * 0.4f) * 0.05f;
            float[][] brow = { { -0.25f, 0.25f }, { 0.55f, -0.55f }, { -0.45f, 0.45f },
                    { 0.7f + MathHelper.sin(t * 2f) * 0.2f, 0.2f - MathHelper.sin(t * 2.4f) * 0.2f } };
            for (int i = 0; i < 4; i++) {
                jaws[i].pitch = (i == emo || transforming) ? open : 0.04f;
                browsL[i].roll = brow[i][0] + twitch;
                browsR[i].roll = brow[i][1] - twitch;
            }
        }
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, int color) {
        this.root.render(matrices, vertices, light, overlay, color);
    }
}
