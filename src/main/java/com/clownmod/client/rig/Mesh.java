package com.clownmod.client.rig;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Maillage de quads (positions en pixels de modèle, 16 px = 1 bloc). Dessiné des deux côtés. */
public final class Mesh {
    final float[] p;    // 4 sommets * 3 par quad
    final float[] n;    // normales
    final float[] uv;   // 4 sommets * 2 par quad (normalisés 0..1)
    final int quads;

    Mesh(float[] p, float[] n, float[] uv, int quads) {
        this.p = p; this.n = n; this.uv = uv; this.quads = quads;
    }

    public void render(MatrixStack.Entry entry, VertexConsumer vc, int light, int overlay, int color) {
        Matrix4f mat = entry.getPositionMatrix();
        Vector3f pos = new Vector3f();
        Vector3f nrm = new Vector3f();
        float[] px = new float[4], py = new float[4], pz = new float[4];
        float[] nx = new float[4], ny = new float[4], nz = new float[4];
        for (int q = 0; q < quads; q++) {
            for (int k = 0; k < 4; k++) {
                int i = q * 4 + k;
                mat.transformPosition(p[i * 3] / 16f, p[i * 3 + 1] / 16f, p[i * 3 + 2] / 16f, pos);
                px[k] = pos.x(); py[k] = pos.y(); pz[k] = pos.z();
                entry.transformNormal(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], nrm);
                nx[k] = nrm.x(); ny[k] = nrm.y(); nz[k] = nrm.z();
            }
            // double face : même normale, ordre inverse (visible quelle que soit la couche de rendu)
            for (int pass = 0; pass < 2; pass++) {
                for (int k = 0; k < 4; k++) {
                    int kk = pass == 0 ? k : 3 - k;
                    int i = q * 4 + kk;
                    vc.vertex(px[kk], py[kk], pz[kk], color, uv[i * 2], uv[i * 2 + 1], overlay, light, nx[kk], ny[kk], nz[kk]);
                }
            }
        }
    }
}
