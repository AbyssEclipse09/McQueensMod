package com.mcqueen.mod;

import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class McQueenConfig {

    // Kept for backward compatibility with CompassTracker
    public static class RoutePoint {
        public final int x;
        public final int y;
        public final int z;

        public RoutePoint(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    public static class InvButton {
        public String label;
        public String command;
        public String iconItem;
        public int relX;
        public int relY;
        public boolean enabled;

        public InvButton(String label, String command, String iconItem, int relX, int relY, boolean enabled) {
            this.label = label;
            this.command = command;
            this.iconItem = iconItem;
            this.relX = relX;
            this.relY = relY;
            this.enabled = enabled;
        }
    }

    public static final String[] COLOR_NAMES = {
            "Cyan", "Green", "Gold", "Red", "Purple", "Pink", "White", "Rainbow"
    };

    public static final String[] INV_BTN_STYLES = {
            "NEU Dark", "Glass", "Gold Rim"
    };

    // Core & Visuals (v2.0)
    public boolean enabled = true;
    public boolean twoClickMode = false;
    public boolean nucleusEnabled = true;
    public boolean showCoords = false;
    public boolean autoColorByStructure = true;
    public int beamColorIndex = 0;
    public boolean slimBeam = true;
    public boolean tracerEnabled = false;
    public boolean hideNearEnabled = true;
    public boolean autoHideFinished = true;
    public boolean debugMode = false;

    // Crystal Hollows Utilities (v2.0)
    public boolean blockScanEnabled = true;
    public boolean metalDetectorEnabled = true;
    public boolean rareMobRadarEnabled = true;
    public boolean chestEspEnabled = true;
    public boolean chatCoordsEnabled = true;
    public boolean routeEnabled = false;

    // HUDs & Positions (v2.0)
    public boolean timerHudEnabled = true;
    public int hudX = 10;
    public int hudY = 10;

    public boolean checklistHudEnabled = true;
    public boolean lobbyDayEnabled = true;
    public int checklistX = 10;
    public int checklistY = 34;

    // v3.0 Route Recorder Settings
    public boolean routesRenderEnabled = true;
    public boolean routeShowLines = true;
    public boolean routeLoopDefault = true;
    public float routeRecordSpacing = 3.0F;

    // v3.0 Inventory Quick Buttons
    public boolean invButtonsEnabled = true;
    public boolean invButtonsInChests = false;
    public boolean invButtonGridSnap = true;
    public int invButtonStyle = 0;
    public final List<InvButton> invButtons = new ArrayList<InvButton>();

    // v3.0 Inventory Recipe Panel
    public boolean recipePanelEnabled = true;
    public boolean recipePanelCollapsed = false;
    public boolean recipePanelInChests = false;
    public int recipePanelCols = 5;

    // Legacy route list (kept empty when using v3.0 RouteManager)
    public final List<RoutePoint> routePoints = new ArrayList<RoutePoint>();

    private final File configFile;

    public McQueenConfig() {
        File dir = new File(Minecraft.getMinecraft().mcDataDir, "config");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        this.configFile = new File(dir, "mcqueensmod.cfg");
        load();
    }

    public String getColorPresetName() {
        int idx = beamColorIndex;
        if (idx < 0 || idx >= COLOR_NAMES.length) idx = 0;
        return COLOR_NAMES[idx];
    }

    public void cycleBeamColor() {
        beamColorIndex = (beamColorIndex + 1) % COLOR_NAMES.length;
        save();
    }

    public String getInvButtonStyleName() {
        int idx = invButtonStyle;
        if (idx < 0 || idx >= INV_BTN_STYLES.length) idx = 0;
        return INV_BTN_STYLES[idx];
    }

    public void cycleInvButtonStyle() {
        invButtonStyle = (invButtonStyle + 1) % INV_BTN_STYLES.length;
        save();
    }

    public void cycleRecipeCols() {
        recipePanelCols++;
        if (recipePanelCols > 6 || recipePanelCols < 4) {
            recipePanelCols = 4;
        }
        save();
    }

    public void cycleRecordSpacing() {
        if (routeRecordSpacing < 2.4F) routeRecordSpacing = 3.0F;
        else if (routeRecordSpacing < 4.0F) routeRecordSpacing = 5.0F;
        else routeRecordSpacing = 2.0F;
        save();
    }

    public void resetDefaultInvButtons() {
        invButtons.clear();
        // Left side of inventory (anchored relative to guiLeft / guiTop)
        invButtons.add(new InvButton("Crystal Nucleus", "/warp cn", "minecraft:nether_star", -24, 2, true));
        invButtons.add(new InvButton("Crystal Hollows", "/warp hollows", "minecraft:prismarine_shard", -24, 25, true));
        invButtons.add(new InvButton("Ender Chest", "/ec", "minecraft:ender_chest", -24, 48, true));
        invButtons.add(new InvButton("Bazaar", "/bz", "minecraft:gold_ingot", -24, 71, true));
        invButtons.add(new InvButton("Auction House", "/ah", "minecraft:emerald", -24, 94, true));
        invButtons.add(new InvButton("Wardrobe", "/wardrobe", "minecraft:diamond_chestplate", -24, 117, true));
        invButtons.add(new InvButton("Pets", "/pets", "minecraft:bone", -24, 140, true));
        // Top edge of inventory
        invButtons.add(new InvButton("Clear Beacons", "/mq c", "minecraft:barrier", 2, -24, true));
        invButtons.add(new InvButton("Share Coords", "/mq s", "minecraft:compass", 25, -24, true));
    }

    public void load() {
        if (!configFile.exists()) {
            resetDefaultInvButtons();
            save();
            return;
        }
        Properties p = new Properties();
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(configFile);
            p.load(fis);

            enabled = getBool(p, "enabled", true);
            twoClickMode = getBool(p, "twoClickMode", false);
            nucleusEnabled = getBool(p, "nucleusEnabled", true);
            showCoords = getBool(p, "showCoords", false);
            autoColorByStructure = getBool(p, "autoColorByStructure", true);
            beamColorIndex = clampInt(getInt(p, "beamColorIndex", 0), 0, COLOR_NAMES.length - 1);
            slimBeam = getBool(p, "slimBeam", true);
            tracerEnabled = getBool(p, "tracerEnabled", false);
            hideNearEnabled = getBool(p, "hideNearEnabled", true);
            autoHideFinished = getBool(p, "autoHideFinished", true);
            debugMode = getBool(p, "debugMode", false);

            blockScanEnabled = getBool(p, "blockScanEnabled", true);
            metalDetectorEnabled = getBool(p, "metalDetectorEnabled", true);
            rareMobRadarEnabled = getBool(p, "rareMobRadarEnabled", true);
            chestEspEnabled = getBool(p, "chestEspEnabled", true);
            chatCoordsEnabled = getBool(p, "chatCoordsEnabled", true);
            routeEnabled = getBool(p, "routeEnabled", false);

            timerHudEnabled = getBool(p, "timerHudEnabled", true);
            hudX = getInt(p, "hudX", 10);
            hudY = getInt(p, "hudY", 10);

            checklistHudEnabled = getBool(p, "checklistHudEnabled", true);
            lobbyDayEnabled = getBool(p, "lobbyDayEnabled", true);
            checklistX = getInt(p, "checklistX", 10);
            checklistY = getInt(p, "checklistY", 34);

            // v3.0 Route Settings
            routesRenderEnabled = getBool(p, "routesRenderEnabled", true);
            routeShowLines = getBool(p, "routeShowLines", true);
            routeLoopDefault = getBool(p, "routeLoopDefault", true);
            routeRecordSpacing = getFloat(p, "routeRecordSpacing", 3.0F);
            if (routeRecordSpacing < 1.5F || routeRecordSpacing > 10.0F) routeRecordSpacing = 3.0F;

            // v3.0 Inventory Buttons
            invButtonsEnabled = getBool(p, "invButtonsEnabled", true);
            invButtonsInChests = getBool(p, "invButtonsInChests", false);
            invButtonGridSnap = getBool(p, "invButtonGridSnap", true);
            invButtonStyle = clampInt(getInt(p, "invButtonStyle", 0), 0, INV_BTN_STYLES.length - 1);

            invButtons.clear();
            String rawBtns = p.getProperty("invButtons", null);
            if (rawBtns == null) {
                resetDefaultInvButtons();
            } else if (!rawBtns.trim().isEmpty()) {
                String[] entries = rawBtns.split(";;");
                for (String entry : entries) {
                    String[] parts = entry.split("\\|", -1);
                    if (parts.length >= 6) {
                        try {
                            String label = unescape(parts[0]);
                            String cmd = unescape(parts[1]);
                            String icon = unescape(parts[2]);
                            int rx = Integer.parseInt(parts[3].trim());
                            int ry = Integer.parseInt(parts[4].trim());
                            boolean en = Boolean.parseBoolean(parts[5].trim());
                            invButtons.add(new InvButton(label, cmd, icon, rx, ry, en));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }

            // v3.0 Recipe Panel
            recipePanelEnabled = getBool(p, "recipePanelEnabled", true);
            recipePanelCollapsed = getBool(p, "recipePanelCollapsed", false);
            recipePanelInChests = getBool(p, "recipePanelInChests", false);
            recipePanelCols = clampInt(getInt(p, "recipePanelCols", 5), 4, 6);

        } catch (IOException ignored) {
            if (invButtons.isEmpty()) resetDefaultInvButtons();
        } finally {
            if (fis != null) {
                try {
                    fis.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void save() {
        Properties p = new Properties();
        p.setProperty("enabled", String.valueOf(enabled));
        p.setProperty("twoClickMode", String.valueOf(twoClickMode));
        p.setProperty("nucleusEnabled", String.valueOf(nucleusEnabled));
        p.setProperty("showCoords", String.valueOf(showCoords));
        p.setProperty("autoColorByStructure", String.valueOf(autoColorByStructure));
        p.setProperty("beamColorIndex", String.valueOf(beamColorIndex));
        p.setProperty("slimBeam", String.valueOf(slimBeam));
        p.setProperty("tracerEnabled", String.valueOf(tracerEnabled));
        p.setProperty("hideNearEnabled", String.valueOf(hideNearEnabled));
        p.setProperty("autoHideFinished", String.valueOf(autoHideFinished));
        p.setProperty("debugMode", String.valueOf(debugMode));

        p.setProperty("blockScanEnabled", String.valueOf(blockScanEnabled));
        p.setProperty("metalDetectorEnabled", String.valueOf(metalDetectorEnabled));
        p.setProperty("rareMobRadarEnabled", String.valueOf(rareMobRadarEnabled));
        p.setProperty("chestEspEnabled", String.valueOf(chestEspEnabled));
        p.setProperty("chatCoordsEnabled", String.valueOf(chatCoordsEnabled));
        p.setProperty("routeEnabled", String.valueOf(routeEnabled));

        p.setProperty("timerHudEnabled", String.valueOf(timerHudEnabled));
        p.setProperty("hudX", String.valueOf(hudX));
        p.setProperty("hudY", String.valueOf(hudY));

        p.setProperty("checklistHudEnabled", String.valueOf(checklistHudEnabled));
        p.setProperty("lobbyDayEnabled", String.valueOf(lobbyDayEnabled));
        p.setProperty("checklistX", String.valueOf(checklistX));
        p.setProperty("checklistY", String.valueOf(checklistY));

        p.setProperty("routesRenderEnabled", String.valueOf(routesRenderEnabled));
        p.setProperty("routeShowLines", String.valueOf(routeShowLines));
        p.setProperty("routeLoopDefault", String.valueOf(routeLoopDefault));
        p.setProperty("routeRecordSpacing", String.valueOf(routeRecordSpacing));

        p.setProperty("invButtonsEnabled", String.valueOf(invButtonsEnabled));
        p.setProperty("invButtonsInChests", String.valueOf(invButtonsInChests));
        p.setProperty("invButtonGridSnap", String.valueOf(invButtonGridSnap));
        p.setProperty("invButtonStyle", String.valueOf(invButtonStyle));

        StringBuilder btnSb = new StringBuilder();
        for (int i = 0; i < invButtons.size(); i++) {
            InvButton b = invButtons.get(i);
            if (i > 0) btnSb.append(";;");
            btnSb.append(escape(b.label)).append("|")
                    .append(escape(b.command)).append("|")
                    .append(escape(b.iconItem)).append("|")
                    .append(b.relX).append("|")
                    .append(b.relY).append("|")
                    .append(b.enabled);
        }
        p.setProperty("invButtons", btnSb.toString());

        p.setProperty("recipePanelEnabled", String.valueOf(recipePanelEnabled));
        p.setProperty("recipePanelCollapsed", String.valueOf(recipePanelCollapsed));
        p.setProperty("recipePanelInChests", String.valueOf(recipePanelInChests));
        p.setProperty("recipePanelCols", String.valueOf(recipePanelCols));

        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(configFile);
            p.store(fos, "McQueen's mod [Fakepixel] v3.0 Config");
        } catch (IOException ignored) {
        } finally {
            if (fos != null) {
                try {
                    fos.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("|", "/").replace(";;", " ").trim();
    }

    private static String unescape(String s) {
        return s == null ? "" : s.trim();
    }

    private static boolean getBool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    private static int getInt(Properties p, String key, int def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static float getFloat(Properties p, String key, float def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try {
            return Float.parseFloat(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
