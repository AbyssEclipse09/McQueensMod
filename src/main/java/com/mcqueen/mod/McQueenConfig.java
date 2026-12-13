package com.mcqueen.mod;

import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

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

    public static class CustomItemData {
        public String customName;
        public String note;
        // 0 = Default, 1 = Force ON, 2 = Force OFF
        public int glintMode;
        // 0 = Default, 1..7 = Color presets, 8 = Chroma
        public int glintColorIdx;
        // -1 = Default, -2 = Chroma, >=0 = RGB hex color for Leather Armor
        public int armorDyeColor;
        // "" = Default, or "skull:...", "minecraft:...", "repo:..." for Custom Item Image!
        public String customIcon;

        public CustomItemData(String customName, String note) {
            this(customName, note, 0, 0, -1, "");
        }

        public CustomItemData(String customName, String note, int glintMode, int glintColorIdx, int armorDyeColor) {
            this(customName, note, glintMode, glintColorIdx, armorDyeColor, "");
        }

        public CustomItemData(String customName, String note, int glintMode, int glintColorIdx, int armorDyeColor, String customIcon) {
            this.customName = customName == null ? "" : customName;
            this.note = note == null ? "" : note;
            this.glintMode = glintMode;
            this.glintColorIdx = glintColorIdx;
            this.armorDyeColor = armorDyeColor;
            this.customIcon = customIcon == null ? "" : customIcon;
        }
    }

    public static final String[] COLOR_NAMES = {
            "Cyan", "Green", "Gold", "Red", "Purple", "Pink", "White", "Rainbow"
    };

    public static final String[] INV_BTN_STYLES = {
            "NEU Dark", "Vanilla Slot", "Matte NEF", "Gold Ornate", "Transparent"
    };

    public static final String[] ENCHANT_COLOR_NAMES = {
            "Bold Pink", "Gold", "Aqua", "Red", "Green", "Bold Gold"
    };

    public static final String[] ENCHANT_COLOR_CODES = {
            "\u00a7d\u00a7l", "\u00a76", "\u00a7b", "\u00a7c", "\u00a7a", "\u00a76\u00a7l"
    };

    public static final String[] GLINT_MODE_NAMES = {
            "Default", "Force ON", "Force OFF"
    };

    public static final String[] GLINT_COLOR_NAMES = {
            "Default", "Aqua", "Gold", "Red", "Green", "Pink", "Purple", "White", "Chroma"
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

    // Crystal Hollows Utilities (v2.0 + v5.0)
    public boolean blockScanEnabled = true;
    public boolean metalDetectorEnabled = true;
    public boolean rareMobRadarEnabled = true;
    public boolean chestEspEnabled = true;
    public boolean chatCoordsEnabled = true;
    public boolean routeEnabled = false;
    public boolean fullBlockGemstonePanes = true;

    // HUDs & Positions (v2.0 + v5.0)
    public boolean timerHudEnabled = true;
    public int hudX = 10;
    public int hudY = 10;

    public boolean checklistHudEnabled = true;
    public boolean lobbyDayEnabled = true;
    public int checklistX = 10;
    public int checklistY = 34;

    // v5.0 Pinned Recipe Live Material Tracker HUD
    public boolean pinnedRecipeHudEnabled = true;
    public String pinnedRecipeId = "";
    public int pinnedRecipeVariant = 0;
    public int pinnedHudX = 10;
    public int pinnedHudY = 82;

    // v3.0 Route Recorder Settings
    public boolean routesRenderEnabled = true;
    public boolean routeShowLines = true;
    public boolean routeLoopDefault = true;
    public float routeRecordSpacing = 3.0F;

    // v3.0 - v5.0 Inventory Quick Buttons
    public boolean invButtonsEnabled = true;
    public boolean hidePotionEffects = true;
    public boolean invButtonsInChests = false;
    public boolean invButtonGridSnap = true;
    public int invButtonStyle = 0;
    public final List<InvButton> invButtons = new ArrayList<InvButton>();

    // v4.0 - v5.0 Recipe Panel, NEU Bottom Toolbar & Quick Forge
    public boolean recipePanelEnabled = true;
    public boolean recipePanelCollapsed = false;
    public boolean recipePanelInChests = true;
    public int recipePanelCols = 7;
    public boolean toolbarEnabled = true;
    public boolean toolbarQuickCommands = true;
    public boolean searchHighlightEnabled = true;
    public boolean recipeUsesTapMode = false; // false = Tap opens Recipe (R), true = Tap opens Uses (U)
    public int quickForgeLevel = 0; // HotM Quick Forge 0..20
    public final Set<String> favoriteItems = new HashSet<String>();

    // v4.0 - v5.0 Slot Locking & Binding (L key + 1-Tap Mobile Lock Mode)
    public boolean slotLockEnabled = true;
    public boolean slotLockInMenus = true;
    public final Set<Integer> lockedSlots = new HashSet<Integer>();
    public final Map<Integer, Integer> slotBindings = new HashMap<Integer, Integer>();

    // v4.0 - v5.0 Full NEU Item Customizer
    public boolean customizerEnabled = true;
    public boolean showCustomHotbarName = true;
    public final Map<String, CustomItemData> customItems = new HashMap<String, CustomItemData>();

    // v4.0 Custom Enchant Colors
    public boolean enchantColorsEnabled = true;
    public boolean highlightUltimateEnchants = true;
    public boolean highlightMaxedEnchants = true;
    public int ultimateColorIdx = 0;
    public int maxedColorIdx = 1;
    public final List<String> customEnchantRules = new ArrayList<String>();

    // Legacy route list
    public final List<RoutePoint> routePoints = new ArrayList<RoutePoint>();

    private final File configFile;

    public McQueenConfig() {
        File dir = new File(Minecraft.getMinecraft().mcDataDir, "config");
        if (!dir.exists()) dir.mkdirs();
        this.configFile = new File(dir, "mcqueensmod.cfg");
        load();
    }

    public String getColorPresetName() {
        return COLOR_NAMES[clampInt(beamColorIndex, 0, COLOR_NAMES.length - 1)];
    }

    public void cycleBeamColor() {
        beamColorIndex = (beamColorIndex + 1) % COLOR_NAMES.length;
        save();
    }

    public String getInvButtonStyleName() {
        return INV_BTN_STYLES[clampInt(invButtonStyle, 0, INV_BTN_STYLES.length - 1)];
    }

    public void cycleInvButtonStyle() {
        invButtonStyle = (invButtonStyle + 1) % INV_BTN_STYLES.length;
        save();
    }

    public void cycleRecipeCols() {
        recipePanelCols++;
        if (recipePanelCols > 8 || recipePanelCols < 4) recipePanelCols = 4;
        save();
    }

    public void cycleRecordSpacing() {
        if (routeRecordSpacing < 2.4F) routeRecordSpacing = 3.0F;
        else if (routeRecordSpacing < 4.0F) routeRecordSpacing = 5.0F;
        else routeRecordSpacing = 2.0F;
        save();
    }

    public void stepQuickForgeLevel(int delta) {
        quickForgeLevel = clampInt(quickForgeLevel + delta, 0, 20);
        save();
    }

    public double getQuickForgeReductionPercent() {
        if (quickForgeLevel <= 0) return 0.0;
        if (quickForgeLevel >= 20) return 30.0;
        return 10.0 + (quickForgeLevel * 0.5);
    }

    public int applyQuickForgeSeconds(int baseSeconds) {
        if (baseSeconds <= 0 || quickForgeLevel <= 0) return baseSeconds;
        double mult = 1.0 - (getQuickForgeReductionPercent() / 100.0);
        return Math.max(1, (int) Math.round(baseSeconds * mult));
    }

    public String getUltimateColorName() {
        return ENCHANT_COLOR_NAMES[clampInt(ultimateColorIdx, 0, ENCHANT_COLOR_NAMES.length - 1)];
    }

    public String getUltimateColorCode() {
        return ENCHANT_COLOR_CODES[clampInt(ultimateColorIdx, 0, ENCHANT_COLOR_CODES.length - 1)];
    }

    public String getMaxedColorName() {
        return ENCHANT_COLOR_NAMES[clampInt(maxedColorIdx, 0, ENCHANT_COLOR_NAMES.length - 1)];
    }

    public String getMaxedColorCode() {
        return ENCHANT_COLOR_CODES[clampInt(maxedColorIdx, 0, ENCHANT_COLOR_CODES.length - 1)];
    }

    public void cycleUltimateColor() {
        ultimateColorIdx = (ultimateColorIdx + 1) % ENCHANT_COLOR_CODES.length;
        save();
    }

    public void cycleMaxedColor() {
        maxedColorIdx = (maxedColorIdx + 1) % ENCHANT_COLOR_CODES.length;
        save();
    }

    // --- Favorites ---

    public boolean isFavoriteItem(String id) {
        return id != null && favoriteItems.contains(id.toUpperCase());
    }

    public boolean toggleFavoriteItem(String id) {
        if (id == null || id.isEmpty()) return false;
        String key = id.toUpperCase();
        boolean added;
        if (favoriteItems.contains(key)) {
            favoriteItems.remove(key);
            added = false;
        } else {
            favoriteItems.add(key);
            added = true;
        }
        save();
        return added;
    }

    // --- Pinned Recipe ---

    public boolean isRecipePinned(String id) {
        return id != null && !id.isEmpty() && id.equalsIgnoreCase(pinnedRecipeId);
    }

    public void setPinnedRecipe(String id, int variant) {
        this.pinnedRecipeId = (id == null) ? "" : id.toUpperCase();
        this.pinnedRecipeVariant = Math.max(0, variant);
        this.pinnedRecipeHudEnabled = !this.pinnedRecipeId.isEmpty();
        save();
    }

    public void clearPinnedRecipe() {
        this.pinnedRecipeId = "";
        this.pinnedRecipeVariant = 0;
        save();
    }

    // --- Slot Locking & Binding ---

    public boolean isSlotLocked(int playerSlotIdx) {
        return lockedSlots.contains(playerSlotIdx);
    }

    public boolean toggleLockedSlot(int playerSlotIdx) {
        boolean locked;
        if (lockedSlots.contains(playerSlotIdx)) {
            lockedSlots.remove(playerSlotIdx);
            locked = false;
        } else {
            lockedSlots.add(playerSlotIdx);
            locked = true;
        }
        save();
        return locked;
    }

    public void bindSlots(int invSlot, int hotbarSlot) {
        unbindSlot(invSlot);
        unbindSlot(hotbarSlot);
        slotBindings.put(invSlot, hotbarSlot);
        save();
    }

    public void unbindSlot(int slotIdx) {
        slotBindings.remove(slotIdx);
        Integer keyToRemove = null;
        for (Map.Entry<Integer, Integer> e : slotBindings.entrySet()) {
            if (e.getValue() == slotIdx) {
                keyToRemove = e.getKey();
                break;
            }
        }
        if (keyToRemove != null) slotBindings.remove(keyToRemove);
        save();
    }

    public int getBoundPartner(int slotIdx) {
        Integer h = slotBindings.get(slotIdx);
        if (h != null) return h;
        for (Map.Entry<Integer, Integer> e : slotBindings.entrySet()) {
            if (e.getValue() == slotIdx) return e.getKey();
        }
        return -1;
    }

    // --- Inventory Button Presets & Clipboard Share ---

    public void resetDefaultInvButtons() {
        applyInvPreset(0);
    }

    public void applyInvPreset(int preset) {
        invButtons.clear();
        if (preset == 1) {
            // Crystal Hollows Pro
            invButtons.add(new InvButton("Crystal Nucleus", "/warp cn", "skull:nucleus", -24, 2, true));
            invButtons.add(new InvButton("Crystal Hollows", "/warp hollows", "skull:hollows", -24, 25, true));
            invButtons.add(new InvButton("Dwarven Mines", "/warp mines", "skull:dwarven", -24, 48, true));
            invButtons.add(new InvButton("Dwarven Forge", "/warp forge", "skull:forge", -24, 71, true));
            invButtons.add(new InvButton("Bazaar", "/bz", "skull:bazaar", -24, 94, true));
            invButtons.add(new InvButton("Ender Chest", "/ec", "minecraft:ender_chest", -24, 117, true));
            invButtons.add(new InvButton("Wardrobe", "/wardrobe", "minecraft:golden_chestplate", -24, 140, true));
            // Inner 2x2 Crafting Area (NEU Style)
            invButtons.add(new InvButton("Crafting Table", "/craft", "minecraft:crafting_table", 86, 24, true));
            invButtons.add(new InvButton("Pets", "/pets", "skull:pets", 108, 24, true));
            invButtons.add(new InvButton("Clear Beacons", "/mq c", "minecraft:barrier", 86, 46, true));
            invButtons.add(new InvButton("Share Coords", "/mq s", "minecraft:compass", 108, 46, true));
        } else if (preset == 2) {
            // Slayer & Dungeon
            invButtons.add(new InvButton("Dungeon Hub", "/warp dhub", "skull:dungeon_hub", -24, 2, true));
            invButtons.add(new InvButton("Crimson Isle", "/warp isle", "skull:crimson", -24, 25, true));
            invButtons.add(new InvButton("The End", "/warp end", "skull:end", -24, 48, true));
            invButtons.add(new InvButton("Wardrobe", "/wardrobe", "minecraft:diamond_chestplate", -24, 71, true));
            invButtons.add(new InvButton("Pets", "/pets", "skull:pets", -24, 94, true));
            invButtons.add(new InvButton("Storage", "/storage", "skull:storage", -24, 117, true));
            invButtons.add(new InvButton("Bazaar", "/bz", "skull:bazaar", -24, 140, true));
            invButtons.add(new InvButton("Auction House", "/ah", "skull:auction", 86, 24, true));
            invButtons.add(new InvButton("Craft", "/craft", "minecraft:crafting_table", 108, 24, true));
        } else {
            // Preset 0: Exact NEU Classic (Top Row + Inner 2x2 + Right Column)
            invButtons.add(new InvButton("SkyBlock Hub", "/warp hub", "skull:hub", 180, 2, true));
            invButtons.add(new InvButton("Private Island", "/warp home", "skull:island", 180, 25, true));
            invButtons.add(new InvButton("Dungeon Hub", "/warp dhub", "skull:dungeon_hub", 180, 48, true));
            invButtons.add(new InvButton("Crystal Nucleus", "/warp cn", "skull:nucleus", 180, 71, true));
            invButtons.add(new InvButton("Bazaar", "/bz", "skull:bazaar", 180, 94, true));
            invButtons.add(new InvButton("Auction House", "/ah", "skull:auction", 180, 117, true));
            invButtons.add(new InvButton("Storage / EC", "/ec", "minecraft:ender_chest", 180, 140, true));
            // Inner 2x2 Crafting Area (Zero overlap with potion boxes!)
            invButtons.add(new InvButton("Crafting Table", "/craft", "minecraft:crafting_table", 86, 24, true));
            invButtons.add(new InvButton("Wardrobe", "/wardrobe", "minecraft:diamond_chestplate", 108, 24, true));
            invButtons.add(new InvButton("Pets", "/pets", "skull:pets", 86, 46, true));
            invButtons.add(new InvButton("McQueen Menu", "/mq", "skull:settings", 108, 46, true));
            // Top Edge
            invButtons.add(new InvButton("Clear Beacons", "/mq c", "minecraft:barrier", 2, -24, true));
            invButtons.add(new InvButton("Share Coords", "/mq s", "minecraft:compass", 25, -24, true));
        }
    }

    public String exportInvButtons() {
        StringBuilder sb = new StringBuilder("MQBTN5:");
        for (int i = 0; i < invButtons.size(); i++) {
            InvButton b = invButtons.get(i);
            if (i > 0) sb.append(";;");
            sb.append(escape(b.label)).append("|")
                    .append(escape(b.command)).append("|")
                    .append(escape(b.iconItem)).append("|")
                    .append(b.relX).append("|")
                    .append(b.relY).append("|")
                    .append(b.enabled);
        }
        return sb.toString();
    }

    public boolean importInvButtons(String raw) {
        if (raw == null) return false;
        String s = raw.trim();
        if (s.startsWith("MQBTN5:") || s.startsWith("MQBTN4:")) s = s.substring(7);
        if (s.isEmpty()) return false;
        List<InvButton> parsed = parseInvButtonsString(s);
        if (parsed.isEmpty()) return false;
        invButtons.clear();
        invButtons.addAll(parsed);
        save();
        return true;
    }

    private static List<InvButton> parseInvButtonsString(String rawBtns) {
        List<InvButton> out = new ArrayList<InvButton>();
        if (rawBtns == null || rawBtns.trim().isEmpty()) return out;
        String[] entries = rawBtns.split(";;");
        for (String entry : entries) {
            String[] parts = entry.split("\\|", -1);
            if (parts.length >= 6) {
                try {
                    out.add(new InvButton(
                            unescape(parts[0]), unescape(parts[1]), unescape(parts[2]),
                            Integer.parseInt(parts[3].trim()), Integer.parseInt(parts[4].trim()),
                            Boolean.parseBoolean(parts[5].trim())
                    ));
                } catch (NumberFormatException ignored) {}
            }
        }
        return out;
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
            fullBlockGemstonePanes = getBool(p, "fullBlockGemstonePanes", true);

            timerHudEnabled = getBool(p, "timerHudEnabled", true);
            hudX = getInt(p, "hudX", 10);
            hudY = getInt(p, "hudY", 10);

            checklistHudEnabled = getBool(p, "checklistHudEnabled", true);
            lobbyDayEnabled = getBool(p, "lobbyDayEnabled", true);
            checklistX = getInt(p, "checklistX", 10);
            checklistY = getInt(p, "checklistY", 34);

            pinnedRecipeHudEnabled = getBool(p, "pinnedRecipeHudEnabled", true);
            pinnedRecipeId = p.getProperty("pinnedRecipeId", "").trim();
            pinnedRecipeVariant = Math.max(0, getInt(p, "pinnedRecipeVariant", 0));
            pinnedHudX = getInt(p, "pinnedHudX", 10);
            pinnedHudY = getInt(p, "pinnedHudY", 82);

            routesRenderEnabled = getBool(p, "routesRenderEnabled", true);
            routeShowLines = getBool(p, "routeShowLines", true);
            routeLoopDefault = getBool(p, "routeLoopDefault", true);
            routeRecordSpacing = getFloat(p, "routeRecordSpacing", 3.0F);
            if (routeRecordSpacing < 1.5F || routeRecordSpacing > 10.0F) routeRecordSpacing = 3.0F;

            invButtonsEnabled = getBool(p, "invButtonsEnabled", true);
            hidePotionEffects = getBool(p, "hidePotionEffects", true);
            invButtonsInChests = getBool(p, "invButtonsInChests", false);
            invButtonGridSnap = getBool(p, "invButtonGridSnap", true);
            invButtonStyle = clampInt(getInt(p, "invButtonStyle", 0), 0, INV_BTN_STYLES.length - 1);

            invButtons.clear();
            String rawBtns = p.getProperty("invButtons", null);
            if (rawBtns == null) resetDefaultInvButtons();
            else invButtons.addAll(parseInvButtonsString(rawBtns));

            recipePanelEnabled = getBool(p, "recipePanelEnabled", true);
            recipePanelCollapsed = getBool(p, "recipePanelCollapsed", false);
            recipePanelInChests = getBool(p, "recipePanelInChests", true);
            recipePanelCols = clampInt(getInt(p, "recipePanelCols", 7), 4, 8);
            toolbarEnabled = getBool(p, "toolbarEnabled", true);
            toolbarQuickCommands = getBool(p, "toolbarQuickCommands", true);
            searchHighlightEnabled = getBool(p, "searchHighlightEnabled", true);
            recipeUsesTapMode = getBool(p, "recipeUsesTapMode", false);
            quickForgeLevel = clampInt(getInt(p, "quickForgeLevel", 0), 0, 20);

            favoriteItems.clear();
            String rawFav = p.getProperty("favoriteItems", "");
            if (!rawFav.trim().isEmpty()) {
                for (String tok : rawFav.split(",")) {
                    if (!tok.trim().isEmpty()) favoriteItems.add(tok.trim().toUpperCase());
                }
            }

            slotLockEnabled = getBool(p, "slotLockEnabled", true);
            slotLockInMenus = getBool(p, "slotLockInMenus", true);
            lockedSlots.clear();
            String rawLocks = p.getProperty("lockedSlots", "");
            if (!rawLocks.trim().isEmpty()) {
                for (String tok : rawLocks.split(",")) {
                    try {
                        int idx = Integer.parseInt(tok.trim());
                        if (idx >= 0 && idx < 36) lockedSlots.add(idx);
                    } catch (NumberFormatException ignored) {}
                }
            }

            slotBindings.clear();
            String rawBinds = p.getProperty("slotBindings", "");
            if (!rawBinds.trim().isEmpty()) {
                for (String pair : rawBinds.split(",")) {
                    String[] kv = pair.split(":");
                    if (kv.length == 2) {
                        try {
                            int inv = Integer.parseInt(kv[0].trim());
                            int hb = Integer.parseInt(kv[1].trim());
                            if (inv >= 9 && inv < 36 && hb >= 0 && hb <= 8) slotBindings.put(inv, hb);
                        } catch (NumberFormatException ignored) {}
                    }
                }
            }

            customizerEnabled = getBool(p, "customizerEnabled", true);
            showCustomHotbarName = getBool(p, "showCustomHotbarName", true);
            customItems.clear();
            String rawCust = p.getProperty("customItems", "");
            if (!rawCust.trim().isEmpty()) {
                for (String entry : rawCust.split(";;")) {
                    String[] parts = entry.split("\\|", -1);
                    if (parts.length >= 6) {
                        try {
                            String cIcon = parts.length >= 7 ? parts[6].trim() : "";
                            customItems.put(parts[0].trim(), new CustomItemData(
                                    parts[1], parts[2],
                                    clampInt(Integer.parseInt(parts[3].trim()), 0, 2),
                                    clampInt(Integer.parseInt(parts[4].trim()), 0, GLINT_COLOR_NAMES.length - 1),
                                    Integer.parseInt(parts[5].trim()),
                                    cIcon
                            ));
                        } catch (NumberFormatException ignored) {
                            customItems.put(parts[0].trim(), new CustomItemData(parts[1], parts[2]));
                        }
                    } else if (parts.length >= 3) {
                        customItems.put(parts[0].trim(), new CustomItemData(parts[1], parts[2]));
                    }
                }
            }

            enchantColorsEnabled = getBool(p, "enchantColorsEnabled", true);
            highlightUltimateEnchants = getBool(p, "highlightUltimateEnchants", true);
            highlightMaxedEnchants = getBool(p, "highlightMaxedEnchants", true);
            ultimateColorIdx = clampInt(getInt(p, "ultimateColorIdx", 0), 0, ENCHANT_COLOR_CODES.length - 1);
            maxedColorIdx = clampInt(getInt(p, "maxedColorIdx", 1), 0, ENCHANT_COLOR_CODES.length - 1);
            customEnchantRules.clear();
            String rawRules = p.getProperty("customEnchantRules", "Pristine:5:&6&l;;Efficiency:10:&b&l");
            if (!rawRules.trim().isEmpty()) {
                for (String r : rawRules.split(";;")) {
                    if (!r.trim().isEmpty()) customEnchantRules.add(r.trim());
                }
            }

        } catch (IOException ignored) {
            if (invButtons.isEmpty()) resetDefaultInvButtons();
        } finally {
            if (fis != null) {
                try { fis.close(); } catch (IOException ignored) {}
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
        p.setProperty("fullBlockGemstonePanes", String.valueOf(fullBlockGemstonePanes));

        p.setProperty("timerHudEnabled", String.valueOf(timerHudEnabled));
        p.setProperty("hudX", String.valueOf(hudX));
        p.setProperty("hudY", String.valueOf(hudY));

        p.setProperty("checklistHudEnabled", String.valueOf(checklistHudEnabled));
        p.setProperty("lobbyDayEnabled", String.valueOf(lobbyDayEnabled));
        p.setProperty("checklistX", String.valueOf(checklistX));
        p.setProperty("checklistY", String.valueOf(checklistY));

        p.setProperty("pinnedRecipeHudEnabled", String.valueOf(pinnedRecipeHudEnabled));
        p.setProperty("pinnedRecipeId", pinnedRecipeId == null ? "" : pinnedRecipeId);
        p.setProperty("pinnedRecipeVariant", String.valueOf(pinnedRecipeVariant));
        p.setProperty("pinnedHudX", String.valueOf(pinnedHudX));
        p.setProperty("pinnedHudY", String.valueOf(pinnedHudY));

        p.setProperty("routesRenderEnabled", String.valueOf(routesRenderEnabled));
        p.setProperty("routeShowLines", String.valueOf(routeShowLines));
        p.setProperty("routeLoopDefault", String.valueOf(routeLoopDefault));
        p.setProperty("routeRecordSpacing", String.valueOf(routeRecordSpacing));

        p.setProperty("invButtonsEnabled", String.valueOf(invButtonsEnabled));
        p.setProperty("hidePotionEffects", String.valueOf(hidePotionEffects));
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
        p.setProperty("toolbarEnabled", String.valueOf(toolbarEnabled));
        p.setProperty("toolbarQuickCommands", String.valueOf(toolbarQuickCommands));
        p.setProperty("searchHighlightEnabled", String.valueOf(searchHighlightEnabled));
        p.setProperty("recipeUsesTapMode", String.valueOf(recipeUsesTapMode));
        p.setProperty("quickForgeLevel", String.valueOf(quickForgeLevel));

        StringBuilder favSb = new StringBuilder();
        for (String fid : favoriteItems) {
            if (favSb.length() > 0) favSb.append(",");
            favSb.append(fid);
        }
        p.setProperty("favoriteItems", favSb.toString());

        p.setProperty("slotLockEnabled", String.valueOf(slotLockEnabled));
        p.setProperty("slotLockInMenus", String.valueOf(slotLockInMenus));

        StringBuilder lockSb = new StringBuilder();
        for (Integer slot : lockedSlots) {
            if (lockSb.length() > 0) lockSb.append(",");
            lockSb.append(slot);
        }
        p.setProperty("lockedSlots", lockSb.toString());

        StringBuilder bindSb = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : slotBindings.entrySet()) {
            if (bindSb.length() > 0) bindSb.append(",");
            bindSb.append(e.getKey()).append(":").append(e.getValue());
        }
        p.setProperty("slotBindings", bindSb.toString());

        p.setProperty("customizerEnabled", String.valueOf(customizerEnabled));
        p.setProperty("showCustomHotbarName", String.valueOf(showCustomHotbarName));
        StringBuilder custSb = new StringBuilder();
        for (Map.Entry<String, CustomItemData> e : customItems.entrySet()) {
            if (custSb.length() > 0) custSb.append(";;");
            CustomItemData d = e.getValue();
            custSb.append(escape(e.getKey())).append("|")
                    .append(escape(d.customName)).append("|")
                    .append(escape(d.note)).append("|")
                    .append(d.glintMode).append("|")
                    .append(d.glintColorIdx).append("|")
                    .append(d.armorDyeColor).append("|")
                    .append(escape(d.customIcon));
        }
        p.setProperty("customItems", custSb.toString());

        p.setProperty("enchantColorsEnabled", String.valueOf(enchantColorsEnabled));
        p.setProperty("highlightUltimateEnchants", String.valueOf(highlightUltimateEnchants));
        p.setProperty("highlightMaxedEnchants", String.valueOf(highlightMaxedEnchants));
        p.setProperty("ultimateColorIdx", String.valueOf(ultimateColorIdx));
        p.setProperty("maxedColorIdx", String.valueOf(maxedColorIdx));

        StringBuilder ruleSb = new StringBuilder();
        for (int i = 0; i < customEnchantRules.size(); i++) {
            if (i > 0) ruleSb.append(";;");
            ruleSb.append(escape(customEnchantRules.get(i)));
        }
        p.setProperty("customEnchantRules", ruleSb.toString());

        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(configFile);
            p.store(fos, "McQueen's mod [Fakepixel] v6.0 Config");
        } catch (IOException ignored) {
        } finally {
            if (fos != null) {
                try { fos.close(); } catch (IOException ignored) {}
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
        try { return Integer.parseInt(v.trim()); } catch (NumberFormatException e) { return def; }
    }

    private static float getFloat(Properties p, String key, float def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try { return Float.parseFloat(v.trim()); } catch (NumberFormatException e) { return def; }
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
