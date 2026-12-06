package com.clownmod.client.rig;

import java.util.HashMap;
import java.util.Map;

/** Squelette complet du clown (construit une fois, animé à chaque image). */
public final class Rig {
    private final Map<String, Bone> bones = new HashMap<>();
    private Bone root;

    private Rig() {}

    public static Rig create() {
        Rig r = new Rig();
        ClownRigData.build(r);
        return r;
    }

    public Bone root() { return root; }

    public Bone get(String name) {
        Bone b = bones.get(name);
        if (b == null) throw new IllegalStateException("Os inconnu : " + name);
        return b;
    }

    Bone bone(String name, String parent, float x, float y, float z, float rx, float ry, float rz) {
        Bone b = new Bone(name, x, y, z, rx, ry, rz);
        bones.put(name, b);
        if (parent == null) root = b; else get(parent).kids.add(b);
        return b;
    }

    void tube(String bone, float[] path, float[] rx, float[] rz, int sides, float[] ref, float arc0, float arc1,
              boolean cap0, boolean cap1, float waveAmp, float waveFreq, int ux, int uy, int uw, int uh) {
        get(bone).meshes.add(MeshBuilder.tube(path, rx, rz, sides, ref, arc0, arc1, cap0, cap1,
                waveAmp, waveFreq, ux, uy, uw, uh, ClownRigData.ATLAS));
    }
}
