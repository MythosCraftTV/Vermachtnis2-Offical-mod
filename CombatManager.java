package de.threelives;

import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class CombatManager {
    private static final Map<UUID, Long> COMBAT_UNTIL = new HashMap<>();

    public static void tag(ServerPlayer p) {
        COMBAT_UNTIL.put(p.getUUID(), System.currentTimeMillis() + ModConfig.get().combatSeconds * 1000L);
    }

    public static boolean inCombat(UUID id) {
        Long until = COMBAT_UNTIL.get(id);
        if (until == null) return false;
        if (until < System.currentTimeMillis()) { COMBAT_UNTIL.remove(id); return false; }
        return true;
    }

    public static int secondsLeft(UUID id) {
        Long until = COMBAT_UNTIL.get(id);
        if (until == null) return 0;
        return (int) Math.max(0, Math.ceil((until - System.currentTimeMillis()) / 1000.0));
    }

    public static void clear(UUID id) { COMBAT_UNTIL.remove(id); }
}
