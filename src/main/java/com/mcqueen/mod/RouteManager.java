package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.util.EnumChatFormatting;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

public class RouteManager {

    public enum RouteScope {
        CRYSTAL_HOLLOWS,
        SKYBLOCK
    }

    public static class PathNode {
        public final double x;
        public final double y;
        public final double z;
        public final boolean stopPoint;

        public PathNode(double x, double y, double z, boolean stopPoint) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.stopPoint = stopPoint;
        }
    }

    public static class SavedRoute {
        public String name;
        public final RouteScope scope;
        public String areaTag;
        public boolean loop;
        public final List<PathNode> nodes = new ArrayList<PathNode>();

        public SavedRoute(String name, RouteScope scope, String areaTag, boolean loop) {
            this.name = name;
            this.scope = scope;
            this.areaTag = areaTag == null ? "" : areaTag;
            this.loop = loop;
        }
    }

    private final McQueenConfig config;
    private final CrystalState crystalState;
    private final File permanentFile;

    // Section 1: Crystal Hollows (Session-Only, auto-clears on lobby change)
    private final List<SavedRoute> chRoutes = new ArrayList<SavedRoute>();
    // Section 2: SkyBlock Permanent (Anywhere in SkyBlock, saved to disk forever)
    private final List<SavedRoute> sbRoutes = new ArrayList<SavedRoute>();

    // Live Recording State
    private boolean recording = false;
    private boolean paused = false;
    private SavedRoute recordingRoute = null;
    private double lastRecX = 0.0;
    private double lastRecY = 0.0;
    private double lastRecZ = 0.0;
    private float lastRecYaw = 0.0F;

    // Active Loaded Route State
    private SavedRoute activeRoute = null;
    private int activeNodeIndex = 0;
    private boolean activeReversed = false;

    // Lobby Tracking for CH Auto-Clear
    private String lastChLobbyId = "";

    public RouteManager(McQueenConfig config, CrystalState crystalState) {
        this.config = config;
        this.crystalState = crystalState;
        File dir = new File(Minecraft.getMinecraft().mcDataDir, "config");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        this.permanentFile = new File(dir, "mcqueen_routes.cfg");
        loadPermanentRoutes();
    }

    // --- Accessors ---

    public List<SavedRoute> getCrystalHollowsRoutes() {
        return chRoutes;
    }

    public List<SavedRoute> getSkyBlockRoutes() {
        return sbRoutes;
    }

    public boolean isRecording() {
        return recording && recordingRoute != null;
    }

    public boolean isPaused() {
        return paused;
    }

    public SavedRoute getRecordingRoute() {
        return recordingRoute;
    }

    public SavedRoute getActiveRoute() {
        return activeRoute;
    }

    public int getActiveNodeIndex() {
        if (activeRoute == null || activeRoute.nodes.isEmpty()) return 0;
        if (activeNodeIndex < 0 || activeNodeIndex >= activeRoute.nodes.size()) {
            activeNodeIndex = 0;
        }
        return activeNodeIndex;
    }

    public boolean isActiveReversed() {
        return activeReversed;
    }

    // --- World / Lobby Lifecycle ---

    public void onWorldUnload() {
        clearCrystalHollowsRoutes(false);
        lastChLobbyId = "";
    }

    private void clearCrystalHollowsRoutes(boolean notify) {
        boolean hadCh = !chRoutes.isEmpty();
        chRoutes.clear();

        if (activeRoute != null && activeRoute.scope == RouteScope.CRYSTAL_HOLLOWS) {
            activeRoute = null;
            activeNodeIndex = 0;
        }
        if (recording && recordingRoute != null && recordingRoute.scope == RouteScope.CRYSTAL_HOLLOWS) {
            recording = false;
            paused = false;
            recordingRoute = null;
        }

        if (notify && hadCh) {
            CompassTracker.sendChat(EnumChatFormatting.GRAY + "Cleared old Crystal Hollows lobby routes.");
        }
    }

    // --- Recording Controls ---

    public void startRecording(String rawName, RouteScope forcedScope) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;

        if (recording && recordingRoute != null) {
            stopRecording(true);
        }

        RouteScope scope = forcedScope;
        if (scope == null) {
            scope = crystalState.isInCrystalHollows() ? RouteScope.CRYSTAL_HOLLOWS : RouteScope.SKYBLOCK;
        }

        String cleanName = (rawName == null) ? "" : rawName.trim().replace("|", "").replace(";", "");
        if (cleanName.isEmpty()) {
            int nextNum = (scope == RouteScope.CRYSTAL_HOLLOWS ? chRoutes.size() : sbRoutes.size()) + 1;
            cleanName = (scope == RouteScope.CRYSTAL_HOLLOWS ? "CH Route " : "SB Route ") + nextNum;
        }

        String area = detectAreaTag(mc, scope);
        recordingRoute = new SavedRoute(cleanName, scope, area, config.routeLoopDefault);
        recording = true;
        paused = false;

        // Capture starting position immediately as Stop Point #1
        double px = Math.floor(mc.thePlayer.posX) + 0.5;
        double py = Math.floor(mc.thePlayer.posY);
        double pz = Math.floor(mc.thePlayer.posZ) + 0.5;
        recordingRoute.nodes.add(new PathNode(px, py, pz, true));
        lastRecX = px;
        lastRecY = py;
        lastRecZ = pz;
        lastRecYaw = mc.thePlayer.rotationYaw;

        String scopeLabel = (scope == RouteScope.CRYSTAL_HOLLOWS)
                ? (EnumChatFormatting.LIGHT_PURPLE + "Crystal Hollows [Lobby-Only]")
                : (EnumChatFormatting.GREEN + "SkyBlock [Permanent]");

        CompassTracker.sendChat(EnumChatFormatting.RED + "● Recording started: "
                + EnumChatFormatting.AQUA + cleanName
                + EnumChatFormatting.GRAY + " (" + scopeLabel + EnumChatFormatting.GRAY + ")");
        CompassTracker.sendChat(EnumChatFormatting.GRAY + "Walk or Etherwarp your path, then use "
                + EnumChatFormatting.YELLOW + "/mq r stop" + EnumChatFormatting.GRAY + " (or tap Stop in /mq).");
    }

    public void togglePauseRecording() {
        if (!isRecording()) {
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "No route is currently recording.");
            return;
        }
        paused = !paused;
        CompassTracker.sendChat(paused
                ? (EnumChatFormatting.YELLOW + "Recording PAUSED.")
                : (EnumChatFormatting.GREEN + "Recording RESUMED."));
    }

    public void markStopPoint() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;

        double px = Math.floor(mc.thePlayer.posX) + 0.5;
        double py = Math.floor(mc.thePlayer.posY);
        double pz = Math.floor(mc.thePlayer.posZ) + 0.5;

        if (isRecording()) {
            recordingRoute.nodes.add(new PathNode(px, py, pz, true));
            lastRecX = px;
            lastRecY = py;
            lastRecZ = pz;
            lastRecYaw = mc.thePlayer.rotationYaw;
            CompassTracker.sendChat(EnumChatFormatting.GREEN + "Marked Vein/Stop #" + recordingRoute.nodes.size()
                    + EnumChatFormatting.GRAY + " on " + EnumChatFormatting.AQUA + recordingRoute.name);
            return;
        }

        if (activeRoute != null) {
            activeRoute.nodes.add(new PathNode(px, py, pz, true));
            if (activeRoute.scope == RouteScope.SKYBLOCK) {
                savePermanentRoutes();
            }
            CompassTracker.sendChat(EnumChatFormatting.GREEN + "Added Stop #" + activeRoute.nodes.size()
                    + EnumChatFormatting.GRAY + " to " + EnumChatFormatting.AQUA + activeRoute.name);
            return;
        }

        CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Start recording (/mq r start <name>) or load a route first.");
    }

    public void stopRecording(boolean save) {
        if (!recording || recordingRoute == null) {
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "No active recording to stop.");
            return;
        }

        Minecraft mc = Minecraft.getMinecraft();
        SavedRoute finished = recordingRoute;
        recording = false;
        paused = false;
        recordingRoute = null;

        if (!save) {
            CompassTracker.sendChat(EnumChatFormatting.RED + "Cancelled recording: " + finished.name);
            return;
        }

        // Capture final standing spot if moved away from last recorded point
        if (mc.thePlayer != null) {
            double px = Math.floor(mc.thePlayer.posX) + 0.5;
            double py = Math.floor(mc.thePlayer.posY);
            double pz = Math.floor(mc.thePlayer.posZ) + 0.5;
            if (CompassTracker.distance3D(px, py, pz, lastRecX, lastRecY, lastRecZ) >= 1.2) {
                finished.nodes.add(new PathNode(px, py, pz, true));
            }
        }

        List<SavedRoute> targetList = (finished.scope == RouteScope.CRYSTAL_HOLLOWS) ? chRoutes : sbRoutes;
        // Replace if same name exists in that section
        boolean replaced = false;
        for (int i = 0; i < targetList.size(); i++) {
            if (targetList.get(i).name.equalsIgnoreCase(finished.name)) {
                targetList.set(i, finished);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            targetList.add(finished);
        }

        if (finished.scope == RouteScope.SKYBLOCK) {
            savePermanentRoutes();
        }

        // Auto-load the freshly recorded route
        activeRoute = finished;
        activeNodeIndex = 0;
        activeReversed = false;
        config.routesRenderEnabled = true;

        CompassTracker.sendChat(EnumChatFormatting.GREEN + "Saved & Loaded route "
                + EnumChatFormatting.AQUA + finished.name
                + EnumChatFormatting.GRAY + " (" + finished.nodes.size() + " points)");
    }

    // --- Route Management ---

    public void loadRoute(SavedRoute route) {
        if (route == null) return;
        activeRoute = route;
        activeReversed = false;
        config.routesRenderEnabled = true;

        // Start from nearest point so you can jump into a loop anywhere
        Minecraft mc = Minecraft.getMinecraft();
        int bestIdx = 0;
        if (mc.thePlayer != null && !route.nodes.isEmpty()) {
            double bestDist = Double.MAX_VALUE;
            for (int i = 0; i < route.nodes.size(); i++) {
                PathNode n = route.nodes.get(i);
                double d = CompassTracker.distance3D(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, n.x, n.y, n.z);
                if (d < bestDist) {
                    bestDist = d;
                    bestIdx = i;
                }
            }
        }
        activeNodeIndex = bestIdx;
        CompassTracker.sendChat(EnumChatFormatting.GREEN + "Loaded route: "
                + EnumChatFormatting.AQUA + route.name
                + EnumChatFormatting.GRAY + " (" + route.nodes.size() + " pts)");
    }

    public boolean loadRouteByName(String query) {
        if (query == null || query.trim().isEmpty()) return false;
        String q = query.trim().toLowerCase(Locale.US);

        // Check CH routes first when in CH, then SkyBlock routes
        for (SavedRoute r : chRoutes) {
            if (r.name.toLowerCase(Locale.US).contains(q)) {
                loadRoute(r);
                return true;
            }
        }
        for (SavedRoute r : sbRoutes) {
            if (r.name.toLowerCase(Locale.US).contains(q)) {
                loadRoute(r);
                return true;
            }
        }
        return false;
    }

    public void unloadRoute() {
        if (activeRoute != null) {
            String old = activeRoute.name;
            activeRoute = null;
            activeNodeIndex = 0;
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Unloaded route: " + EnumChatFormatting.AQUA + old);
        }
    }

    public void deleteRoute(SavedRoute route) {
        if (route == null) return;
        if (activeRoute == route) {
            activeRoute = null;
            activeNodeIndex = 0;
        }
        if (route.scope == RouteScope.CRYSTAL_HOLLOWS) {
            chRoutes.remove(route);
        } else {
            sbRoutes.remove(route);
            savePermanentRoutes();
        }
        CompassTracker.sendChat(EnumChatFormatting.RED + "Deleted route: " + EnumChatFormatting.AQUA + route.name);
    }

    public void toggleRouteLoop(SavedRoute route) {
        if (route == null) return;
        route.loop = !route.loop;
        if (route.scope == RouteScope.SKYBLOCK) {
            savePermanentRoutes();
        }
    }

    public void toggleActiveReversed() {
        activeReversed = !activeReversed;
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "Route direction: "
                + (activeReversed ? EnumChatFormatting.YELLOW + "Reversed" : EnumChatFormatting.GREEN + "Forward"));
    }

    public void advanceActiveNode() {
        if (activeRoute == null || activeRoute.nodes.isEmpty()) return;
        int size = activeRoute.nodes.size();
        if (activeReversed) {
            activeNodeIndex--;
            if (activeNodeIndex < 0) {
                activeNodeIndex = activeRoute.loop ? (size - 1) : 0;
            }
        } else {
            activeNodeIndex++;
            if (activeNodeIndex >= size) {
                activeNodeIndex = activeRoute.loop ? 0 : (size - 1);
            }
        }
    }

    // --- Tick Update (Path Recording + Auto-Advance + Lobby Check) ---

    public void onClientTick(Minecraft mc) {
        if (mc.theWorld == null || mc.thePlayer == null) return;

        // 1. Check Crystal Hollows lobby change -> auto-clear CH routes
        if (crystalState.isInCrystalHollows()) {
            String curLobby = crystalState.getLobbyId();
            if (curLobby != null && !curLobby.isEmpty()) {
                if (!lastChLobbyId.isEmpty() && !lastChLobbyId.equalsIgnoreCase(curLobby)) {
                    clearCrystalHollowsRoutes(true);
                }
                lastChLobbyId = curLobby;
            }
        }

        // 2. Auto Path Detection while Recording
        if (isRecording() && !paused) {
            double px = mc.thePlayer.posX;
            double py = mc.thePlayer.posY;
            double pz = mc.thePlayer.posZ;
            double dist = CompassTracker.distance3D(px, py, pz, lastRecX, lastRecY, lastRecZ);

            float yawDiff = Math.abs(wrapAngle(mc.thePlayer.rotationYaw - lastRecYaw));
            boolean teleportJump = dist >= 6.0;
            boolean spacingReached = dist >= config.routeRecordSpacing;
            boolean sharpTurn = dist >= 1.8 && yawDiff >= 45.0F;
            boolean verticalShift = dist >= 2.0 && Math.abs(py - lastRecY) >= 1.6;

            if (teleportJump || spacingReached || sharpTurn || verticalShift) {
                if (recordingRoute.nodes.size() < 600) {
                    double nx = Math.floor(px) + 0.5;
                    double ny = Math.floor(py);
                    double nz = Math.floor(pz) + 0.5;
                    recordingRoute.nodes.add(new PathNode(nx, ny, nz, teleportJump));
                    lastRecX = nx;
                    lastRecY = ny;
                    lastRecZ = nz;
                    lastRecYaw = mc.thePlayer.rotationYaw;
                } else {
                    CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Max 600 nodes reached - stopping & saving route.");
                    stopRecording(true);
                }
            }
        }

        // 3. Auto-Advance along Loaded Route
        if (config.routesRenderEnabled && activeRoute != null && !activeRoute.nodes.isEmpty()) {
            int idx = getActiveNodeIndex();
            PathNode target = activeRoute.nodes.get(idx);
            double dist = CompassTracker.distance3D(
                    mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ,
                    target.x, target.y, target.z
            );
            if (dist <= 3.4 && activeRoute.nodes.size() > 1) {
                advanceActiveNode();
            }
        }
    }

    // --- Persistence for Permanent SkyBlock Routes ---

    public void savePermanentRoutes() {
        BufferedWriter bw = null;
        try {
            bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(permanentFile), "UTF-8"));
            for (SavedRoute r : sbRoutes) {
                StringBuilder sb = new StringBuilder();
                sb.append(cleanToken(r.name)).append("|")
                        .append(cleanToken(r.areaTag)).append("|")
                        .append(r.loop).append("|");
                for (int i = 0; i < r.nodes.size(); i++) {
                    PathNode n = r.nodes.get(i);
                    if (i > 0) sb.append(";");
                    sb.append(String.format(Locale.US, "%.1f,%.1f,%.1f,%d", n.x, n.y, n.z, n.stopPoint ? 1 : 0));
                }
                bw.write(sb.toString());
                bw.newLine();
            }
        } catch (IOException ignored) {
        } finally {
            if (bw != null) {
                try {
                    bw.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void loadPermanentRoutes() {
        sbRoutes.clear();
        if (!permanentFile.exists()) return;
        BufferedReader br = null;
        try {
            br = new BufferedReader(new InputStreamReader(new FileInputStream(permanentFile), "UTF-8"));
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] parts = line.split("\\|", -1);
                if (parts.length < 4) continue;
                String name = parts[0].trim();
                String area = parts[1].trim();
                boolean loop = Boolean.parseBoolean(parts[2].trim());
                SavedRoute route = new SavedRoute(name, RouteScope.SKYBLOCK, area, loop);

                if (!parts[3].trim().isEmpty()) {
                    String[] nodeEntries = parts[3].split(";");
                    for (String ne : nodeEntries) {
                        String[] coords = ne.split(",");
                        if (coords.length >= 3) {
                            try {
                                double x = Double.parseDouble(coords[0].trim());
                                double y = Double.parseDouble(coords[1].trim());
                                double z = Double.parseDouble(coords[2].trim());
                                boolean stop = coords.length >= 4 && "1".equals(coords[3].trim());
                                route.nodes.add(new PathNode(x, y, z, stop));
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                }
                if (!route.nodes.isEmpty()) {
                    sbRoutes.add(route);
                }
            }
        } catch (IOException ignored) {
        } finally {
            if (br != null) {
                try {
                    br.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private String detectAreaTag(Minecraft mc, RouteScope scope) {
        if (scope == RouteScope.CRYSTAL_HOLLOWS) {
            String lob = crystalState.getLobbyId();
            return (lob != null && !lob.isEmpty()) ? ("CH [" + lob + "]") : "Crystal Hollows";
        }
        // Read Tab list "Area: <island>" for SkyBlock permanent routes
        if (mc.getNetHandler() != null) {
            Collection<NetworkPlayerInfo> infos = mc.getNetHandler().getPlayerInfoMap();
            if (infos != null) {
                for (NetworkPlayerInfo info : infos) {
                    if (info == null) continue;
                    String raw = null;
                    if (info.getDisplayName() != null) {
                        raw = info.getDisplayName().getUnformattedText();
                    } else if (info.getGameProfile() != null && info.getGameProfile().getName() != null) {
                        raw = ScorePlayerTeam.formatPlayerName(info.getPlayerTeam(), info.getGameProfile().getName());
                    }
                    if (raw != null) {
                        String clean = CrystalState.stripClean(raw);
                        if (clean.startsWith("area:")) {
                            String area = raw.replaceAll("§.", "").replaceAll("[^\\x20-\\x7E]", "").trim();
                            int idx = area.indexOf(':');
                            if (idx >= 0 && idx + 1 < area.length()) {
                                return area.substring(idx + 1).trim();
                            }
                        }
                    }
                }
            }
        }
        return "SkyBlock";
    }

    private static String cleanToken(String s) {
        if (s == null) return "";
        return s.replace("|", "").replace(";", "").trim();
    }

    private static float wrapAngle(float angle) {
        angle = angle % 360.0F;
        if (angle >= 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }
}