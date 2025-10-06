package com.bedwarsbot.logging.command;

import com.bedwarsbot.logging.SessionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import java.nio.file.Path;

/**
 * Client-side command to control Bedwars logging sessions.
 */
public class BWLogCommand extends CommandBase {
    private final SessionManager sessionManager;

    public BWLogCommand(SessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    @Override
    public String getCommandName() {
        return "bwlog";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/bwlog <start|stop|status>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            throw new CommandException("Missing subcommand. Use start, stop, or status.");
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "start":
                sessionManager.startSession();
                sendMessage("Logging session started.");
                break;
            case "stop":
                sessionManager.stopSession();
                sendMessage("Logging session stopped.");
                break;
            case "status":
                if (sessionManager.isActive()) {
                    Path file = sessionManager.getActiveSessionFile().orElse(null);
                    sendMessage("Logging active → " + (file == null ? "(pending file)" : file.toString()));
                } else {
                    sendMessage("Logging inactive.");
                }
                break;
            default:
                throw new CommandException("Unknown subcommand: " + sub);
        }
    }

    private void sendMessage(String message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatComponentMessage(new ChatComponentText(EnumChatFormatting.GRAY + "[BW] " + EnumChatFormatting.RESET + message));
        }
    }
}
