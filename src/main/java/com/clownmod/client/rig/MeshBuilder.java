package com.clownmod.client.rig;

import java.util.ArrayList;
import java.util.List;

/**
 * Surface "tube" : une courbe (path) avec une section elliptique (rx, rz) à chaque point.
 * Sert pour tout : têtes, membres, doigts, dents, cornes, lame de faux...
 * Même algorithme que tools/clown_model.py (aperçu).
 */
final class MeshBuilder {
    private MeshBuilder() {}

    private static float[] norm(float[] v) {
        float l = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        return l > 1e-9f ? new float[] { v[0] / l, v[1] / l, v[2] / l } : new float[] { v[0], v[1], v[2] };
    }
    private static float dot(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    private static float[] cross(float[] a, float[] b) {
        return new float[] { a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0] };
    }
    private static float[] sub(float[] a, float[] b, float s) {
        return new float[] { a[0] - b[0] * s, a[1] - b[1] * s, a[2] - b[2] * s };
    }

    static Mesh tube(float[] path, float[] rxA, float[] rzA, int sides, float[] ref, float arc0, float arc1,
                     boolean cap0, boolean cap1, float wAmp, float wFreq, int ux, int uy, int uw, int uh, int atlas) {
        int n = path.length / 3;
        float[][] T = new float[n][], B = new float[n][], N = new float[n][];
        float[] drds = new float[n], rho = new float[n];
        for (int i = 0; i < n; i++) rho[i] = 0.5f * (rxA[i] + rzA[i]);
        for (int i = 0; i < n; i++) {
            int a = Math.max(i - 1, 0), b = Math.min(i + 1, n - 1);
            float[] d = { path[b * 3] - path[a * 3], path[b * 3 + 1] - path[a * 3 + 1], path[b * 3 + 2] - path[a * 3 + 2] };
            float len = (float) Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
            T[i] = norm(d);
            float[] bb = sub(ref, T[i], dot(ref, T[i]));
            if (Math.sqrt(dot(bb, bb)) < 1e-6) {
                float[] alt = Math.abs(T[i][2]) < 0.9f ? new float[] { 0, 0, 1 } : new float[] { 1, 0, 0 };
                bb = sub(alt, T[i], dot(alt, T[i]));
            }
            B[i] = norm(bb);
            N[i] = cross(T[i], B[i]);
            drds[i] = len > 1e-9f ? (rho[b] - rho[a]) / len : 0f;
        }
        boolean full = Float.isNaN(arc0);
        float t0 = full ? 270f : arc0, t1 = full ? 630f : arc1;

        float[][][] pos = new float[n][sides + 1][3], nor = new float[n][sides + 1][3];
        for (int i = 0; i < n; i++) {
            for (int k = 0; k <= sides; k++) {
                double th = Math.toRadians(t0 + (t1 - t0) * k / sides);
                float c = (float) Math.cos(th), s = (float) Math.sin(th);
                float w = 1f + wAmp * (float) Math.sin(wFreq * ((float) k / sides) * 2 * Math.PI);
                float rx = rxA[i], rz = rzA[i];
                for (int d = 0; d < 3; d++) {
                    pos[i][k][d] = path[i * 3 + d] + B[i][d] * rx * w * c + N[i][d] * rz * w * s;
                }
                float[] rad = norm(new float[] {
                        B[i][0] * c / Math.max(rx, 1e-3f) + N[i][0] * s / Math.max(rz, 1e-3f),
                        B[i][1] * c / Math.max(rx, 1e-3f) + N[i][1] * s / Math.max(rz, 1e-3f),
                        B[i][2] * c / Math.max(rx, 1e-3f) + N[i][2] * s / Math.max(rz, 1e-3f) });
                nor[i][k] = norm(new float[] { rad[0] - T[i][0] * drds[i], rad[1] - T[i][1] * drds[i], rad[2] - T[i][2] * drds[i] });
            }
        }

        List<float[]> P = new ArrayList<>(), Nr = new ArrayList<>(), U = new ArrayList<>();
        for (int i = 0; i < n - 1; i++) {
            for (int k = 0; k < sides; k++) {
                int[][] ids = { { i, k }, { i, k + 1 }, { i + 1, k + 1 }, { i + 1, k } };
                float[] qp = new float[12], qn = new float[12], qu = new float[8];
                for (int c = 0; c < 4; c++) {
                    int a = ids[c][0], b = ids[c][1];
                    System.arraycopy(pos[a][b], 0, qp, c * 3, 3);
                    System.arraycopy(nor[a][b], 0, qn, c * 3, 3);
                    qu[c * 2] = (ux + 0.5f + ((float) b / sides) * (uw - 1)) / atlas;
                    qu[c * 2 + 1] = (uy + 0.5f + ((float) a / (n - 1)) * (uh - 1)) / atlas;
                }
                P.add(qp); Nr.add(qn); U.add(qu);
            }
        }
        for (int which = 0; which < 2; which++) {
            if ((which == 0 && !cap0) || (which == 1 && !cap1)) continue;
            int i = which == 0 ? 0 : n - 1;
            float capU = (ux + (which == 0 ? 0.25f : 0.75f) * uw) / atlas, capV = (uy + uh + 1f) / atlas;
            float[] nrm = which == 0 ? new float[] { -T[i][0], -T[i][1], -T[i][2] } : new float[] { T[i][0], T[i][1], T[i][2] };
            for (int k = 0; k < sides; k++) {
                float[] qp = new float[12], qn = new float[12], qu = new float[8];
                float[] cen = { path[i * 3], path[i * 3 + 1], path[i * 3 + 2] };
                System.arraycopy(cen, 0, qp, 0, 3);
                System.arraycopy(pos[i][k], 0, qp, 3, 3);
                System.arraycopy(pos[i][k + 1], 0, qp, 6, 3);
                System.arraycopy(cen, 0, qp, 9, 3);
                for (int c = 0; c < 4; c++) {
                    System.arraycopy(nrm, 0, qn, c * 3, 3);
                    qu[c * 2] = capU; qu[c * 2 + 1] = capV;
                }
                P.add(qp); Nr.add(qn); U.add(qu);
            }
        }
        int q = P.size();
        float[] fp = new float[q * 12], fn = new float[q * 12], fu = new float[q * 8];
        for (int i = 0; i < q; i++) {
            System.arraycopy(P.get(i), 0, fp, i * 12, 12);
            System.arraycopy(Nr.get(i), 0, fn, i * 12, 12);
            System.arraycopy(U.get(i), 0, fu, i * 8, 8);
        }
        return new Mesh(fp, fn, fu, q);
    }
}
