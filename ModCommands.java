package de.threelives;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.function.Predicate;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public class ModCommands {
    // Falls dies nicht kompiliert: hier die OP-Prüfung deiner Version eintragen
    private static final Predicate<CommandSourceStack> OP = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);

    private static void ok(CommandSourceStack s, String msg) {
        s.sendSuccess(() -> Component.literal(msg).withStyle(ChatFormatting.GREEN), false);
    }
    private static int fail(CommandSourceStack s, String msg) {
        s.sendFailure(Component.literal(msg));
        return 0;
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {

        // /threelives ...
        d.register(literal("threelives")
                .then(literal("reload").requires(OP).executes(ctx -> {
                    ModConfig.load(); DataStore.load();
                    ok(ctx.getSource(), "Three Lives Config neu geladen.");
                    return 1;
                }))
                .then(literal("info").then(argument("spieler", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer t = EntityArgument.getPlayer(ctx, "spieler");
                    var data = DataStore.getOrCreate(t);
                    UUID b = DataStore.getBounty(t.getUUID());
                    ok(ctx.getSource(), t.getGameProfile().name() + ": " + data.lives + " Leben, Kampf: "
                            + (CombatManager.inCombat(t.getUUID()) ? CombatManager.secondsLeft(t.getUUID()) + " sec" : "nein")
                            + ", Am Boden: " + (DownedManager.isDowned(t) ? "ja" : "nein")
                            + ", Duelle genutzt: " + data.duelChallengesUsed
                            + ", Kopfgeld: " + (b == null ? "-" : nameOf(b)));
                    return 1;
                })))
                .then(literal("reset").requires(OP).then(argument("spieler", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer t = EntityArgument.getPlayer(ctx, "spieler");
                    var data = DataStore.getOrCreate(t);
                    data.lives = ModConfig.get().startLives;
                    data.duelChallengesUsed = 0;
                    DataStore.save();
                    ok(ctx.getSource(), t.getGameProfile().name() + " wurde zurückgesetzt.");
                    return 1;
                })))
                .then(literal("unban").requires(OP).then(argument("name", StringArgumentType.word()).executes(ctx -> {
                    String name = StringArgumentType.getString(ctx, "name");
                    UUID id = DataStore.findByName(name);
                    if (id == null) return fail(ctx.getSource(), "Spieler unbekannt.");
                    var data = DataStore.get(id);
                    boolean un = LifeManager.unban(ctx.getSource().getServer(), id, data.name);
                    data.lives = ModConfig.get().startLives;
                    DataStore.save();
                    ok(ctx.getSource(), data.name + (un ? " entbannt" : " war nicht gebannt") + " und hat wieder " + data.lives + " Leben.");
                    return 1;
                })))
                .then(literal("revive").requires(OP).then(argument("spieler", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer t = EntityArgument.getPlayer(ctx, "spieler");
                    if (!DownedManager.isDowned(t)) return fail(ctx.getSource(), "Spieler liegt nicht am Boden.");
                    DownedManager.revive(t);
                    ok(ctx.getSource(), t.getGameProfile().name() + " wiederbelebt.");
                    return 1;
                })))
                .then(literal("uncombat").requires(OP).then(argument("spieler", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer t = EntityArgument.getPlayer(ctx, "spieler");
                    CombatManager.clear(t.getUUID());
                    ok(ctx.getSource(), "Kampf-Status von " + t.getGameProfile().name() + " entfernt.");
                    return 1;
                })))
        );

        // /heart
        d.register(literal("heart")
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    ok(ctx.getSource(), "Du hast " + DataStore.getOrCreate(p).lives + " Leben.");
                    return 1;
                })
                .then(argument("spieler", EntityArgument.player()).requires(OP)
                        .executes(ctx -> {
                            ServerPlayer t = EntityArgument.getPlayer(ctx, "spieler");
                            ok(ctx.getSource(), t.getGameProfile().name() + " hat " + DataStore.getOrCreate(t).lives + " Leben.");
                            return 1;
                        })
                        .then(argument("anzahl", IntegerArgumentType.integer(0)).executes(ctx -> {
                            ServerPlayer t = EntityArgument.getPlayer(ctx, "spieler");
                            int n = IntegerArgumentType.getInteger(ctx, "anzahl");
                            String name = t.getGameProfile().name();
                            LifeManager.setLives(ctx.getSource().getServer(), t, n);
                            ok(ctx.getSource(), name + " hat jetzt " + DataStore.get(t.getUUID()).lives + " Leben.");
                            return 1;
                        }))));

        // /bleedout
        d.register(literal("bleedout").executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            if (!DownedManager.isDowned(p)) return fail(ctx.getSource(), "Du liegst nicht am Boden.");
            DownedManager.finalDeath(p);
            return 1;
        }));

        // /kampf
        d.register(literal("kampf").executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            ok(ctx.getSource(), CombatManager.inCombat(p.getUUID())
                    ? "Du bist im Kampf: noch " + CombatManager.secondsLeft(p.getUUID()) + " sec"
                    : "Du bist nicht im Kampf.");
            return 1;
        }));

        // /revive abbrechen
        d.register(literal("reviveabbruch").executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            if (!DownedManager.cancelRevive(p.getUUID())) return fail(ctx.getSource(), "Du belebst niemanden wieder.");
            ok(ctx.getSource(), "Wiederbelebung abgebrochen.");
            return 1;
        }));

        // /kopfgeld
        d.register(literal("kopfgeld")
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    UUID b = DataStore.getBounty(p.getUUID());
                    ok(ctx.getSource(), b == null ? "Du hast kein Kopfgeld." : "Dein Kopfgeld: " + nameOf(b));
                    return 1;
                })
                .then(literal("set").requires(OP)
                        .then(argument("betrachter", EntityArgument.player())
                                .then(argument("ziel", EntityArgument.player()).executes(ctx -> {
                                    ServerPlayer v = EntityArgument.getPlayer(ctx, "betrachter");
                                    ServerPlayer t = EntityArgument.getPlayer(ctx, "ziel");
                                    if (v == t) return fail(ctx.getSource(), "Betrachter und Ziel dürfen nicht gleich sein.");
                                    DataStore.getOrCreate(t);
                                    DataStore.DATA.bounties.put(v.getUUID().toString(), t.getUUID().toString());
                                    DataStore.save();
                                    ok(ctx.getSource(), v.getGameProfile().name() + " hat jetzt Kopfgeld auf " + t.getGameProfile().name());
                                    return 1;
                                }))))
                .then(literal("remove").requires(OP)
                        .then(argument("betrachter", EntityArgument.player()).executes(ctx -> {
                            ServerPlayer v = EntityArgument.getPlayer(ctx, "betrachter");
                            DataStore.DATA.bounties.remove(v.getUUID().toString());
                            DataStore.save();
                            ok(ctx.getSource(), "Kopfgeld von " + v.getGameProfile().name() + " entfernt.");
                            return 1;
                        })))
                .then(literal("list").requires(OP).executes(ctx -> {
                    if (DataStore.DATA.bounties.isEmpty()) { ok(ctx.getSource(), "Keine Kopfgelder."); return 1; }
                    DataStore.DATA.bounties.forEach((v, t) ->
                            ok(ctx.getSource(), nameOf(UUID.fromString(v)) + " -> " + nameOf(UUID.fromString(t))));
                    return 1;
                }))
                .then(literal("reset").requires(OP).executes(ctx -> {
                    DataStore.DATA.bounties.clear();
                    DataStore.save();
                    ok(ctx.getSource(), "Alle Kopfgelder gelöscht.");
                    return 1;
                })));

        // /duell
        d.register(literal("duell")
                .then(literal("annehmen").executes(ctx -> {
                    String err = DuelManager.accept(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException());
                    return err == null ? 1 : fail(ctx.getSource(), err);
                }))
                .then(literal("ablehnen").executes(ctx -> {
                    if (!DuelManager.deny(ctx.getSource().getServer(), ctx.getSource().getPlayerOrException()))
                        return fail(ctx.getSource(), "Keine offene Anfrage.");
                    ok(ctx.getSource(), "Duell abgelehnt.");
                    return 1;
                }))
                .then(literal("status").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    var data = DataStore.getOrCreate(p);
                    UUID opp = DuelManager.opponent(p.getUUID());
                    ok(ctx.getSource(), "Herausforderungen: " + data.duelChallengesUsed + "/" + ModConfig.get().maxDuelChallenges
                            + (opp != null ? " | Aktives Duell gegen " + nameOf(opp) : " | Kein aktives Duell"));
                    return 1;
                }))
                .then(argument("spieler", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    ServerPlayer t = EntityArgument.getPlayer(ctx, "spieler");
                    String err = DuelManager.challenge(p, t);
                    if (err != null) return fail(ctx.getSource(), err);
                    ok(ctx.getSource(), "Duell-Anfrage an " + t.getGameProfile().name() + " gesendet.");
                    return 1;
                })));
    }

    private static String nameOf(UUID id) {
        var d = DataStore.get(id);
        return d == null || d.name.isEmpty() ? id.toString() : d.name;
    }
}
