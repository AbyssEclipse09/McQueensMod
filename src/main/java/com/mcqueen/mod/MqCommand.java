package com.mcqueen.mod;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.EnumChatFormatting;

import java.util.Arrays;
import java.util.List;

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
    public List<String> getCommandAliases() {
        return Arrays.asList("mcqueen");
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/mq [b|c|n|coords|a|t|d|s|r|help]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            McQueensMod.openGuiNextTick = true;
            return;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("b") || sub.equals("toggle")) {
            config.enabled = !config.enabled;
            config.save();
            CompassTracker.sendChat("Mod " + (config.enabled ? EnumChatFormatting.GREEN + "ENABLED" : EnumChatFormatting.RED + "DISABLED"));
        } else if (sub.equals("c") || sub.equals("clear")) {
            tracker.clearAll(true);
        } else if (sub.equals("n") || sub.equals("nucleus")) {
            config.nucleusEnabled = !config.nucleusEnabled;
            config.save();
            CompassTracker.sendChat("Nucleus Beacon: " + (config.nucleusEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"));
        } else if (sub.equals("coords") || sub.equals("xyz")) {
            config.showCoords = !config.showCoords;
            config.save();
            CompassTracker.sendChat("Show Coords: " + (config.showCoords ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"));
        } else if (sub.equals("a") || sub.equals("add")) {
            String name = joinArgs(args, 1);
            if (name.isEmpty()) name = "Saved Spot";
            tracker.addManualWaypoint(name);
        } else if (sub.equals("t") || sub.equals("test")) {
            tracker.spawnTestBeacon();
        } else if (sub.equals("d") || sub.equals("debug")) {
            config.debugMode = !config.debugMode;
            config.save();
            CompassTracker.sendChat("Debug Mode: " + (config.debugMode ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"));
        } else if (sub.equals("s") || sub.equals("share")) {
            String target = joinArgs(args, 1);
            tracker.shareToChat(target);
        } else if (sub.equals("r") || sub.equals("route")) {
            handleRouteCommand(args);
        } else {
            showHelp();
        }
    }

    private void handleRouteCommand(String[] args) {
        if (args.length < 2) {
            config.routeEnabled = !config.routeEnabled;
            config.save();
            CompassTracker.sendChat("Mining Route: " + (config.routeEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF")
                    + EnumChatFormatting.GRAY + " (" + config.routePoints.size() + " points)");
            return;
        }
        String action = args[1].toLowerCase();
        if (action.equals("add") || action.equals("a")) {
            tracker.addRoutePoint();
        } else if (action.equals("undo") || action.equals("u") || action.equals("rem")) {
            tracker.removeLastRoutePoint();
        } else if (action.equals("clear") || action.equals("c")) {
            tracker.clearRoute();
        } else if (action.equals("next") || action.equals("n")) {
            tracker.nextRoutePoint();
            CompassTracker.sendChat(EnumChatFormatting.AQUA + "Route jumped to point #" + (tracker.getCurrentRouteIndex() + 1));
        } else if (action.equals("on")) {
            config.routeEnabled = true;
            config.save();
            CompassTracker.sendChat("Mining Route: " + EnumChatFormatting.GREEN + "ON");
        } else if (action.equals("off")) {
            config.routeEnabled = false;
            config.save();
            CompassTracker.sendChat("Mining Route: " + EnumChatFormatting.RED + "OFF");
        } else {
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Usage: /mq r [add|undo|next|clear|on|off]");
        }
    }

    private void showHelp() {
        CompassTracker.sendChat(EnumChatFormatting.GOLD + "--- McQueen's mod v2.0 Commands ---");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq" + EnumChatFormatting.GRAY + " - Open settings & waypoint manager");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq b" + EnumChatFormatting.GRAY + " - Toggle mod ON/OFF");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq c" + EnumChatFormatting.GRAY + " - Clear all beacons (incl. Nucleus)");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq n" + EnumChatFormatting.GRAY + " - Toggle Nucleus beacon");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq coords" + EnumChatFormatting.GRAY + " - Toggle waypoint XYZ coords");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq a <name>" + EnumChatFormatting.GRAY + " - Add beacon where you stand");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq s [name]" + EnumChatFormatting.GRAY + " - Share spot or beacon in chat");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq r [add|undo|next|clear]" + EnumChatFormatting.GRAY + " - Gemstone route");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq t / /mq d" + EnumChatFormatting.GRAY + " - Test beacon / Debug logs");
    }

    private static String joinArgs(String[] args, int start) {
        if (args.length <= start) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < args.length; i++) {
            if (i > start) sb.append(" ");
            sb.append(args[i]);
        }
        return sb.toString().trim();
    }
}
