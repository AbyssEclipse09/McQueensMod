package com.mcqueen.mod;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.EnumChatFormatting;

import java.util.Arrays;
import java.util.List;

public class MqCommand extends CommandBase {

    private final McQueenConfig config;
    private final CompassTracker tracker;
    private final RouteManager routeManager;
    private final RecipeDatabase recipeDb;

    public MqCommand(McQueenConfig config, CompassTracker tracker, RouteManager routeManager, RecipeDatabase recipeDb) {
        this.config = config;
        this.tracker = tracker;
        this.routeManager = routeManager;
        this.recipeDb = recipeDb;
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
        return "/mq [b|c|n|coords|a|s|r|inv|recipes|t|d|help]";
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
            tracker.shareToChat(joinArgs(args, 1));
        } else if (sub.equals("inv") || sub.equals("buttons") || sub.equals("edit")) {
            McQueensMod.openInvEditorNextTick = true;
        } else if (sub.equals("recipes") || sub.equals("reloadrecipes")) {
            recipeDb.reloadAll();
            CompassTracker.sendChat(EnumChatFormatting.GREEN + "Reloaded " + recipeDb.getTotalCount()
                    + " recipes (" + recipeDb.getCustomCount() + " custom JSONs from " + recipeDb.getCustomFolderPath() + ").");
        } else if (sub.equals("r") || sub.equals("route")) {
            handleRouteCommand(args);
        } else {
            showHelp();
        }
    }

    private void handleRouteCommand(String[] args) {
        if (args.length < 2) {
            config.routesRenderEnabled = !config.routesRenderEnabled;
            config.save();
            CompassTracker.sendChat("Route Display: " + (config.routesRenderEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"));
            return;
        }

        String action = args[1].toLowerCase();

        if (action.equals("start") || action.equals("rec")) {
            RouteManager.RouteScope forced = null;
            int nameStart = 2;
            if (args.length >= 3) {
                String maybeScope = args[2].toLowerCase();
                if (maybeScope.equals("ch") || maybeScope.equals("hollows")) {
                    forced = RouteManager.RouteScope.CRYSTAL_HOLLOWS;
                    nameStart = 3;
                } else if (maybeScope.equals("sb") || maybeScope.equals("skyblock")) {
                    forced = RouteManager.RouteScope.SKYBLOCK;
                    nameStart = 3;
                }
            }
            routeManager.startRecording(joinArgs(args, nameStart), forced);
        } else if (action.equals("stop") || action.equals("save")) {
            routeManager.stopRecording(true);
        } else if (action.equals("cancel") || action.equals("discard")) {
            routeManager.stopRecording(false);
        } else if (action.equals("pause") || action.equals("resume")) {
            routeManager.togglePauseRecording();
        } else if (action.equals("mark") || action.equals("add") || action.equals("stoppoint")) {
            routeManager.markStopPoint();
        } else if (action.equals("load")) {
            String query = joinArgs(args, 2);
            if (!routeManager.loadRouteByName(query)) {
                CompassTracker.sendChat(EnumChatFormatting.RED + "No route matched '" + query + "'. Use /mq r list");
            }
        } else if (action.equals("unload") || action.equals("off")) {
            routeManager.unloadRoute();
        } else if (action.equals("next") || action.equals("n")) {
            routeManager.advanceActiveNode();
        } else if (action.equals("rev") || action.equals("reverse")) {
            routeManager.toggleActiveReversed();
        } else if (action.equals("list")) {
            List<RouteManager.SavedRoute> ch = routeManager.getCrystalHollowsRoutes();
            List<RouteManager.SavedRoute> sb = routeManager.getSkyBlockRoutes();
            CompassTracker.sendChat(EnumChatFormatting.LIGHT_PURPLE + "CH Lobby Routes (" + ch.size() + "): " + formatRouteNames(ch));
            CompassTracker.sendChat(EnumChatFormatting.GREEN + "SkyBlock Permanent (" + sb.size() + "): " + formatRouteNames(sb));
        } else {
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Usage: /mq r [start [ch|sb] <name> | stop | cancel | pause | mark | load <name> | unload | next | rev | list]");
        }
    }

    private static String formatRouteNames(List<RouteManager.SavedRoute> list) {
        if (list.isEmpty()) return EnumChatFormatting.GRAY + "None";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(EnumChatFormatting.GRAY).append(", ");
            sb.append(EnumChatFormatting.AQUA).append(list.get(i).name)
                    .append(EnumChatFormatting.GRAY).append("(").append(list.get(i).nodes.size()).append(")");
        }
        return sb.toString();
    }

    private void showHelp() {
        CompassTracker.sendChat(EnumChatFormatting.GOLD + "--- McQueen's mod [Fakepixel] v3.0 ---");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq" + EnumChatFormatting.GRAY + " - Open NEU-style settings panel");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq inv" + EnumChatFormatting.GRAY + " - Open Inventory Button position editor");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq r start [ch|sb] <name>" + EnumChatFormatting.GRAY + " - Auto-record path");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq r stop / mark / load <name>" + EnumChatFormatting.GRAY + " - Manage routes");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq b | c | n | coords" + EnumChatFormatting.GRAY + " - Mod / Clear / Nucleus / XYZ");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq a <name> | /mq s [name]" + EnumChatFormatting.GRAY + " - Add / Share beacon");
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "/mq recipes | /mq t | /mq d" + EnumChatFormatting.GRAY + " - Reload recipes / Test / Debug");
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
}String().trim();
    }
}
