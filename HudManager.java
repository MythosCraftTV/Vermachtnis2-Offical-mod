package de.threelives;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.UUID;

public class HudManager {

    public static void tick(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            if (DownedManager.isDowned(id) || DownedManager.isReviving(id)) continue;
            p.connection.send(new ClientboundSetActionBarTextPacket(build(p)));
        }
    }

    public static Component build(ServerPlayer p) {
        ModConfig c = ModConfig.get();
        MutableComponent line = Component.empty();

        // Kopfgeld-Kopf (nur wenn festgelegt)
        UUID target = DataStore.getBounty(p.getUUID());
        if (target != null) {
            line.append(Component.object(new PlayerSprite(ResolvableProfile.createUnresolved(target), true)));
            line.append(Component.literal("  "));
        }

        // Kampf-Timer
        if (CombatManager.inCombat(p.getUUID())) {
            line.append(Component.literal(c.combatHud.replace("%sec%",
                    String.valueOf(CombatManager.secondsLeft(p.getUUID())))).withStyle(ChatFormatting.RED));
            line.append(Component.literal("  "));
        }

        // Herzen
        int lives = DataStore.getOrCreate(p).lives;
        int slots = Math.max(lives, c.startLives);
        for (int i = 0; i < slots; i++) {
            if (i > 0) line.append(Component.literal(" "));
            line.append(i < lives
                    ? Component.literal(c.heartFull).withStyle(ChatFormatting.AQUA)
                    : Component.literal(c.heartEmpty).withStyle(ChatFormatting.DARK_GRAY));
        }
        return line;
    }
}
