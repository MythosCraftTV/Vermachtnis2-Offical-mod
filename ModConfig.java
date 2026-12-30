package de.threelives;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("three_lives_config.json");
    public static ModConfig INSTANCE = new ModConfig();

    public int startLives = 3;
    public int maxLives = 10;
    public int combatSeconds = 60;
    public int bleedoutSeconds = 300;
    public int reviveSeconds = 3;
    public double reviveRange = 3.0;
    public float reviveHealth = 1.0f;          // halbe Herzen (1 = 0,5 echte Herzen)
    public int maxDuelChallenges = 2;
    public int duelRequestTimeoutSeconds = 60;
    public boolean bountyGivesExtraLife = true;
    public int bountyTitleSeconds = 5;
    public String bountyTitleSymbol = "❤";
    public double voidThreshold = 0.0;          // Blöcke unter Welt-Minimum = Void
    public String heartFull = "❤";
    public String heartEmpty = "❤";
    public String banMessage = "Du hast alle deine Herzen verloren und bist damit aus dem Projekt ausgeschieden!";
    public String combatDeathMessage = "%victim% wurde im Kampf von %killer% besiegt";
    public String combatDeathNoKiller = "%victim% ist im Kampf gestorben";
    public String combatLogMessage = "%victim% hat sich im Kampf ausgeloggt und ein Herz verloren";
    public String combatHud = "<Im Kampf - %sec% sec>";

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                INSTANCE = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), ModConfig.class);
                if (INSTANCE == null) INSTANCE = new ModConfig();
            }
            save(); // fehlende Felder ergänzen
        } catch (Exception e) {
            ThreeLivesMod.LOG.error("Config konnte nicht geladen werden", e);
            INSTANCE = new ModConfig();
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(INSTANCE), StandardCharsets.UTF_8);
        } catch (Exception e) {
            ThreeLivesMod.LOG.error("Config konnte nicht gespeichert werden", e);
        }
    }

    public static ModConfig get() { return INSTANCE; }
}
