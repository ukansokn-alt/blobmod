package dev.blobmod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;

public final class BlobManager {
    private static final Map<UUID, BlobState> STATES = new HashMap<>();

    private BlobManager() {}

    public static BlobState getOrCreate(AbstractClientPlayerEntity e) {
        BlobState s = STATES.get(e.getUuid());
        if (s == null || s.entityId != e.getId()) {
            s = new BlobState(e.getId());
            STATES.put(e.getUuid(), s);
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.world != null) s.tick(mc.world, e, e == mc.player); // first tick = snap to pose
        }
        return s;
    }

    public static void tick(ClientWorld w, AbstractClientPlayerEntity e, boolean local) {
        getOrCreate(e).tick(w, e, local);
    }

    public static void prune(ClientWorld w) {
        STATES.keySet().removeIf(id -> w.getPlayerByUuid(id) == null);
    }

    public static void clear() {
        STATES.clear();
    }
}
