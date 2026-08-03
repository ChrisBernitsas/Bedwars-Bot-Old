package com.bedwarsbot.logging.command;

import com.bedwarsbot.bot.BotController;
import com.bedwarsbot.control.BotMode;
import com.bedwarsbot.control.BotModeController;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

import java.util.Locale;

/** Client command for explicit operating-mode transitions and emergency reset. */
public final class BWBotCommand extends CommandBase {
    private final BotController controller;

    public BWBotCommand(BotController controller) {
        this.controller = controller;
    }

    @Override
    public String getCommandName() {
        return "bwbot";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/bwbot <status|stop|reset|mode disabled|observe|shadow|assist|autonomous>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) {
            throw new CommandException(getCommandUsage(sender));
        }
        String subcommand = args[0].toLowerCase(Locale.ROOT);
        if ("status".equals(subcommand)) {
            msg("Mode=" + controller.getMode() + ", emergencyStop=" + controller.isEmergencyStopLatched());
            return;
        }
        if ("stop".equals(subcommand) || "off".equals(subcommand)) {
            transition(BotMode.DISABLED, "command-stop");
            return;
        }
        if ("reset".equals(subcommand)) {
            controller.resetEmergencyStop("command-reset");
            msg("Emergency stop reset; mode remains DISABLED.");
            return;
        }
        if ("mode".equals(subcommand)) {
            if (args.length < 2) {
                throw new CommandException(getCommandUsage(sender));
            }
            BotMode requested;
            try {
                requested = BotMode.valueOf(args[1].toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                throw new CommandException("Unknown bot mode: " + args[1]);
            }
            transition(requested, "command-mode");
            return;
        }
        if ("on".equals(subcommand)) {
            throw new CommandException("'/bwbot on' was removed. Select an explicit mode.");
        }
        throw new CommandException("Unknown subcommand: " + subcommand);
    }

    private void transition(BotMode mode, String reason) throws CommandException {
        BotModeController.Result result = controller.setMode(mode, reason);
        if (!result.accepted) {
            throw new CommandException("Mode change rejected: " + result.reason);
        }
        msg("Mode set to " + result.mode + ".");
    }

    private void msg(String text) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer != null) {
            minecraft.thePlayer.addChatComponentMessage(new ChatComponentText(
                EnumChatFormatting.GRAY + "[BW] " + EnumChatFormatting.RESET + text
            ));
        }
    }
}
