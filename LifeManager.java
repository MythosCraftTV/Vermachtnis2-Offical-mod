package de.threelives;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserBanListEntry;

import java.util.UUID;

public class LifeManager {

    public static void removeLife(MinecraftServer server, ServerPlayer p) {
        DataStore.PlayerData d = DataStore.getOrCreate(p);
        d.lives = Math.max(0, d.lives - 1);
        DataStore.save();
        if (d.lives <= 0) ban(server, p.getUUID(), d.name);
    }

    public static void setLives(MinecraftServer server, ServerPlayer p, int lives) {
        DataStore.PlayerData d = DataStore.getOrCreate(p);
        d.lives = Math.max(0, Math.min(lives, ModConfig.get().maxLives));
        DataStore.save();
        if (d.lives <= 0) ban(server, p.getUUID(), d.name);
    }

    public static void addLife(ServerPlayer p) {
        DataStore.PlayerData d = DataStore.getOrCreate(p);
        d.lives = Math.min(d.lives + 1, ModConfig.get().maxLives);
        DataStore.save();
    }

    public static void ban(MinecraftServer server, UUID id, String name) {
        String msg = ModConfig.get().banMessage;
        server.getPlayerList().getBans().add(
                new UserBanListEntry(new NameAndId(id, name), null, "ThreeLives", null, msg));
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) online.connection.disconnect(Component.literal(msg));
    }

    public static boolean unban(MinecraftServer server, UUID id, String name) {
        var bans = server.getPlayerList().getBans();
        NameAndId key = new NameAndId(id, name);
        if (!bans.isBanned(key)) return false;
        bans.remove(key);
        return true;
    }

    public static void showBountyHeart(ServerPlayer p) {
        ModConfig c = ModConfig.get();
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, c.bountyTitleSeconds * 20, 20));
        p.connection.send(new ClientboundSetTitleTextPacket(
                Component.literal(c.bountyTitleSymbol).withStyle(ChatFormatting.RED, ChatFormatting.BOLD)));
    }
}
