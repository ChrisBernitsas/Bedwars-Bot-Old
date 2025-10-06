package com.bedwarsbot.logging.command;

import com.bedwarsbot.game.HypixelGameDetector;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

/**
 * Toggle auto start/stop logging on Bedwars game start/end.
 */
public class BWAutoLogCommand extends CommandBase {
    private final HypixelGameDetector detector;

    public BWAutoLogCommand(HypixelGameDetector detector) {
        this.detector = detector;
    }

    @Override
    public String getCommandName() {
        return "bwautolog";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/bwautolog <on|off|status>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            throw new CommandException("Missing subcommand. Use on, off, or status.");
        }
        String sub = args[0].toLowerCase();
        switch (sub) {
            case "on":
                detector.setAutoLog(true);
                msg("AutoLog enabled");
                break;
            case "off":
                detector.setAutoLog(false);
                msg("AutoLog disabled");
                break;
            case "status":
                msg("AutoLog: " + (detector.isAutoLog() ? "ON" : "OFF") + ", phase=" + detector.getPhase());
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

