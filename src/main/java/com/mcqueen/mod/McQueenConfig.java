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

    public static final String[] COLOR_NAMES = {
            "Cyan", "Green", "Gold", "Red", "Purple", "Pink", "White", "Rainbow"
    };

    // Core & Visuals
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

    // Utilities
    public boolean blockScanEnabled = true;
    public boolean metalDetectorEnabled = true;
    public boolean rareMobRadarEnabled = true;
    public boolean chestEspEnabled = true;
    public boolean chatCoordsEnabled = true;
    public boolean routeEnabled = false;

    // HUDs & Positions
    public boolean timerHudEnabled = true;
    public int hudX = 10;
    public int hudY = 10;

    public boolean checklistHudEnabled = true;
    public boolean lobbyDayEnabled = true;
    public int checklistX = 10;
    public int checklistY = 34;

    // Saved Gemstone Mining Route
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

    public void load() {
        if (!configFile.exists()) {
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
            beamColorIndex = getInt(p, "beamColorIndex", 0);
            if (beamColorIndex < 0 || beamColorIndex >= COLOR_NAMES.length) beamColorIndex = 0;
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

            routePoints.clear();
            String rawRoute = p.getProperty("routePoints", "");
            if (rawRoute != null && !rawRoute.trim().isEmpty()) {
                String[] entries = rawRoute.split(";");
                for (String entry : entries) {
                    String[] parts = entry.trim().split(",");
                    if (parts.length == 3) {
                        try {
                            int rx = Integer.parseInt(parts[0].trim());
                            int ry = Integer.parseInt(parts[1].trim());
                            int rz = Integer.parseInt(parts[2].trim());
                            routePoints.add(new RoutePoint(rx, ry, rz));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        } catch (IOException ignored) {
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

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < routePoints.size(); i++) {
            RoutePoint rp = routePoints.get(i);
            if (i > 0) sb.append(";");
            sb.append(rp.x).append(",").append(rp.y).append(",").append(rp.z);
        }
        p.setProperty("routePoints", sb.toString());

        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(configFile);
            p.store(fos, "McQueen's mod [Fakepixel] v2.0 Config");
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
            }
