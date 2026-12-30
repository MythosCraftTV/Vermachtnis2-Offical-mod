package de.threelives;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class DuelManager {
    public record Request(UUID challenger, long expiresMs) {}
    private static final Map<UUID, Request> REQUESTS = new HashMap<>(); // Ziel -> Anfrage
    private static final Map<UUID, UUID> ACTIVE = new HashMap<>();      // beidseitig

    public static boolean inDuel(UUID id) { return ACTIVE.containsKey(id); }
    public static UUID opponent(UUID id) { return ACTIVE.get(id); }
    public static boolean areDueling(ServerPlayer a, ServerPlayer b) { return b.getUUID().equals(ACTIVE.get(a.getUUID())); }
    public static Request request(UUID target) { return REQUESTS.get(target); }

    public static String challenge(ServerPlayer from, ServerPlayer to) {
        ModConfig c = ModConfig.get();
        if (from == to) return "Du kannst dich nicht selbst herausfordern.";
        if (inDuel(from.getUUID()) || inDuel(to.getUUID())) return "Einer von euch ist bereits in einem Duell.";
        if (DataStore.getOrCreate(from).duelChallengesUsed >= c.maxDuelChallenges)
            return "Du hast alle " + c.maxDuelChallenges + " Duell-Herausforderungen verbraucht.";
        REQUESTS.put(to.getUUID(), new Request(from.getUUID(), System.currentTimeMillis() + c.duelRequestTimeoutSeconds * 1000L));
        to.sendSystemMessage(Component.literal(from.getGameProfile().name() + " fordert dich zum Duell heraus! /duell annehmen oder /duell ablehnen ("
                + c.duelRequestTimeoutSeconds + " sec)").withStyle(ChatFormatting.GOLD));
        return null;
    }

    public static String accept(MinecraftServer server, ServerPlayer target) {
        Request r = REQUESTS.remove(target.getUUID());
        if (r == null || r.expiresMs() < System.currentTimeMillis()) return "Du hast keine offene Duell-Anfrage.";
        ServerPlayer challenger = server.getPlayerList().getPlayer(r.challenger());
        if (challenger == null) return "Der Herausforderer ist nicht online.";
        if (inDuel(challenger.getUUID()) || inDuel(target.getUUID())) return "Einer von euch ist bereits in einem Duell.";
        DataStore.getOrCreate(challenger).duelChallengesUsed++;
        DataStore.save();
        ACTIVE.put(challenger.getUUID(), target.getUUID());
        ACTIVE.put(target.getUUID(), challenger.getUUID());
        CombatManager.clear(challenger.getUUID());
        CombatManager.clear(target.getUUID());
        server.getPlayerList().broadcastSystemMessage(Component.literal("Duell gestartet: "
                + challenger.getGameProfile().name() + " vs. " + target.getGameProfile().name()).withStyle(ChatFormatting.GOLD), false);
        return null;
    }

    public static boolean deny(MinecraftServer server, ServerPlayer target) {
        Request r = REQUESTS.remove(target.getUUID());
        if (r == null) return false;
        ServerPlayer ch = server.getPlayerList().getPlayer(r.challenger());
        if (ch != null) ch.sendSystemMessage(Component.literal(target.getGameProfile().name() + " hat dein Duell abgelehnt.").withStyle(ChatFormatting.GRAY));
        return true;
    }

    public static void endDuel(MinecraftServer server, UUID id, String reason) {
        UUID other = ACTIVE.remove(id);
        if (other != null) ACTIVE.remove(other);
        server.getPlayerList().broadcastSystemMessage(Component.literal("Duell beendet: " + reason).withStyle(ChatFormatting.GOLD), false);
    }

    public static void tick(MinecraftServer server) {
        long now = System.currentTimeMillis();
        REQUESTS.entrySet().removeIf(e -> e.getValue().expiresMs() < now);
    }
}
