package dev.blobmod;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

public final class BlobRender {
    private static final float HALF = BlobState.PX * 0.97f;

    private static final int[][][] FACES = {
        {{1, -1, -1}, {1, 1, -1}, {1, 1, 1}, {1, -1, 1}},
        {{-1, -1, 1}, {-1, 1, 1}, {-1, 1, -1}, {-1, -1, -1}},
        {{-1, 1, -1}, {-1, 1, 1}, {1, 1, 1}, {1, 1, -1}},
        {{-1, -1, 1}, {-1, -1, -1}, {1, -1, -1}, {1, -1, 1}},
        {{-1, -1, 1}, {1, -1, 1}, {1, 1, 1}, {-1, 1, 1}},
        {{1, -1, -1}, {-1, -1, -1}, {-1, 1, -1}, {1, 1, -1}}
    };
    private static final int[][] NORMALS = {
        {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
    };

    private BlobRender() {}

    /** @return false if something went wrong and vanilla rendering should take over. */
    public static boolean draw(AbstractClientPlayerEntity e, float td, MatrixStack ms,
                               VertexConsumerProvider vcp, int light) {
        try {
            if (e.isInvisible() || e.isSpectator()) return true; // draw nothing, like vanilla
            BlobState s = BlobManager.getOrCreate(e);

            VertexConsumer vc = vcp.getBuffer(RenderLayer.getEntityCutoutNoCull(e.getSkinTexture()));
            MatrixStack.Entry en = ms.peek();
            Matrix4f pm = en.getPositionMatrix();
            Matrix3f nm = en.getNormalMatrix();
            int overlay = LivingEntityRenderer.getOverlay(e, 0f);

            double ex = MathHelper.lerp(td, e.prevX, e.getX());
            double ey = MathHelper.lerp(td, e.prevY, e.getY());
            double ez = MathHelper.lerp(td, e.prevZ, e.getZ());
            double yr = Math.toRadians(MathHelper.lerpAngleDegrees(td, e.prevBodyYaw, e.bodyYaw));
            float c = (float) Math.cos(yr), sn = (float) Math.sin(yr);

            for (int i = 0; i < BlobState.N; i++) {
                float cx = (float) (MathHelper.lerp(td, s.ox[i], s.x[i]) - ex);
                float cy = (float) (MathHelper.lerp(td, s.oy[i], s.y[i]) - ey);
                float cz = (float) (MathHelper.lerp(td, s.oz[i], s.z[i]) - ez);
                float u = BlobLayout.u[i], v = BlobLayout.v[i];
                for (int f = 0; f < 6; f++) {
                    int[] nn = NORMALS[f];
                    float nwx = nn[0] * c - nn[2] * sn;
                    float nwy = nn[1];
                    float nwz = nn[0] * sn + nn[2] * c;
                    for (int[] q : FACES[f]) {
                        float lx = q[0] * HALF, ly = q[1] * HALF, lz = q[2] * HALF;
                        vc.vertex(pm, cx + lx * c - lz * sn, cy + ly, cz + lx * sn + lz * c)
                          .color(255, 255, 255, 255)
                          .texture(u, v)
                          .overlay(overlay)
                          .light(light)
                          .normal(nm, nwx, nwy, nwz)
                          .next();
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            BlobClient.fail(t);
            return false;
        }
    }
}
