package com.bedwarsbot.logging.command;

import com.bedwarsbot.bot.BotController;
import net.minecraft.client.Minecraft;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;

public class BWBotCommand extends CommandBase {
    private final BotController controller;

    public BWBotCommand(BotController controller) {
        this.controller = controller;
    }

    @Override
    public String getCommandName() { return "bwbot"; }

    @Override
    public String getCommandUsage(ICommandSender sender) { return "/bwbot <on|off|status|mode solo|doubles>"; }

    @Override
    public int getRequiredPermissionLevel() { return 0; }

    @Override
    public void processCommand(ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) throw new CommandException("Missing subcommand");
        String sub = args[0].toLowerCase();
        switch (sub) {
            case "on":
                controller.setEnabled(true);
                msg("Bot enabled. Mode=" + controller.getMode());
                break;
            case "off":
                controller.setEnabled(false);
                msg("Bot disabled.");
                break;
            case "status":
                msg("Bot=" + (controller.isEnabled()?"ON":"OFF") + ", state=" + controller.getState() + ", mode=" + controller.getMode());
                break;
            case "mode":
                if (args.length < 2) throw new CommandException("Usage: /bwbot mode <solo|doubles>");
                String m = args[1].toLowerCase();
                if (m.equals("solo")) controller.setMode(BotController.Mode.SOLO);
                else if (m.equals("doubles")) controller.setMode(BotController.Mode.DOUBLES);
                else throw new CommandException("Unknown mode: " + m);
                msg("Mode set to " + controller.getMode());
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

