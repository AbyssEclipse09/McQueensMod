package com.mcqueen.mod;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.EnumChatFormatting;

public class MqCommand extends CommandBase {

    private final McQueenConfig config;
    private final CompassTracker tracker;

    public MqCommand(McQueenConfig config, CompassTracker tracker) {
        this.config = config;
        this.tracker = tracker;
    }

    @Override
    public String getCommandName() {
        return "mq";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/mq [b|c|n|t|d|a]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            McQueensMod.openGui(new McQueenGui(config, tracker));
            return;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("b") || sub.equals("beam")) {
            config.beaconsEnabled = !config.beaconsEnabled;
            config.save();
            CompassTracker.sendChat("Beacon Beams: "
                    + (config.beaconsEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"));
        } else if (sub.equals("c") || sub.equals("clear")) {
            tracker.clearAll(true);
        } else if (sub.equals("n") || sub.equals("nucleus")) {
            config.nucleusEnabled = !config.nucleusEnabled;
            config.save();
            CompassTracker.sendChat("Nucleus Beacon: "
                    + (config.nucleusEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"));
        } else if (sub.equals("t") || sub.equals("test")) {
            tracker.spawnTestBeacon();
        } else if (sub.equals("d") || sub.equals("debug")) {
            config.debugMode = !config.debugMode;
            config.save();
            CompassTracker.sendChat("Packet Debug: "
                    + (config.debugMode ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"));
        } else if (sub.equals("a") || sub.equals("add")) {
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < args.length; i++) {
                if (i > 1) sb.append(" ");
                sb.append(args[i]);
            }
            String name = sb.toString().trim();
            if (name.isEmpty()) name = "Custom Spot";
            tracker.addManualWaypoint(name);
        } else {
            CompassTracker.sendChat(EnumChatFormatting.AQUA + "Short Commands:");
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "/mq " + EnumChatFormatting.GRAY + "- Open Settings Panel");
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "/mq b " + EnumChatFormatting.GRAY + "- Toggle Beacons ON/OFF");
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "/mq c " + EnumChatFormatting.GRAY + "- Clear All Beacons");
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "/mq n " + EnumChatFormatting.GRAY + "- Toggle Nucleus Beacon");
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "/mq a [name] " + EnumChatFormatting.GRAY + "- Add Beacon Here");
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "/mq t " + EnumChatFormatting.GRAY + "- Spawn Test Beacon");
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "/mq d " + EnumChatFormatting.GRAY + "- Toggle Packet Debug");
        }
    }
}
