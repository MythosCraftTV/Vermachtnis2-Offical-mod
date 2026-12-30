package de.threelives;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ThreeLivesMod implements ModInitializer {
    public static final String MOD_ID = "three_lives";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    public static MinecraftServer SERVER;

    @Override
    public void onInitialize() {
        ModConfig.load();
        DataStore.load();

        ServerLifecycleEvents.SERVER_STARTED.register(s -> SERVER = s);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> DataStore.save());

        // Schaden: Downed = unverwundbar, PvP = Kampf-Tag
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer victim)) return true;
            if (DownedManager.isDowned(victim)) return false;
            if (source.getEntity() instanceof ServerPlayer attacker && attacker != victim) {
                if (!DuelManager.areDueling(attacker, victim)) {
                    CombatManager.tag(attacker);
                    CombatManager.tag(victim);
                }
            }
            return true;
        });

        // Tod abfangen -> Downed-State
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer p)) return true;
            return DownedManager.onDeath(p, source);
        });

        // Wiederbeleben: Sneaken + Rechtsklick halten
        UseEntityCallback.EVENT.register((player, world, hand, target, hit) -> {
            if (world.isClientSide() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (player instanceof ServerPlayer reviver && target instanceof ServerPlayer downed
                    && reviver.isShiftKeyDown() && DownedManager.isDowned(downed)) {
                DownedManager.reviveInteract(reviver, downed);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            SERVER = server;
            DataStore.getOrCreate(handler.player);
            DataStore.save();
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                DownedManager.onDisconnect(handler.player));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            SERVER = server;
            DownedManager.tick(server);
            DuelManager.tick(server);
            if (server.getTickCount() % 10 == 0) HudManager.tick(server);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) ->
                ModCommands.register(dispatcher));

        LOG.info("Three Lives geladen.");
    }
}
