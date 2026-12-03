package dev.blobmod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class BlobClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("blobmod");
    public static volatile boolean enabled = true;

    // ---- tuning ----
    private static final int MAX_CLIMB_TICKS = 140;   // ~7 s of grip, resets on ground
    private static final double CLIMB_SPEED = 0.17;   // blocks per tick
    private static final double BOAT_MAX_SPEED = 0.32;

    private static KeyBinding toggleKey, scatterKey;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.blobmod.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.blobmod"));
        scatterKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.blobmod.scatter", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.blobmod"));
        ClientTickEvents.END_CLIENT_TICK.register(BlobClient::onTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> BlobManager.clear());
    }

    public static void fail(Throwable t) {
        if (!enabled) return;
        enabled = false;
        LOG.error("BlobMod hit an error and switched itself off (press H to try again)", t);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal("[BlobMod] error, switched off. See latest.log. H = retry"), false);
        }
    }

    private static void onTick(MinecraftClient mc) {
        while (toggleKey.wasPressed()) {
            enabled = !enabled;
            if (mc.player != null) {
                mc.player.sendMessage(Text.translatable(enabled ? "msg.blobmod.on" : "msg.blobmod.off"), true);
            }
        }
        ClientWorld w = mc.world;
        ClientPlayerEntity me = mc.player;
        if (w == null || me == null) {
            BlobManager.clear();
            return;
        }
        if (!enabled || mc.isPaused()) return;
        try {
            BlobState mine = BlobManager.getOrCreate(me);
            while (scatterKey.wasPressed()) mine.burst(0.8f);
            localMovement(mc, me, mine);
            for (AbstractClientPlayerEntity p : w.getPlayers()) {
                BlobManager.tick(w, p, p == me);
            }
            BlobManager.prune(w);
        } catch (Throwable t) {
            fail(t);
        }
    }

    /** Gameplay part: only for the local player (movement is client-authoritative in vanilla). */
    private static void localMovement(MinecraftClient mc, ClientPlayerEntity p, BlobState s) {
        if (p.isSpectator() || p.getAbilities().flying || p.isFallFlying() || p.hasVehicle()) {
            s.climbing = false;
            return;
        }
        if (p.isOnGround() || p.isTouchingWater()) s.climbTicks = 0;

        if (s.boat) { // swim like a boat: floats, a bit faster
            s.climbing = false;
            Vec3d v = p.getVelocity();
            double hx = v.x, hz = v.z;
            if (p.input.movementForward != 0 || p.input.movementSideways != 0) {
                hx *= 1.09;
                hz *= 1.09;
                double sp = Math.sqrt(hx * hx + hz * hz);
                if (sp > BOAT_MAX_SPEED) {
                    hx *= BOAT_MAX_SPEED / sp;
                    hz *= BOAT_MAX_SPEED / sp;
                }
            }
            double vy = v.y;
            if (!p.isSneaking() && s.surfaceDepth > 0.6 && vy < 0.06) vy += 0.02; // buoyancy, sneak = dive
            p.setVelocity(hx, vy, hz);
            return;
        }

        // wall climbing: hold JUMP + FORWARD against a wall; add SNEAK to hang still
        boolean want = mc.options.jumpKey.isPressed() && mc.options.forwardKey.isPressed()
                && p.horizontalCollision && !p.isClimbing() && !p.isInLava()
                && s.climbTicks < MAX_CLIMB_TICKS;
        s.climbing = want;
        if (want) {
            Vec3d v = p.getVelocity();
            p.setVelocity(v.x, p.isSneaking() ? 0.0 : CLIMB_SPEED, v.z);
            p.fallDistance = 0f;
            s.climbTicks++;
        }
    }
}
