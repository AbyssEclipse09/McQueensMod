package com.mcqueen.mod;

import net.minecraft.client.Minecraft;

import java.awt.Color;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Properties;

public class McQueenConfig {

    public static final String[] COLOR_NAMES = new String[]{
            "Cyan", "Red", "Green", "Gold", "Purple", "Pink", "White", "Rainbow"
    };

    public boolean beaconsEnabled = true;
    public int colorIndex = 0;
    public boolean twoClickMode = false;
    public boolean timerHudEnabled = true;
    public int timerX = 10;
    public int timerY = 10;
    public boolean nucleusEnabled = false;
    public boolean autoHideNear = true;
    public boolean debugMode = false;

    private File getConfigFile() {
        File dir = new File(Minecraft.getMinecraft().mcDataDir, "config");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "mcqueensmod.properties");
    }

    public void load() {
        File file = getConfigFile();
        if (!file.exists()) {
            save();
            return;
        }
        Properties props = new Properties();
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            props.load(in);
            beaconsEnabled = Boolean.parseBoolean(props.getProperty("beaconsEnabled", "true"));
            colorIndex = clamp(parseInt(props.getProperty("colorIndex"), 0), 0, COLOR_NAMES.length - 1);
            twoClickMode = Boolean.parseBoolean(props.getProperty("twoClickMode", "false"));
            timerHudEnabled = Boolean.parseBoolean(props.getProperty("timerHudEnabled", "true"));
            timerX = Math.max(2, parseInt(props.getProperty("timerX"), 10));
            timerY = Math.max(2, parseInt(props.getProperty("timerY"), 10));
            nucleusEnabled = Boolean.parseBoolean(props.getProperty("nucleusEnabled", "false"));
            autoHideNear = Boolean.parseBoolean(props.getProperty("autoHideNear", "true"));
            debugMode = Boolean.parseBoolean(props.getProperty("debugMode", "false"));
        } catch (Exception ignored) {
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public void save() {
        File file = getConfigFile();
        Properties props = new Properties();
        props.setProperty("beaconsEnabled", String.valueOf(beaconsEnabled));
        props.setProperty("colorIndex", String.valueOf(colorIndex));
        props.setProperty("twoClickMode", String.valueOf(twoClickMode));
        props.setProperty("timerHudEnabled", String.valueOf(timerHudEnabled));
        props.setProperty("timerX", String.valueOf(timerX));
        props.setProperty("timerY", String.valueOf(timerY));
        props.setProperty("nucleusEnabled", String.valueOf(nucleusEnabled));
        props.setProperty("autoHideNear", String.valueOf(autoHideNear));
        props.setProperty("debugMode", String.valueOf(debugMode));

        FileOutputStream out = null;
        try {
            out = new FileOutputStream(file);
            props.store(out, "McQueen's mod [Fakepixel] Settings");
        } catch (Exception ignored) {
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    public String getColorName() {
        return COLOR_NAMES[clamp(colorIndex, 0, COLOR_NAMES.length - 1)];
    }

    public void cycleColor() {
        colorIndex = (colorIndex + 1) % COLOR_NAMES.length;
        save();
    }

    public float[] getBeamRgb() {
        switch (colorIndex) {
            case 0: return new float[]{0.15F, 0.95F, 1.00F};
            case 1: return new float[]{1.00F, 0.20F, 0.20F};
            case 2: return new float[]{0.20F, 1.00F, 0.30F};
            case 3: return new float[]{1.00F, 0.78F, 0.10F};
            case 4: return new float[]{0.70F, 0.25F, 1.00F};
            case 5: return new float[]{1.00F, 0.38F, 0.78F};
            case 6: return new float[]{1.00F, 1.00F, 1.00F};
            case 7:
                float hue = (System.currentTimeMillis() % 4000L) / 4000.0F;
                int rgb = Color.HSBtoRGB(hue, 0.85F, 1.0F);
                return new float[]{
                        ((rgb >> 16) & 0xFF) / 255.0F,
                        ((rgb >> 8) & 0xFF) / 255.0F,
                        (rgb & 0xFF) / 255.0F
                };
            default:
                return new float[]{0.15F, 0.95F, 1.00F};
        }
    }

    private static int parseInt(String val, int fallback) {
        if (val == null) return fallback;
        try {
            return Integer.parseInt(val.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }
}
