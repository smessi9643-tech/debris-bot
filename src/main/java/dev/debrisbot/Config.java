package dev.debrisbot;

import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import net.fabricmc.loader.api.FabricLoader;

/** Saved to config/debrisbot.json. Edited through the Mod Menu screen. */
final class Config {
    private Config() {}

    static boolean autoTotem = true;
    static boolean autoLogout = true;
    static int logoutRadius = 20;
    static boolean esp = true;
    static boolean tracers = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final class Data {
        boolean autoTotem = true;
        boolean autoLogout = true;
        int logoutRadius = 20;
        boolean esp = true;
        boolean tracers = true;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("debrisbot.json");
    }

    static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) {
                save();
                return;
            }
            Data d = GSON.fromJson(Files.readString(f), Data.class);
            if (d == null) return;
            autoTotem = d.autoTotem;
            autoLogout = d.autoLogout;
            logoutRadius = Math.max(5, Math.min(100, d.logoutRadius));
            esp = d.esp;
            tracers = d.tracers;
        } catch (Exception e) {
            System.err.println("[DebrisBot] could not read config: " + e);
        }
    }

    static void save() {
        try {
            Data d = new Data();
            d.autoTotem = autoTotem;
            d.autoLogout = autoLogout;
            d.logoutRadius = logoutRadius;
            d.esp = esp;
            d.tracers = tracers;
            Files.writeString(file(), GSON.toJson(d));
        } catch (Exception e) {
            System.err.println("[DebrisBot] could not save config: " + e);
        }
    }
}
