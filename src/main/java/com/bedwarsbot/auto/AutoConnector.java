package com.bedwarsbot.auto;

import com.bedwarsbot.config.ConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Auto-connects to a configured server (default Hypixel) once the client is at the main menu.
 * Requires the official launcher to have already authenticated the session.
 */
public class AutoConnector {
    private final Minecraft mc = Minecraft.getMinecraft();
    private final ConfigManager config;
    private boolean attempted = false;

    public AutoConnector(ConfigManager config) {
        this.config = config;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!config.get().autoConnectEnabled) return;

        // Already in a world or already connecting
        if (mc.theWorld != null || mc.getCurrentServerData() != null) return;
        if (mc.currentScreen instanceof GuiConnecting) return;

        // Only attempt once per client session until toggled
        if (attempted) return;
        attempted = true;

        String address = config.get().serverAddress;
        GuiScreen prev = mc.currentScreen;
        ServerData data = new ServerData("Hypixel", address, false);
        mc.displayGuiScreen(new GuiConnecting(prev, mc, data));
    }
}
