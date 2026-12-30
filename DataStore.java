package de.threelives;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class DataStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("three_lives.json");

    public static class PlayerData {
        public String name = "";
        public int lives;
        public int duelChallengesUsed = 0;
    }

    public static class Root {
        public Map<String, PlayerData> players = new HashMap<>();
        public Map<String, String> bounties = new HashMap<>(); // Betrachter-UUID -> Ziel-UUID
    }

    public static Root DATA = new Root();

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                DATA = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), Root.class);
                if (DATA == null) DATA = new Root();
                if (DATA.players == null) DATA.players = new HashMap<>();
                if (DATA.bounties == null) DATA.bounties = new HashMap<>();
            }
        } catch (Exception e) {
            ThreeLivesMod.LOG.error("three_lives.json konnte nicht geladen werden", e);
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(DATA), StandardCharsets.UTF_8);
        } catch (Exception e) {
            ThreeLivesMod.LOG.error("three_lives.json konnte nicht gespeichert werden", e);
        }
    }

    public static PlayerData getOrCreate(ServerPlayer p) {
        PlayerData d = DATA.players.computeIfAbsent(p.getUUID().toString(), k -> {
            PlayerData n = new PlayerData();
            n.lives = ModConfig.get().startLives;
            return n;
        });
        d.name = p.getGameProfile().name();
        return d;
    }

    public static PlayerData get(UUID id) { return DATA.players.get(id.toString()); }

    public static UUID findByName(String name) {
        for (var e : DATA.players.entrySet())
            if (e.getValue().name.equalsIgnoreCase(name)) return UUID.fromString(e.getKey());
        return null;
    }

    public static UUID getBounty(UUID viewer) {
        String t = DATA.bounties.get(viewer.toString());
        return t == null ? null : UUID.fromString(t);
    }
}
