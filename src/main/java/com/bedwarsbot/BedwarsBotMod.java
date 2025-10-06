package com.bedwarsbot;

import com.bedwarsbot.logging.SessionManager;
import com.bedwarsbot.logging.TickCollector;
import com.bedwarsbot.logging.command.BWLogCommand;
import com.bedwarsbot.logging.command.BWAutoLogCommand;
import com.bedwarsbot.logging.command.BWBotCommand;
import com.bedwarsbot.logging.command.BWConnectCommand;
import com.bedwarsbot.game.HypixelGameDetector;
import com.bedwarsbot.bot.BotController;
import com.bedwarsbot.auto.AutoConnector;
import com.bedwarsbot.config.ConfigManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.Mod.EventHandler;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.client.ClientCommandHandler;

/**
 * Forge entry point for the Bedwars Bot logging/automation mod.
 */
@Mod(modid = BedwarsBotMod.MOD_ID, name = "Bedwars Bot", version = BedwarsBotMod.VERSION, clientSideOnly = true)
public class BedwarsBotMod {
    public static final String MOD_ID = "bedwarsbot";
    public static final String VERSION = "0.1.0";

    private final SessionManager sessionManager = new SessionManager();
    private final TickCollector tickCollector = new TickCollector(sessionManager);
    private final HypixelGameDetector gameDetector = new HypixelGameDetector(sessionManager, false);
    private final BotController botController = new BotController(gameDetector);
    private final ConfigManager configManager = new ConfigManager(net.minecraft.client.Minecraft.getMinecraft().mcDataDir);
    private final AutoConnector autoConnector = new AutoConnector(configManager);

    @EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(tickCollector);
        MinecraftForge.EVENT_BUS.register(gameDetector);
        MinecraftForge.EVENT_BUS.register(botController);
        MinecraftForge.EVENT_BUS.register(autoConnector);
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
        // Intentionally empty for now; reserved for late initialization hooks.
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        // This event is primarily handled in TickCollector; keep handler to ensure mod stays active.
        if (event.phase == TickEvent.Phase.END) {
            sessionManager.pumpSerializer();
        }
    }
}
