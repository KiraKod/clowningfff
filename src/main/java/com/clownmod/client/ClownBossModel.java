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
 * Clown filiforme : tronc maigre, bras et jambes trop longs, énormes chaussures,
 * collerette à volants et un "totem" de 4 têtes qui pivote sur lui-même.
 * Chaque tête : crâne, masque noir sur les yeux, gros nez en relief, rangée de dents
 * qui dépasse et deux touffes de cheveux.
 */
public class ClownBossModel extends EntityModel<ClownBossEntity> {
    public static final EntityModelLayer LAYER =
            new EntityModelLayer(Identifier.of(ClownMod.MOD_ID, "clown_boss"), "main");

    private final ModelPart root;
    private final ModelPart headPivot;
    private final ModelPart rightArm, leftArm, rightLeg, leftLeg;

    public ClownBossModel(ModelPart root) {
        this.root = root;
        this.headPivot = root.getChild("head_pivot");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();

        // Tronc maigre + collerette + 3 pompons
        root.addChild("body", ModelPartBuilder.create()
                        .uv(0, 32).cuboid(-4, -6, -2, 8, 16, 4)
                        .uv(0, 52).cuboid(-6, -9, -4, 12, 3, 8)
                        .uv(24, 64).cuboid(-1, -3, -3, 2, 2, 1)
                        .uv(24, 64).cuboid(-1, 1, -3, 2, 2, 1)
                        .uv(24, 64).cuboid(-1, 5, -3, 2, 2, 1),
                ModelTransform.pivot(0, 0, 0));

        // Bras trop longs + gros gants
        root.addChild("right_arm", ModelPartBuilder.create()
                        .uv(40, 32).cuboid(-1, -2, -1, 2, 18, 2)
                        .uv(56, 32).cuboid(-2, 15, -2, 4, 4, 4),
                ModelTransform.pivot(-5, -6, 0));
        root.addChild("left_arm", ModelPartBuilder.create()
                        .uv(48, 32).cuboid(-1, -2, -1, 2, 18, 2)
                        .uv(56, 32).cuboid(-2, 15, -2, 4, 4, 4),
                ModelTransform.pivot(5, -6, 0));

        // Jambes fines + énormes chaussures de clown
        root.addChild("right_leg", ModelPartBuilder.create()
                        .uv(72, 32).cuboid(-1, 0, -1, 2, 14, 2)
                        .uv(0, 64).cuboid(-2, 11, -6, 4, 3, 8),
                ModelTransform.pivot(-2.5f, 10, 0));
        root.addChild("left_leg", ModelPartBuilder.create()
                        .uv(80, 32).cuboid(-1, 0, -1, 2, 14, 2)
                        .uv(0, 64).cuboid(-2, 11, -6, 4, 3, 8),
                ModelTransform.pivot(2.5f, 10, 0));

        // Totem de 4 têtes
        ModelPartData pivot = root.addChild("head_pivot", ModelPartBuilder.create(), ModelTransform.pivot(0, -9, 0));
        for (int i = 0; i < 4; i++) {
            int u = i * 32;
            float dy = -i * 0.02f; // évite le z-fighting entre les dessus des têtes qui se chevauchent
            pivot.addChild("head" + i, ModelPartBuilder.create()
                            .uv(u, 0).cuboid(-4, -8 + dy, -9, 8, 8, 8)                 // crâne
                            .uv(u, 16).cuboid(-4.5f, -6, -10, 9, 4, 1)                 // masque
                            .uv(u + 20, 16).cuboid(-1, -4.5f, -12, 2, 2, 2)            // gros nez
                            .uv(u + 12, 22).cuboid(-3, -1.5f, -10, 6, 1, 1)            // dents
                            .uv(u, 22).cuboid(-6, -11, -7, 3, 3, 3)                    // touffe gauche
                            .uv(u, 22).cuboid(3, -11, -7, 3, 3, 3),                    // touffe droite
                    ModelTransform.rotation(0, i * MathHelper.HALF_PI, 0));
        }
        return TexturedModelData.of(data, 128, 128);
    }

    @Override
    public void setAngles(ClownBossEntity e, float limbAngle, float limbDistance,
                          float animationProgress, float headYaw, float headPitch) {
        float t = animationProgress;
        float tickDelta = t - e.age;
        float angle = MathHelper.lerp(tickDelta, e.prevHeadAngle, e.headAngle);
        int emotion = e.getEmotion();
        boolean turning = e.isHeadTurning();

        // Rotation du totem + inclinaison inquiétante, et petits "tics" saccadés
        this.headPivot.yaw = -angle * MathHelper.RADIANS_PER_DEGREE;
        float lean = MathHelper.sin(t * 0.05f) * 0.07f;
        if (emotion == 2) lean += 0.18f;                         // tristesse : tête penchée
        if ((t % 47f) < 1.5f) lean += 0.14f;                      // tic
        if (emotion == 3) lean += MathHelper.sin(t * 1.3f) * 0.05f; // folie : tremblement
        this.headPivot.roll = lean;

        // Marche
        float swing = MathHelper.cos(limbAngle * 0.6662f) * 1.1f * limbDistance;
        this.rightLeg.pitch = swing;
        this.leftLeg.pitch = -swing;

        float sway = MathHelper.sin(t * 0.07f) * 0.06f;
        if (turning) { // bras levés pendant la rotation
            this.rightArm.pitch = this.leftArm.pitch = -2.7f;
            this.rightArm.roll = 0.35f;
            this.leftArm.roll = -0.35f;
        } else {
            switch (emotion) {
                case 0 -> { // joie : bras qui s'agitent
                    this.rightArm.pitch = -1.2f + MathHelper.sin(t * 0.3f) * 0.7f;
                    this.leftArm.pitch = -1.2f + MathHelper.sin(t * 0.3f + 3.14f) * 0.7f;
                    this.rightArm.roll = 0.5f;
                    this.leftArm.roll = -0.5f;
                }
                case 1 -> { // colère : bras tendus en avant, griffus
                    this.rightArm.pitch = -1.45f + sway;
                    this.leftArm.pitch = -1.45f - sway;
                    this.rightArm.roll = 0.12f;
                    this.leftArm.roll = -0.12f;
                }
                case 2 -> { // tristesse : bras ballants, légèrement vers l'avant
                    this.rightArm.pitch = 0.25f + sway;
                    this.leftArm.pitch = 0.25f - sway;
                    this.rightArm.roll = 0.05f;
                    this.leftArm.roll = -0.05f;
                }
                default -> { // folie : bras qui tressautent
                    this.rightArm.pitch = -0.6f + MathHelper.sin(t * 1.7f) * 0.5f;
                    this.leftArm.pitch = -0.6f + MathHelper.cos(t * 2.1f) * 0.5f;
                    this.rightArm.roll = 0.3f + MathHelper.sin(t * 2.7f) * 0.3f;
                    this.leftArm.roll = -0.3f - MathHelper.cos(t * 2.3f) * 0.3f;
                }
            }
            this.rightArm.pitch += -swing * 0.5f;
            this.leftArm.pitch += swing * 0.5f;
        }
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumer vertices, int light, int overlay, int color) {
        this.root.render(matrices, vertices, light, overlay, color);
    }
}
