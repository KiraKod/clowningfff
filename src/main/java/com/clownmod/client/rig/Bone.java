package com.clownmod.client.rig;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

/** Os du squelette : pivot + rotation (mêmes conventions que ModelPart : rotationZYX(roll, yaw, pitch)). */
public final class Bone {
    public final String name;
    public float px, py, pz;
    public float pitch, yaw, roll;
    public boolean visible = true;
    /** Si non nul, remplace pitch/yaw/roll (utilisé pour orienter la main qui tient la faux). */
    public Quaternionf quat;
    final List<Bone> kids = new ArrayList<>();
    final List<Mesh> meshes = new ArrayList<>();

    Bone(String name, float px, float py, float pz, float pitch, float yaw, float roll) {
        this.name = name; this.px = px; this.py = py; this.pz = pz;
        this.pitch = pitch; this.yaw = yaw; this.roll = roll;
    }

    public void render(MatrixStack m, VertexConsumer vc, int light, int overlay, int color) {
        if (!visible) return;
        m.push();
        m.translate(px / 16f, py / 16f, pz / 16f);
        if (quat != null) {
            m.multiply(quat);
        } else if (pitch != 0f || yaw != 0f || roll != 0f) {
            m.multiply(new Quaternionf().rotationZYX(roll, yaw, pitch));
        }
        MatrixStack.Entry e = m.peek();
        for (Mesh ms : meshes) ms.render(e, vc, light, overlay, color);
        for (Bone k : kids) k.render(m, vc, light, overlay, color);
        m.pop();
    }
}
