package com.clownmod.client;

import com.clownmod.ClownMod;
import com.clownmod.client.rig.Bone;
import com.clownmod.client.rig.Rig;
import com.clownmod.entity.ClownBossEntity;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import java.util.HashMap;
import java.util.Map;
import org.joml.Quaternionf;

/**
 * Clown à surfaces arrondies (pas de cuboïdes) : maillage généré par tools/clown_model.py,
 * squelette de 52 os (coudes, genoux, 4 doigts articulés par main, mâchoires, sourcils...).
 * Les animations ci-dessous pilotent ces os.
 */
public class ClownBossModel extends EntityModel<ClownBossEntity> {
    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(ClownMod.MOD_ID, "clown_boss"), "main");

    private final Rig rig;
    private final Bone torso, headPivot, rageHead, rageJaw, rageBrowL, rageBrowR, scythe, cloth, tailBk, handR;
    private final Bone[] arms = new Bone[2];    // 0 = droit, 1 = gauche
    private final Bone[] fores = new Bone[2];
    private final Bone[][] fingers = new Bone[2][4];
    private final Bone[][] fingersB = new Bone[2][4];
    private final Bone[] legs = new Bone[2];
    private final Bone[] shins = new Bone[2];
    private final Bone[] jaws = new Bone[4];
    private final Bone[] browsL = new Bone[4];
    private final Bone[] browsR = new Bone[4];

    /** Mémoire de lissage (une par boss) : chaque articulation rattrape sa cible progressivement. */
    private static final class Sm {
        final float[] v = new float[96];
        int n;
        boolean init;
        float lastT;
        final Quaternionf q = new Quaternionf();
        boolean qInit;

        float f(float target, float rate, float dt) {
            int i = n++;
            if (!init) { v[i] = target; return target; }
            v[i] += (target - v[i]) * (1f - (float) Math.exp(-rate * dt));
            return v[i];
        }

        Quaternionf slerp(Quaternionf target, float rate, float dt) {
            if (!qInit) { q.set(target); qInit = true; return q; }
            q.slerp(target, 1f - (float) Math.exp(-rate * dt));
            return q;
        }
    }

    private final Map<Integer, Sm> smooth = new HashMap<>();

    public ClownBossModel(ModelPart unused) {
        this.rig = Rig.create();
        this.torso = rig.get("torso");
        this.headPivot = rig.get("head_pivot");
        this.rageHead = rig.get("rage_head");
        this.rageJaw = rig.get("rage_jaw");
        this.rageBrowL = rig.get("rage_brow_l");
        this.rageBrowR = rig.get("rage_brow_r");
        this.scythe = rig.get("scythe");
        this.handR = rig.get("hand_r");
        this.cloth = rig.get("cloth");
        this.tailBk = rig.get("tail_bk");
        String[] sides = { "r", "l" };
        for (int s = 0; s < 2; s++) {
            arms[s] = rig.get("arm_" + sides[s]);
            fores[s] = rig.get("fore_" + sides[s]);
            legs[s] = rig.get("leg_" + sides[s]);
            shins[s] = rig.get("shin_" + sides[s]);
            for (int f = 0; f < 4; f++) {
                fingers[s][f] = rig.get("f_" + sides[s] + f);
                fingersB[s][f] = rig.get("fb_" + sides[s] + f);
            }
        }
        for (int i = 0; i < 4; i++) {
            jaws[i] = rig.get("jaw" + i);
            browsL[i] = rig.get("brow_l" + i);
            browsR[i] = rig.get("brow_r" + i);
        }
    }

    /** Couche fictive (le vrai maillage est construit par le Rig) : requise par l'API de rendu. */
    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        data.getRoot().addChild("unused", ModelPartBuilder.create().uv(0, 0).cuboid(0, 0, 0, 1, 1, 1), ModelTransform.NONE);
        return TexturedModelData.of(data, 512, 512);
    }

    private static float clamp01(float v) { return MathHelper.clamp(v, 0f, 1f); }
    private static float ease(float p) { p = clamp01(p); return p * p * (3f - 2f * p); }
    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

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
        float drop = 0f;
        float tilt = 0.15f;   // inclinaison de la faux

        // =============== BRAS / DOIGTS : pose de base ===============
        float rp = 0, lp = 0, rr = 0, lr = 0, rfp = -0.25f, lfp = -0.25f, rcurl = 0.4f, lcurl = 0.4f;
        float ry = 0f, ly = 0f, shaftYaw = 0f, shaftRoll = 0f;
        float swing = MathHelper.cos(limbAngle * 0.6662f) * 1.1f * limbDistance;
        float sway = MathHelper.sin(t * 0.07f) * 0.06f;
        if (rage) {
            rp = -0.35f; lp = -0.9f; rr = 0f; lr = -0.15f; rfp = -0.45f; lfp = -0.8f; rcurl = 1.7f; lcurl = 0.6f;
            if (running) { rp = 0.5f; torso.pitch += 0.3f; tilt = 1.1f; }
        } else {
            switch (emo) {
                case 0 -> {
                    rp = -1.2f + MathHelper.sin(t * 0.3f) * 0.7f;
                    lp = -1.2f + MathHelper.sin(t * 0.3f + 3.14f) * 0.7f;
                    rr = 0.5f; lr = -0.5f;
                    rfp = -0.5f + MathHelper.sin(t * 0.3f + 1f) * 0.5f;
                    lfp = -0.5f + MathHelper.sin(t * 0.3f + 4f) * 0.5f;
                    rcurl = lcurl = 0.1f;
                }
                case 1 -> {
                    rp = -1.45f + sway; lp = -1.45f - sway; rr = 0.12f; lr = -0.12f;
                    rfp = lfp = -0.35f; rcurl = lcurl = 1.3f;
                }
                case 2 -> {
                    rp = 0.25f + sway; lp = 0.25f - sway; rr = 0.05f; lr = -0.05f;
                    rfp = lfp = -0.1f; rcurl = lcurl = 0.25f;
                }
                default -> {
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
        float headRoll = 0f, headYawJitter = 0f, headBack = 0f;
        float jawOpenOverride = -1f;

        // =============== ACTIONS ===============
        if (transforming) {
            float p = clamp01(a / (float) ClownBossEntity.TRANSFORM_TIME);
            torso.pitch += 0.3f * p;
            torso.roll = MathHelper.sin(t * 3.5f) * 0.05f * (0.3f + p);
            torso.yaw = MathHelper.sin(t * 4.1f) * 0.05f * p;
            rp = lp = -2.5f; rfp = lfp = -2.0f; rr = 0.2f; lr = -0.2f;
            rcurl = lcurl = 1.4f;
            headRoll = MathHelper.sin(t * 5f) * 0.15f * p;
            headYawJitter = MathHelper.sin(t * 7f) * 0.12f * p;
            jawOpenOverride = 0.9f;
        } else if (turning) {
            rp = lp = -2.7f; rr = 0.35f; lr = -0.35f; rfp = lfp = -0.2f;
            torso.pitch = -0.15f;
        } else if (act == ClownBossEntity.ACT_SPAWN) {
            // apparition : recroquevillé sous terre -> bond de diable à ressort -> "ta-da" -> révérence
            jawOpenOverride = -1f;
            if (a < 50f) {                                       // sort de terre, tremblant, bras serrés
                drop = 4f; torso.pitch += 0.9f; rp = lp = 0.7f; rfp = lfp = -1.0f; rcurl = lcurl = 1.0f;
                headRoll = MathHelper.sin(t * 2f) * 0.05f; torso.roll = MathHelper.sin(t * 3f) * 0.04f;
            } else if (a < 62f) {                                // le ressort se détend : bond, bras en croix
                float q = ease((a - 50f) / 12f);
                drop = lerp(4f, -1.5f, q); torso.pitch += lerp(0.9f, -0.35f, q);
                rp = lp = lerp(0.7f, -2.4f, q); rr = lerp(0f, 0.9f, q); lr = -rr; rfp = lfp = lerp(-1.0f, -0.2f, q);
                legSpread = 0.4f * q; jawOpenOverride = 0.9f; rcurl = lcurl = 0.1f;
            } else if (a < 115f) {                               // ta-da ! bras écartés qui saluent, fou rire
                float q = ease((a - 62f) / 10f);
                drop = lerp(-1.5f, 0f, q); torso.pitch += -0.2f + MathHelper.sin(t * 0.2f) * 0.04f;
                rp = -1.9f + MathHelper.sin(t * 0.35f) * 0.25f; lp = -1.9f + MathHelper.sin(t * 0.35f + 3.14f) * 0.25f;
                rr = 0.9f; lr = -0.9f; rfp = lfp = -0.2f; rcurl = lcurl = 0.1f;
                headRoll = MathHelper.sin(t * 0.25f) * 0.1f; jawOpenOverride = 0.3f + 0.3f * Math.abs(MathHelper.sin(t * 0.8f));
            } else {                                             // révérence
                float q = (a - 115f) / 15f; float b = MathHelper.sin((float) Math.PI * clamp01(q));
                torso.pitch += 0.95f * b - 0.2f * (1f - clamp01(q)); drop = 1.0f * b;
                rp = lp = lerp(-1.9f, 0.3f, ease(q)); rr = lerp(0.9f, 0.1f, ease(q)); lr = -rr; rfp = lfp = -0.3f;
                rcurl = lcurl = 0.3f; jawOpenOverride = 0.2f;
            }
        } else if (act == ClownBossEntity.ACT_TOP) {
            // toupie : accroupi 10 ticks puis il tournoie bras écartés en riant
            if (a < 10f) {
                float q = ease(a / 10f);
                drop = 3.5f * q; torso.pitch += 0.6f * q; rp = lp = 0.8f * q; rfp = lfp = -0.8f * q;
            } else {
                torso.yaw = (a - 10f) * 0.55f; torso.pitch -= 0.1f;
                rp = lp = -0.2f; rr = 1.3f; lr = -1.3f; rfp = lfp = -0.2f; legSpread = 0.3f;
                jawOpenOverride = 0.3f + 0.3f * Math.abs(MathHelper.sin(t * 0.9f)); rcurl = lcurl = 0.1f;
                headRoll = MathHelper.sin(t * 0.7f) * 0.1f;
            }
        } else if (act == ClownBossEntity.ACT_STUN) {
            // étourdi après une charge ratée : affalé, la tête qui tourne
            torso.pitch += 0.8f; drop = 2f; rp = lp = 0.4f; rfp = lfp = -0.2f; rcurl = lcurl = 0.2f;
            headRoll = MathHelper.sin(t * 0.5f) * 0.18f; headYawJitter = MathHelper.sin(t * 0.4f) * 0.25f; jawOpenOverride = 0.12f;
        } else if (act == ClownBossEntity.ACT_STOMP) {
            // coup de pied au sol : bras levés (16 ticks) puis écrasement
            if (a < 16f) {
                float q = ease(a / 16f);
                torso.pitch -= 0.3f * q; rp = lp = -2.6f * q; rfp = lfp = -0.3f * q; jawOpenOverride = 0.9f; rr = 0.3f * q; lr = -0.3f * q;
            } else {
                float q = ease((a - 16f) / 5f);
                torso.pitch = lerp(-0.1f, 0.6f, q); drop = 2.5f * q; rp = lp = lerp(-2.6f, 0.3f, q); jawOpenOverride = 0.85f;
            }
        } else if (act == ClownBossEntity.ACT_WINDUP) {
            float p = clamp01(a / 12f);
            torso.pitch += 0.7f * p; drop = 4f * p;
            rp = lp = 0.9f * p; rr = 0.2f; lr = -0.2f; rfp = lfp = -0.8f * p;
        } else if (act == ClownBossEntity.ACT_SLAM) {
            float p = clamp01(a / 10f);
            torso.pitch += 0.9f * (1f - p); drop = 3.5f * (1f - p);
            rp = lp = lerp(0.6f, 0.0f, p);
        } else if (act == ClownBossEntity.ACT_CAST) {
            float p = clamp01(a / 12f);
            if (p < 0.6f) { float q = p / 0.6f; rp = lp = -2.6f * q; rfp = lfp = -1.2f * q; torso.pitch -= 0.3f * q; }
            else { rp = lp = -1.4f; rfp = lfp = -0.1f; torso.pitch += 0.25f; }
        } else if (act == ClownBossEntity.ACT_CRY) {
            rp = lp = -2.4f; rfp = lfp = -1.6f; rr = 0.1f; lr = -0.1f;
            torso.pitch += 0.35f; torso.roll = MathHelper.sin(t * 2.2f) * 0.07f;
        } else if (act == ClownBossEntity.ACT_TELE) {
            torso.roll = MathHelper.sin(a * 2.5f) * 0.25f;
            rp = -1.0f + MathHelper.sin(a * 3f) * 1.0f; lp = -1.0f + MathHelper.cos(a * 3f) * 1.0f;
        } else if (act == ClownBossEntity.ACT_SWING) {
            // balayage de faux en 3 temps : armement (12 ticks), coup (5 ticks), récupération
            float p = a / 20f;
            rr = 0f; lr = -0.2f; lp = -1.3f; lfp = -0.6f; jawOpenOverride = 0.9f;
            if (p < 0.6f) {                                   // armement : le buste tourne à droite, la faux recule
                float q = ease(p / 0.6f);
                torso.yaw = 1.25f * q; torso.pitch += 0.12f * q; drop = 1.5f * q;
                rp = lerp(-0.35f, -1.0f, q); rfp = lerp(-0.45f, -0.9f, q); tilt = lerp(0.15f, 0.35f, q);
            } else if (p < 0.85f) {                           // coup : rotation fulgurante vers la gauche
                float q = ease((p - 0.6f) / 0.25f);
                torso.yaw = lerp(1.25f, -1.4f, q); torso.pitch += 0.12f; drop = 1.5f;
                rp = -1.1f; rfp = -0.5f; tilt = lerp(0.35f, 0.95f, q);
            } else {                                          // récupération
                float q = ease((p - 0.85f) / 0.15f);
                torso.yaw = lerp(-1.4f, 0f, q); drop = 1.5f * (1f - q);
                rp = lerp(-1.1f, -0.35f, q); rfp = lerp(-0.5f, -0.45f, q); tilt = lerp(0.95f, 0.15f, q);
            }
        } else if (act == ClownBossEntity.ACT_WAVE) {
            float p = clamp01(a / 16f);
            tilt = p < 0.55f ? lerp(0.15f, -1.2f, ease(p / 0.55f)) : lerp(-1.2f, 1.4f, ease((p - 0.55f) / 0.25f));
            rp = p < 0.55f ? -2.3f : -0.9f; rfp = -0.5f; rr = 0f;
            torso.pitch += p < 0.55f ? -0.3f : 0.5f; lp = -1.2f; jawOpenOverride = 0.9f;
        } else if (act == ClownBossEntity.ACT_DASH) {
            float p = clamp01(a / 10f);
            drop = 3.5f * p; torso.pitch += 0.6f * p; tilt = 1.0f; rp = 0.7f * p; rr = 0f;
        } else if (act == ClownBossEntity.ACT_SCREAM) {
            rp = -2.6f; lp = -2.6f; rfp = lfp = -0.3f; rr = 0f; lr = -0.3f; tilt = -0.2f;
            torso.pitch = -0.3f; jawOpenOverride = 1.1f; headRoll = MathHelper.sin(t * 6f) * 0.08f; headBack = 0.35f;
        } else if (act == ClownBossEntity.ACT_PILLARS) {
            // la faux se lève très haut, puis frappe le sol
            float p = clamp01(a / 50f);
            jawOpenOverride = 0.9f; rr = 0f; lr = -0.3f; lp = -2.2f; lfp = -0.4f;
            if (p < 0.8f) {
                float q = ease(p / 0.8f);
                rp = -2.7f * q; rfp = -0.3f; tilt = lerp(0.15f, -0.3f, q); torso.pitch -= 0.35f * q; headBack = 0.3f * q;
                torso.roll += MathHelper.sin(t * 2.5f) * 0.03f * q;
            } else {
                float q = ease((p - 0.8f) / 0.12f);
                rp = lerp(-2.7f, -0.6f, q); rfp = -0.3f; tilt = lerp(-0.3f, 1.5f, q);
                torso.pitch = lerp(0.1f, 0.85f, q); drop = 2f * q;
            }
        } else if (act == ClownBossEntity.ACT_RAIN) {
            rp = lp = -2.7f; rfp = lfp = -0.3f; rr = 0.2f; lr = -0.2f;
            tilt = MathHelper.sin(t * 0.4f) * 0.45f; torso.pitch = -0.35f; headBack = 0.4f;
            jawOpenOverride = 1.0f; headRoll = MathHelper.sin(t * 3f) * 0.05f;
        } else if (act == ClownBossEntity.ACT_HARVEST) {
            // phase 1 : il aspire (bras écartés) ; phase 2 : il tournoie, la faux à l'horizontale
            float p = clamp01(a / 40f);
            jawOpenOverride = 1.0f; rr = 0f;
            if (p < 0.55f) {
                float q = ease(p / 0.55f);
                lp = -1.5f * q; lr = -0.8f * q; lfp = -0.3f; rp = -1.3f * q; rfp = -0.4f; tilt = lerp(0.15f, 1.2f, q);
                torso.pitch -= 0.25f * q; headBack = 0.3f * q;
            } else {
                float q = (p - 0.55f) / 0.45f;
                torso.yaw = (float) (4 * Math.PI) * ease(q);
                lp = -1.4f; lr = -0.7f; rp = -1.1f; rfp = -0.5f; tilt = 0.95f; torso.pitch += 0.1f;
            }
        } else if (airborne && !rage) {
            rp = lp = -2.5f; rr = 0.6f; lr = -0.6f; legSpread = 0.5f; torso.pitch -= 0.15f;
        }

        // =============== pose d'attente : la faux portée derrière la tête, main gauche sur la hanche ===============
        float shaftPitch = tilt - torso.pitch;               // combat : manche vertical dans le monde, incliné de "tilt"
        float cb = rage ? e.carryBlend : 0f;
        if (cb > 0.001f) {
            float sway2 = MathHelper.sin(t * 0.06f) * 0.03f;
            torso.pitch = lerp(torso.pitch, 0.2f + MathHelper.sin(t * 0.08f) * 0.02f, cb);
            rp = lerp(rp, 0.8f, cb);  ry = lerp(ry, 0.6f, cb);  rr = lerp(rr, 1.4f + sway2, cb);  rfp = lerp(rfp, 2.2f, cb);
            lp = lerp(lp, 0.8f, cb);  ly = lerp(ly, 0.4f, cb);  lr = lerp(lr, -0.4f, cb);         lfp = lerp(lfp, -1.2f, cb);
            shaftPitch = lerp(shaftPitch, -0.9f, cb);
            shaftRoll = lerp(shaftRoll, 0.5f, cb);
        }

        // =============== application bras / doigts / faux ===============
        arms[0].pitch = rp; arms[1].pitch = lp;
        arms[0].roll = rr;  arms[1].roll = lr;
        arms[0].yaw = ry;   arms[1].yaw = ly;
        fores[0].pitch = rfp; fores[1].pitch = lfp;
        for (int s = 0; s < 2; s++) {
            float curl = s == 0 ? rcurl : lcurl;
            for (int f = 0; f < 4; f++) {
                float c = (rage && s == 0) ? 1.7f : curl * (0.8f + 0.1f * f) + MathHelper.sin(t * 0.35f + f * 1.3f + s * 2f) * 0.08f;
                fingers[s][f].pitch = -c;
                fingersB[s][f].pitch = -c * 0.9f;
            }
        }
        // PRISE DE LA FAUX : on choisit l'orientation voulue du manche (dans le repère du torse) et on en déduit
        // l'orientation de la main (poing roulé de -90° pour que les doigts s'enroulent autour du manche).
        if (rage) {
            Quaternionf qArm = new Quaternionf().rotationZYX(rr, ry, rp);
            Quaternionf qFore = new Quaternionf().rotationZYX(0f, 0f, rfp);
            Quaternionf qShaft = new Quaternionf().rotationZYX(shaftRoll, shaftYaw, shaftPitch);
            Quaternionf qGrip = new Quaternionf().rotationZ(-MathHelper.HALF_PI);
            handR.quat = new Quaternionf(qArm).mul(qFore).conjugate().mul(qShaft).mul(qGrip);
            scythe.pitch = 0f;
            scythe.yaw = 0f;
            scythe.roll = MathHelper.HALF_PI;   // annule le roulis de la main : le manche suit l'orientation voulue
        } else {
            handR.quat = null;
            scythe.pitch = 0f; scythe.yaw = 0f; scythe.roll = 0f;
        }
        cloth.pitch = MathHelper.sin(t * 0.12f) * 0.12f;
        cloth.roll = MathHelper.sin(t * 0.17f + 1f) * 0.2f;
        tailBk.pitch = 0.08f + MathHelper.sin(t * 0.07f) * 0.05f + swing * 0.15f;

        // =============== jambes : hanches, genoux ===============
        float kneeBase = drop > 0 ? drop * 0.38f : 0f;
        for (int s = 0; s < 2; s++) {
            float sw = s == 0 ? swing : -swing;
            legs[s].py = 10f + drop;
            legs[s].pitch = sw + legSpread - kneeBase * 0.7f;
            shins[s].pitch = Math.max(0f, -sw) * 1.1f + kneeBase * 1.6f + (airborne ? 0.5f : 0f);
        }
        torso.py = 10f + drop;

        // =============== têtes ===============
        float roll = MathHelper.sin(t * 0.05f) * 0.07f;
        if ((t % 47f) < 1.5f) roll += 0.14f;
        float jaw;
        if (rage) {
            rageHead.pitch = 0.25f - headBack + MathHelper.sin(t * 0.3f) * 0.05f + headPitch * MathHelper.RADIANS_PER_DEGREE * 0.5f;
            rageHead.yaw = headYaw * MathHelper.RADIANS_PER_DEGREE * 0.6f;
            rageHead.roll = MathHelper.sin(t * 0.9f) * 0.03f + headRoll;
            float tw = (t % 37f) < 1.2f ? 0.2f : 0f;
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
            float twitch = MathHelper.sin(t * 0.4f) * 0.05f;
            float[][] brow = { { -0.25f, 0.25f }, { 0.55f, -0.55f }, { -0.45f, 0.45f },
                    { 0.7f + MathHelper.sin(t * 2f) * 0.2f, 0.2f - MathHelper.sin(t * 2.4f) * 0.2f } };
            for (int i = 0; i < 4; i++) {
                jaws[i].pitch = (i == emo || transforming) ? open : 0.04f;
                browsL[i].roll = brow[i][0] + twitch;
                browsR[i].roll = brow[i][1] - twitch;
            }
        }

        // =============== LISSAGE : chaque articulation rejoint sa cible en douceur (mouvements plus fluides, plus humains) ===============
        if (smooth.size() > 32) smooth.clear();
        Sm st = smooth.computeIfAbsent(e.getId(), k -> new Sm());
        float dt = st.init ? MathHelper.clamp(t - st.lastT, 0f, 3f) : 0f;
        st.lastT = t;
        st.n = 0;
        torso.pitch = st.f(torso.pitch, 0.25f, dt);
        torso.roll = st.f(torso.roll, 0.25f, dt);
        torso.yaw = st.f(torso.yaw, 0.5f, dt);
        torso.py = st.f(torso.py, 0.35f, dt);
        for (int s2 = 0; s2 < 2; s2++) {
            arms[s2].pitch = st.f(arms[s2].pitch, 0.3f, dt);
            arms[s2].yaw = st.f(arms[s2].yaw, 0.3f, dt);
            arms[s2].roll = st.f(arms[s2].roll, 0.3f, dt);
            fores[s2].pitch = st.f(fores[s2].pitch, 0.35f, dt);
            shins[s2].pitch = st.f(shins[s2].pitch, 0.4f, dt);
            legs[s2].py = st.f(legs[s2].py, 0.35f, dt);
            for (int f2 = 0; f2 < 4; f2++) {
                fingers[s2][f2].pitch = st.f(fingers[s2][f2].pitch, 0.35f, dt);
                fingersB[s2][f2].pitch = st.f(fingersB[s2][f2].pitch, 0.35f, dt);
            }
        }
        headPivot.roll = st.f(headPivot.roll, 0.3f, dt);       // (le yaw des têtes est déjà lissé par le client)
        headPivot.pitch = st.f(headPivot.pitch, 0.3f, dt);
        rageHead.pitch = st.f(rageHead.pitch, 0.3f, dt);
        rageHead.yaw = st.f(rageHead.yaw, 0.3f, dt);
        rageHead.roll = st.f(rageHead.roll, 0.3f, dt);
        rageJaw.pitch = st.f(rageJaw.pitch, 0.5f, dt);
        rageBrowL.roll = st.f(rageBrowL.roll, 0.3f, dt);
        rageBrowR.roll = st.f(rageBrowR.roll, 0.3f, dt);
        for (int i2 = 0; i2 < 4; i2++) {
            jaws[i2].pitch = st.f(jaws[i2].pitch, 0.5f, dt);
            browsL[i2].roll = st.f(browsL[i2].roll, 0.3f, dt);
            browsR[i2].roll = st.f(browsR[i2].roll, 0.3f, dt);
        }
        tailBk.pitch = st.f(tailBk.pitch, 0.2f, dt);
        cloth.pitch = st.f(cloth.pitch, 0.25f, dt);
        cloth.roll = st.f(cloth.roll, 0.25f, dt);
        if (handR.quat != null) {                              // la main qui tient la faux : interpolation d'orientation
            handR.quat = new Quaternionf(st.slerp(handR.quat, 0.3f, dt));
        } else {
            st.qInit = false;
        }
        st.init = true;
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, int color) {
        rig.root().render(matrices, vertices, light, overlay, color);
    }
}
