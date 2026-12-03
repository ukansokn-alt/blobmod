package dev.blobmod;

import java.util.Random;
import net.minecraft.block.BlockState;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;

/** Jelly-cube simulation of one player. Client side only, no packets needed. */
public final class BlobState {
    static final int N = BlobLayout.N;
    public static final float PX = 0.9375f / 16f;     // one skin pixel in blocks

    // ---- tuning ----
    private static final int REFORM_TICKS = 24;       // how long cubes take to gather back
    private static final double FOLLOW = 0.78;        // how much cubes follow player movement for free
    private static final float SCATTER_FALL_SPEED = 0.62f; // ~3 blocks of fall
    private static final float SQUASH_FALL_SPEED = 0.30f;  // ~1 block of fall
    private static final double HALF_B = 0.057;

    private static final int MODE_HUMAN = 0, MODE_BOAT = 1, MODE_WALL = 2;
    private static final BlockPos.Mutable MUT = new BlockPos.Mutable();

    final int entityId;
    final double[] x = new double[N], y = new double[N], z = new double[N];
    final double[] ox = new double[N], oy = new double[N], oz = new double[N]; // previous tick (for lerp)
    private final float[] vx = new float[N], vy = new float[N], vz = new float[N];
    private final Random rng = new Random();

    private boolean needSnap = true, wasGround = true, wasDead;
    private double lastX, lastY, lastZ, lastDy;
    private int lastHurt, free, reform, waterTicks, climbHold;
    private float squash;

    boolean boat, climbing;   // climbing is written by BlobClient for the local player
    int climbTicks;
    double surfaceDepth;

    // pose parameters of the current tick
    private int mode;
    private double baseX, baseY, baseZ, tX, tY, tZ;
    private float cosY, sinY, hScale, sy, sxz, lean, boatLift;

    BlobState(int entityId) {
        this.entityId = entityId;
    }

    /** Burst the cubes apart. mag 0.25..1.3, ticks = free-flight time before they gather back. */
    public void scatter(float mag, int ticks) {
        mag = MathHelper.clamp(mag, 0.25f, 1.3f);
        free = Math.max(free, ticks);
        reform = 0;
        for (int i = 0; i < N; i++) {
            vx[i] += (rng.nextFloat() - 0.5f) * mag * 1.1f;
            vy[i] += 0.10f + rng.nextFloat() * mag * 0.6f;
            vz[i] += (rng.nextFloat() - 0.5f) * mag * 1.1f;
        }
    }

    public void burst(float mag) {
        scatter(mag, 12 + (int) (mag * 14f));
    }

    void tick(ClientWorld w, AbstractClientPlayerEntity e, boolean local) {
        System.arraycopy(x, 0, ox, 0, N);
        System.arraycopy(y, 0, oy, 0, N);
        System.arraycopy(z, 0, oz, 0, N);

        final double ex = e.getX(), ey = e.getY(), ez = e.getZ();
        boolean snap = needSnap;
        if (snap) { lastX = ex; lastY = ey; lastZ = ez; lastDy = 0; }
        final double dx = ex - lastX, dy = ey - lastY, dz = ez - lastZ;
        final double prevDy = lastDy;
        lastX = ex; lastY = ey; lastZ = ez; lastDy = dy;
        if (dx * dx + dy * dy + dz * dz > 16.0) snap = true; // teleport

        final boolean ground = e.isOnGround();
        final boolean dead = e.isDead();
        final double fh = e.getFluidHeight(FluidTags.WATER);
        surfaceDepth = fh;

        // ---- water -> boat (with hysteresis so it doesn't flicker) ----
        boolean wet = e.isTouchingWater() && fh > 0.15;
        waterTicks = wet ? Math.min(waterTicks + 1, 8) : Math.max(waterTicks - 1, 0);
        if (!boat && waterTicks >= 3) {
            boat = true;
            if (!snap) scatter(0.35f, 3);
        } else if (boat && waterTicks == 0) {
            boat = false;
            if (!snap) scatter(0.3f, 3);
        }

        // ---- climbing (remote players: guess; local player: set by BlobClient) ----
        if (!local) {
            if (!ground && dy > 0.05 && !boat && wallAhead(w, e)) climbHold = 4;
            else if (climbHold > 0) climbHold--;
            climbing = climbHold > 0;
        }

        // ---- events ----
        if (!snap && ground && !wasGround && !boat) {
            float impact = (float) -Math.min(dy, prevDy);
            if (impact > SQUASH_FALL_SPEED) {
                squash = Math.min(1f, (impact - 0.2f) * 1.5f);
                w.playSound(ex, ey, ez, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.PLAYERS,
                        0.5f + squash * 0.4f, 0.8f + rng.nextFloat() * 0.3f, false);
            }
            if (impact > SCATTER_FALL_SPEED) {
                scatter(impact, 12 + (int) (Math.min(impact, 1.3f) * 14f));
            }
        }
        wasGround = ground;

        int ht = e.hurtTime;
        if (!snap && ht > 0 && lastHurt == 0 && free == 0 && !dead) scatter(0.28f, 3);
        lastHurt = ht;

        if (dead) {
            if (!wasDead && !snap) scatter(1.2f, 30);
            if (free < 6) free = 6; // stay scattered while dead
        }
        wasDead = dead;

        // ---- pose parameters ----
        double yr = Math.toRadians(e.bodyYaw);
        cosY = (float) Math.cos(yr);
        sinY = (float) Math.sin(yr);
        baseX = ex; baseY = ey; baseZ = ez;
        hScale = MathHelper.clamp(e.getHeight() / 1.8f, 0.3f, 1f);
        float stretch = ground ? 0f : MathHelper.clamp((float) (-dy) * 0.35f, -0.12f, 0.3f);
        sy = 1f + stretch - squash * 0.35f;
        sxz = 1f - stretch * 0.5f + squash * 0.25f;
        squash *= 0.86f;
        if (squash < 0.01f) squash = 0f;
        lean = e.isSprinting() ? 0.14f : 0.02f;
        boatLift = (float) Math.max(0.0, fh - 0.12) + (float) Math.sin(e.age * 0.25) * 0.025f;
        mode = boat ? MODE_BOAT : (climbing ? MODE_WALL : MODE_HUMAN);

        // ---- snap (first tick / teleport) ----
        if (snap) {
            for (int i = 0; i < N; i++) {
                computeTarget(i);
                x[i] = ox[i] = tX;
                y[i] = oy[i] = tY;
                z[i] = oz[i] = tZ;
                vx[i] = vy[i] = vz[i] = 0f;
            }
            needSnap = false;
            free = 0;
            reform = 0;
            return;
        }

        // ---- simulation ----
        if (free > 0) {
            boolean last = --free == 0;
            for (int i = 0; i < N; i++) moveFree(w, i);
            if (last) reform = REFORM_TICKS;
        } else {
            float k, d;
            if (reform > 0) {
                float t = 1f - reform / (float) REFORM_TICKS;
                k = 0.05f + 0.37f * t * t;
                d = 0.80f - 0.25f * t;
                reform--;
            } else {
                k = 0.42f;
                d = 0.55f;
            }
            boolean tremble = climbing && climbTicks > 100;
            for (int i = 0; i < N; i++) {
                computeTarget(i);
                x[i] += dx * FOLLOW;
                y[i] += dy * FOLLOW;
                z[i] += dz * FOLLOW;
                float nvx = vx[i] * d + (float) (tX - x[i]) * k;
                float nvy = vy[i] * d + (float) (tY - y[i]) * k;
                float nvz = vz[i] * d + (float) (tZ - z[i]) * k;
                if (tremble) {
                    nvx += (rng.nextFloat() - 0.5f) * 0.03f;
                    nvy += (rng.nextFloat() - 0.5f) * 0.03f;
                    nvz += (rng.nextFloat() - 0.5f) * 0.03f;
                }
                vx[i] = MathHelper.clamp(nvx, -1.2f, 1.2f);
                vy[i] = MathHelper.clamp(nvy, -1.2f, 1.2f);
                vz[i] = MathHelper.clamp(nvz, -1.2f, 1.2f);
                x[i] += vx[i];
                y[i] += vy[i];
                z[i] += vz[i];
            }
        }
    }

