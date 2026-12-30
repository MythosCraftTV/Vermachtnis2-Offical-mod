package de.threelives;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Pose;

import java.util.*;

public class DownedManager {
    public record Downed(boolean inCombat, UUID killer, String killerName, long endTick) {}
    private static class Revive { UUID target; long startTick; long lastTick; }

    private static final Map<UUID, Downed> DOWNED = new HashMap<>();
    private static final Map<UUID, Revive> REVIVES = new HashMap<>();
    private static final Set<UUID> BYPASS = new HashSet<>();

    public static boolean isDowned(ServerPlayer p) { return DOWNED.containsKey(p.getUUID()); }
    public static boolean isDowned(UUID id) { return DOWNED.containsKey(id); }
    public static boolean isReviving(UUID id) { return REVIVES.containsKey(id); }

    /** @return true = Minecraft lässt den Spieler sterben, false = Tod abgefangen */
    public static boolean onDeath(ServerPlayer p, DamageSource source) {
        if (BYPASS.remove(p.getUUID())) return true;
        MinecraftServer server = ThreeLivesMod.SERVER;
        ModConfig c = ModConfig.get();
        ServerPlayer killer = source.getEntity() instanceof ServerPlayer k && k != p ? k : null;

        // Duell: normaler Tod, kein Herzverlust
        if (DuelManager.inDuel(p.getUUID())) {
            DuelManager.endDuel(server, p.getUUID(), p.getGameProfile().name() + " ist gestorben");
            CombatManager.clear(p.getUUID());
            return true;
        }

        boolean inCombat = CombatManager.inCombat(p.getUUID());
        Downed state = new Downed(inCombat,
                killer == null ? null : killer.getUUID(),
                killer == null ? null : killer.getGameProfile().name(),
                server.getTickCount() + c.bleedoutSeconds * 20L);

        // Void: sofort endgültig
        ServerLevel level = (ServerLevel) p.level();
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD) || p.getY() < level.getMinY() - c.voidThreshold) {
            boolean loss = applyKillRules(p, state);
            CombatManager.clear(p.getUUID());
            if (loss) server.execute(() -> LifeManager.removeLife(server, p));
            return true;
        }

        DOWNED.put(p.getUUID(), state);
        p.setHealth(1.0f);
        p.setForcedPose(Pose.SWIMMING);
        p.sendSystemMessage(Component.literal("Du liegst am Boden! Ein Mitspieler kann dich wiederbeleben (Sneaken + Rechtsklick halten). /bleedout zum Aufgeben.")
                .withStyle(ChatFormatting.RED));
        return false;
    }

    /** Kopfgeld + Chat-Meldung. @return true wenn ein Herz verloren geht */
    private static boolean applyKillRules(ServerPlayer p, Downed s) {
        MinecraftServer server = ThreeLivesMod.SERVER;
        boolean loss = s.inCombat();
        if (s.killer() != null) {
            UUID killerBounty = DataStore.getBounty(s.killer());
            if (p.getUUID().equals(killerBounty)) {
                DataStore.DATA.bounties.remove(s.killer().toString());
                ServerPlayer k = server.getPlayerList().getPlayer(s.killer());
                if (k != null) {
                    if (ModConfig.get().bountyGivesExtraLife) LifeManager.addLife(k);
                    LifeManager.showBountyHeart(k);
                    k.sendSystemMessage(Component.literal("Kopfgeld erfüllt! Du erhältst ein Extra-Herz.").withStyle(ChatFormatting.GOLD));
                }
            }
            UUID ownBounty = DataStore.getBounty(p.getUUID());
            if (s.killer().equals(ownBounty)) {
                DataStore.DATA.bounties.remove(p.getUUID().toString());
                loss = false; // Tod durch eigenes Kopfgeld-Ziel: kein Verlust
            }
            DataStore.save();
        }
        if (loss) {
            String msg = s.killer() != null
                    ? ModConfig.get().combatDeathMessage.replace("%killer%", s.killerName())
                    : ModConfig.get().combatDeathNoKiller;
            msg = msg.replace("%victim%", p.getGameProfile().name());
            server.getPlayerList().broadcastSystemMessage(Component.literal(msg).withStyle(ChatFormatting.RED), false);
        }
        return loss;
    }

    public static void finalDeath(ServerPlayer p) {
        Downed s = DOWNED.remove(p.getUUID());
        if (s == null) return;
        MinecraftServer server = ThreeLivesMod.SERVER;
        p.setForcedPose(null);
        boolean loss = applyKillRules(p, s);
        CombatManager.clear(p.getUUID());
        BYPASS.add(p.getUUID());
        p.kill((ServerLevel) p.level());
        if (loss) LifeManager.removeLife(server, p);
    }

    public static void revive(ServerPlayer p) {
        if (DOWNED.remove(p.getUUID()) == null) return;
        p.setForcedPose(null);
        p.setHealth(Math.max(0.5f, ModConfig.get().reviveHealth));
        p.sendSystemMessage(Component.literal("Du wurdest wiederbelebt!").withStyle(ChatFormatting.GREEN));
    }

    public static void reviveInteract(ServerPlayer reviver, ServerPlayer target) {
        long now = ThreeLivesMod.SERVER.getTickCount();
        Revive r = REVIVES.get(reviver.getUUID());
        if (r == null || !r.target.equals(target.getUUID()) || now - r.lastTick > 8) {
            r = new Revive();
            r.target = target.getUUID();
            r.startTick = now;
            REVIVES.put(reviver.getUUID(), r);
        }
        r.lastTick = now;
    }

    public static boolean cancelRevive(UUID reviver) { return REVIVES.remove(reviver) != null; }

    public static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        ModConfig c = ModConfig.get();

        // Wiederbelebungen
        Iterator<Map.Entry<UUID, Revive>> it = REVIVES.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            ServerPlayer reviver = server.getPlayerList().getPlayer(e.getKey());
            ServerPlayer target = server.getPlayerList().getPlayer(e.getValue().target);
            Revive r = e.getValue();
            if (reviver == null || target == null || !isDowned(target) || !reviver.isShiftKeyDown()
                    || now - r.lastTick > 8 || reviver.distanceTo(target) > c.reviveRange) {
                it.remove();
                continue;
            }
            long need = c.reviveSeconds * 20L;
            long done = now - r.startTick;
            int pct = (int) Math.min(100, done * 100 / need);
            reviver.connection.send(new ClientboundSetActionBarTextPacket(
                    Component.literal("Wiederbelebe " + target.getGameProfile().name() + "... " + pct + "%").withStyle(ChatFormatting.GREEN)));
            if (done >= need) {
                revive(target);
                it.remove();
            }
        }

        // Downed-Spieler
        for (UUID id : new ArrayList<>(DOWNED.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            Downed s = DOWNED.get(id);
            if (p == null) { DOWNED.remove(id); continue; }
            p.setForcedPose(Pose.SWIMMING);
            p.setDeltaMovement(0, p.getDeltaMovement().y, 0);
            long left = (s.endTick() - now) / 20;
            if (now >= s.endTick()) { finalDeath(p); continue; }
            if (now % 10 == 0)
                p.connection.send(new ClientboundSetActionBarTextPacket(
                        Component.literal("Am Boden - noch " + left + " sec  |  /bleedout").withStyle(ChatFormatting.RED)));
        }
    }

    public static void onDisconnect(ServerPlayer p) {
        MinecraftServer server = ThreeLivesMod.SERVER;
        REVIVES.remove(p.getUUID());
        if (isDowned(p)) { finalDeath(p); return; }
        if (DuelManager.inDuel(p.getUUID())) {
            DuelManager.endDuel(server, p.getUUID(), p.getGameProfile().name() + " hat das Spiel verlassen");
            return;
        }
        if (CombatManager.inCombat(p.getUUID())) {
            CombatManager.clear(p.getUUID());
            server.getPlayerList().broadcastSystemMessage(Component.literal(
                    ModConfig.get().combatLogMessage.replace("%victim%", p.getGameProfile().name())).withStyle(ChatFormatting.RED), false);
            BYPASS.add(p.getUUID());
            p.kill((ServerLevel) p.level());
            LifeManager.removeLife(server, p);
        }
    }
}
