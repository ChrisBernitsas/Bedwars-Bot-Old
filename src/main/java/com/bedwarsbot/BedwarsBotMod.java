package com.bedwarsbot;

import com.bedwarsbot.auto.AutoConnector;
import com.bedwarsbot.bot.BotController;
import com.bedwarsbot.config.ConfigManager;
import com.bedwarsbot.control.ActionSafetyGate;
import com.bedwarsbot.control.BotMode;
import com.bedwarsbot.control.BotModeController;
import com.bedwarsbot.control.InputController;
import com.bedwarsbot.control.ManualOverride;
import com.bedwarsbot.game.HypixelGameDetector;
import com.bedwarsbot.hud.DebugHud;
import com.bedwarsbot.logging.SessionManager;
import com.bedwarsbot.logging.TickCollector;
import com.bedwarsbot.logging.command.BWAutoLogCommand;
import com.bedwarsbot.logging.command.BWBotCommand;
import com.bedwarsbot.logging.command.BWConnectCommand;
import com.bedwarsbot.logging.command.BWLogCommand;
import com.bedwarsbot.observation.PassiveBlockEventCollector;
import com.bedwarsbot.world.DynamicBlockOverlay;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Forge entry point for the instrumented visible 1.8.9 client. */
@Mod(modid = BedwarsBotMod.MOD_ID, name = "Bedwars Bot", version = BedwarsBotMod.VERSION, clientSideOnly = true)
public final class BedwarsBotMod {
    public static final String MOD_ID = "bedwarsbot";
    public static final String VERSION = "0.1.0";

    private SessionManager sessionManager;
    private PassiveBlockEventCollector blockCollector;
    private ConfigManager configManager;
    private HypixelGameDetector gameDetector;
    private BotController botController;

    @EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        configManager = new ConfigManager(minecraft.mcDataDir);
        ConfigManager.BotConfig config = configManager.get();

        int eventQueueCapacity = Math.max(16, config.eventQueueCapacity);
        int observationQueueCapacity = Math.max(16, config.observationQueueCapacity);
        Map<String, Object> loggedConfiguration = new LinkedHashMap<>();
        loggedConfiguration.put("actionExecutionEnabled", config.actionExecutionEnabled);
        loggedConfiguration.put("initialBotMode", config.initialBotMode);
        loggedConfiguration.put("inputFrameMaxAgeMillis", config.inputFrameMaxAgeMillis);
        loggedConfiguration.put("minHotbarIntervalMillis", config.minHotbarIntervalMillis);
        loggedConfiguration.put("observationQueueCapacity", observationQueueCapacity);
        sessionManager = new SessionManager(
            minecraft.mcDataDir,
            eventQueueCapacity,
            config.complianceProfile,
            config.testingContext,
            loggedConfiguration
        );

        BotModeController modeController = new BotModeController();
        ActionSafetyGate safetyGate = new ActionSafetyGate(new ActionSafetyGate.Config(
            config.complianceProfile,
            config.actionExecutionEnabled,
            TimeUnit.MILLISECONDS.toNanos(Math.max(0L, config.inputFrameMaxAgeMillis)),
            TimeUnit.MILLISECONDS.toNanos(Math.max(0L, config.minHotbarIntervalMillis))
        ));
        InputController inputController = new InputController(modeController, safetyGate, sessionManager);
        ManualOverride manualOverride = new ManualOverride(modeController, inputController, sessionManager);
        manualOverride.registerKeyBinding();

        DynamicBlockOverlay overlay = new DynamicBlockOverlay();
        blockCollector = new PassiveBlockEventCollector(
            overlay,
            sessionManager,
            observationQueueCapacity
        );
        DebugHud debugHud = new DebugHud(
            modeController,
            safetyGate,
            inputController,
            sessionManager,
            blockCollector,
            overlay
        );

        TickCollector tickCollector = new TickCollector(sessionManager);
        gameDetector = new HypixelGameDetector(sessionManager, false);
        botController = new BotController(modeController, inputController);
        AutoConnector autoConnector = new AutoConnector(configManager);

        registerFml(tickCollector);
        registerFml(gameDetector);
        registerFml(inputController);
        registerFml(manualOverride);
        registerForge(blockCollector);
        registerFml(debugHud);
        registerForge(debugHud);
        registerFml(autoConnector);

        // Startup configuration can enable passive modes only. Acting modes always
        // require an explicit in-client command after launch.
        BotMode initialMode = parseMode(config.initialBotMode);
        if (initialMode == BotMode.OBSERVE || initialMode == BotMode.SHADOW) {
            modeController.transitionTo(initialMode, "safe-startup-config");
        }

    }

    @EventHandler
    public void init(FMLInitializationEvent event) {
        ClientCommandHandler.instance.registerCommand(new BWLogCommand(sessionManager));
        ClientCommandHandler.instance.registerCommand(new BWAutoLogCommand(gameDetector));
        ClientCommandHandler.instance.registerCommand(new BWBotCommand(botController));
        ClientCommandHandler.instance.registerCommand(new BWConnectCommand(configManager));
    }

    @EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        final SessionManager manager = sessionManager;
        final PassiveBlockEventCollector collector = blockCollector;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (collector != null) {
                collector.shutdown();
            }
            if (manager != null) {
                manager.stopSession();
                try {
                    manager.awaitStopped(2_000L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "bedwarsbot-shutdown"));
    }

    private static void registerForge(Object listener) {
        MinecraftForge.EVENT_BUS.register(listener);
    }

    private static void registerFml(Object listener) {
        FMLCommonHandler.instance().bus().register(listener);
    }

    private static BotMode parseMode(String configured) {
        if (configured == null) {
            return BotMode.DISABLED;
        }
        try {
            return BotMode.valueOf(configured.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return BotMode.DISABLED;
        }
    }
}