    /** Home position of cube i for the current mode -> tX/tY/tZ (world coords). */
    private void computeTarget(int i) {
        float lx, ly, lz;
        switch (mode) {
            case MODE_BOAT:
                lx = BlobLayout.bx[i] * PX;
                ly = BlobLayout.by[i] * PX + boatLift;
                lz = BlobLayout.bz[i] * PX;
                break;
            case MODE_WALL: // flat sheet pressed against the wall in front of us
                lx = BlobLayout.hx[i] * PX * 1.35f;
                ly = BlobLayout.hy[i] * PX * hScale;
                lz = BlobLayout.hz[i] * PX * 0.2f + 0.22f;
                break;
            default:
                lx = BlobLayout.hx[i] * PX * sxz;
                ly = BlobLayout.hy[i] * PX * hScale * sy;
                lz = BlobLayout.hz[i] * PX * sxz + ly * lean;
        }
        // left = (cos, sin), forward = (-sin, cos)
        tX = baseX + lx * cosY - lz * sinY;
        tZ = baseZ + lx * sinY + lz * cosY;
        tY = baseY + ly;
    }

    private void moveFree(World w, int i) {
        vy[i] -= 0.05f;
        vx[i] *= 0.985f;
        vz[i] *= 0.985f;
        vy[i] *= 0.99f;

        double nx = x[i] + vx[i];
        if (solidAt(w, nx, y[i], z[i])) vx[i] *= -0.4f; else x[i] = nx;

        double ny = y[i] + vy[i];
        double probe = vy[i] < 0 ? ny - HALF_B : ny + HALF_B;
        if (solidAt(w, x[i], probe, z[i])) {
            if (vy[i] < 0) {
                vy[i] = -vy[i] * 0.45f;
                if (vy[i] < 0.06f) vy[i] = 0f;
                vx[i] *= 0.75f;
                vz[i] *= 0.75f;
            } else {
                vy[i] = 0f;
            }
        } else {
            y[i] = ny;
        }

        double nz = z[i] + vz[i];
        if (solidAt(w, x[i], y[i], nz)) vz[i] *= -0.4f; else z[i] = nz;
    }

    private static boolean wallAhead(World w, AbstractClientPlayerEntity e) {
        double yr = Math.toRadians(e.bodyYaw);
        return solidAt(w, e.getX() - Math.sin(yr) * 0.5, e.getY() + 0.9, e.getZ() + Math.cos(yr) * 0.5);
    }

    static boolean solidAt(World w, double px, double py, double pz) {
        MUT.set(MathHelper.floor(px), MathHelper.floor(py), MathHelper.floor(pz));
        BlockState bs = w.getBlockState(MUT);
        if (bs.isAir()) return false;
        VoxelShape sh = bs.getCollisionShape(w, MUT);
        if (sh.isEmpty()) return false;
        return sh.getBoundingBox().offset(MUT).contains(px, py, pz);
    }
}
