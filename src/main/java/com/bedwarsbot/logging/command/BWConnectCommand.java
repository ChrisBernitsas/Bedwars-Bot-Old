package com.bedwarsbot.logging.command;

import com.bedwarsbot.config.ConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

public class BWConnectCommand extends CommandBase {
    private final ConfigManager config;

    public BWConnectCommand(ConfigManager config) {
        this.config = config;
    }

    @Override
    public String getCommandName() { return "bwconnect"; }

    @Override
    public String getCommandUsage(ICommandSender sender) { return "/bwconnect <on|off|status|server <addr>>"; }

    @Override
    public int getRequiredPermissionLevel() { return 0; }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        ConfigManager.BotConfig cfg = config.get();
        if (args.length == 0) throw new CommandException("Missing subcommand");
        String sub = args[0].toLowerCase();
        switch (sub) {
            case "on":
                cfg.autoConnectEnabled = true;
                config.save(cfg);
                msg("Auto-connect enabled to " + cfg.serverAddress);
                break;
            case "off":
                cfg.autoConnectEnabled = false;
                config.save(cfg);
                msg("Auto-connect disabled");
                break;
            case "status":
                msg("Auto-connect=" + (cfg.autoConnectEnabled?"ON":"OFF") + ", server=" + cfg.serverAddress);
                break;
            case "server":
                if (args.length < 2) throw new CommandException("Usage: /bwconnect server <address>");
                cfg.serverAddress = args[1];
                config.save(cfg);
                msg("Server set to " + cfg.serverAddress);
                break;
            default:
                throw new CommandException("Unknown subcommand: " + sub);
        }
    }

    private void msg(String text) {
        if (Minecraft.getMinecraft().thePlayer != null) {
            Minecraft.getMinecraft().thePlayer.addChatComponentMessage(new ChatComponentText(EnumChatFormatting.GRAY + "[BW] " + EnumChatFormatting.RESET + text));
        }
    }
}

