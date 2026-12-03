package dev.blobmod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Static layout of the 208 cubes (each 2x2x2 skin pixels).
 * h* = humanoid home (px, x = towards player's LEFT, y = up from feet, z = forward),
 * u/v = skin texel (normalized) used for the whole cube, b* = boat home.
 */
public final class BlobLayout {
    public static final int N = 208;
    public static final float[] hx = new float[N], hy = new float[N], hz = new float[N];
    public static final float[] u = new float[N], v = new float[N];
    public static final float[] bx = new float[N], by = new float[N], bz = new float[N];
    private static int n = 0;

    static {
        //   w  h  d  minX minY minZ  frontU frontV  backU backV
        box(8, 8, 8, -4, 24, -4, 8, 8, 24, 8);     // head
        box(8, 12, 4, -4, 12, -2, 20, 20, 32, 20); // body
        box(4, 12, 4, -8, 12, -2, 44, 20, 52, 20); // right arm
        box(4, 12, 4, 4, 12, -2, 36, 52, 44, 52);  // left arm
        box(4, 12, 4, -4, 0, -2, 4, 20, 12, 20);   // right leg
        box(4, 12, 4, 0, 0, -2, 20, 52, 28, 52);   // left leg
        if (n != N) throw new IllegalStateException("cube count " + n);
        buildBoat();
    }

    private BlobLayout() {}

    private static void box(int w, int h, int d, int minX, int minY, int minZ,
                            int fu, int fv, int bu, int bv) {
        int nx = w / 2, ny = h / 2, nz = d / 2;
        for (int iy = 0; iy < ny; iy++) {
            for (int iz = 0; iz < nz; iz++) {
                for (int ix = 0; ix < nx; ix++) {
                    hx[n] = minX + ix * 2 + 1;
                    hy[n] = minY + iy * 2 + 1;
                    hz[n] = minZ + iz * 2 + 1;
                    int row = (ny - 1 - iy) * 2;
                    if (iz < nz / 2) { // back half -> back texture (mirrored)
                        u[n] = (bu + (nx - 1 - ix) * 2 + 0.5f) / 64f;
                        v[n] = (bv + row + 0.5f) / 64f;
                    } else {           // front half -> front texture
                        u[n] = (fu + ix * 2 + 0.5f) / 64f;
                        v[n] = (fv + row + 0.5f) / 64f;
                    }
                    n++;
                }
            }
        }
    }

    private static void buildBoat() {
        List<float[]> pts = new ArrayList<>();
        final int w = 9, l = 11;
        for (int j = 0; j < l; j++)
            for (int i = 0; i < w; i++)
                pts.add(new float[]{(i - 4) * 2f, 1f, (j - 5) * 2f});
        for (int layer = 1; layer <= 2; layer++)
            for (int j = 0; j < l; j++)
                for (int i = 0; i < w; i++)
                    if (i == 0 || i == w - 1 || j == 0 || j == l - 1)
                        pts.add(new float[]{(i - 4) * 2f, 1f + layer * 2f, (j - 5) * 2f});
        List<float[]> inner = new ArrayList<>();
        for (int j = 1; j < l - 1; j++)
            for (int i = 1; i < w - 1; i++)
                inner.add(new float[]{(i - 4) * 2f, 3f, (j - 5) * 2f});
        inner.sort((a, b) -> Float.compare(a[0] * a[0] + a[2] * a[2], b[0] * b[0] + b[2] * b[2]));
        for (float[] p : inner) {
            if (pts.size() >= N) break;
            pts.add(p);
        }
        if (pts.size() != N) throw new IllegalStateException("boat cubes " + pts.size());

        Integer[] order = new Integer[N];
        for (int i = 0; i < N; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> {
            int c = Float.compare(hy[a], hy[b]);
            if (c != 0) return c;
            c = Float.compare(hx[a], hx[b]);
            return c != 0 ? c : Float.compare(hz[a], hz[b]);
        });
        pts.sort((a, b) -> {
            int c = Float.compare(a[1], b[1]);
            if (c != 0) return c;
            c = Float.compare(a[0], b[0]);
            return c != 0 ? c : Float.compare(a[2], b[2]);
        });
        for (int k = 0; k < N; k++) {
            float[] p = pts.get(k);
            int i = order[k];
            bx[i] = p[0];
            by[i] = p[1];
            bz[i] = p[2];
        }
    }
}
