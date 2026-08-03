package com.bedwarsbot.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class ConfigManager {
    private static final Logger LOGGER = LogManager.getLogger(ConfigManager.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE_NAME = "bedwarsbot.json";

    public static class BotConfig {
        public boolean autoConnectEnabled = false;
        public String serverAddress = "mc.hypixel.net";
        public boolean autoBotEnabled = false;
        public String queueMode = "solo"; // or "doubles"
        public String initialBotMode = "DISABLED";
        public boolean actionExecutionEnabled = false;
        public String complianceProfile = "unapproved-default";
        public String testingContext = "offline-unverified";
        public int eventQueueCapacity = 4096;
        public int observationQueueCapacity = 2048;
        public long inputFrameMaxAgeMillis = 150L;
        public long minHotbarIntervalMillis = 150L;
    }

    private final File configDir;
    private final File configFile;
    private BotConfig cache;

    public ConfigManager(File gameDir) {
        this.configDir = new File(gameDir, "config");
        // Place in standard config folder so it persists across runs
        this.configFile = new File(configDir, FILE_NAME);
    }

    public synchronized BotConfig get() {
        if (cache != null) return cache;
        if (!configFile.exists()) {
            cache = new BotConfig();
            save(cache);
            return cache;
        }
        try (FileReader r = new FileReader(configFile)) {
            cache = GSON.fromJson(r, BotConfig.class);
            if (cache == null) cache = new BotConfig();
        } catch (IOException e) {
            LOGGER.warn("Unable to read {}; using safe defaults", configFile, e);
            cache = new BotConfig();
        }
        return cache;
    }

    public synchronized void save(BotConfig cfg) {
        if (!configDir.exists() && !configDir.mkdirs()) {
            LOGGER.error("Unable to create config directory {}", configDir);
            return;
        }
        try (FileWriter w = new FileWriter(configFile)) {
            GSON.toJson(cfg, w);
            cache = cfg;
        } catch (IOException e) {
            LOGGER.error("Unable to save {}", configFile, e);
        }
    }
}
