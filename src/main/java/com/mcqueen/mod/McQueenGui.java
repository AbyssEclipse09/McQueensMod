package com.mcqueen.mod;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class McQueenGui extends GuiScreen {

    private interface ClickAction {
        void run();
    }

    private interface BoolGetter {
        boolean get();
    }

    private interface StrGetter {
        String get();
    }

    private static class ClickZone {
        final int x, y, w, h;
        final ClickAction action;

        ClickZone(int x, int y, int w, int h, ClickAction action) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.action = action;
        }

        boolean contains(int mx, int my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private static class SettingCard {
        final int tab;
        final String title;
        final String desc;
        final String searchKey;
        final BoolGetter toggleGetter;
        final StrGetter valueGetter;
        final int pillColor;
        final ClickAction onClick;

        SettingCard(int tab, String title, String desc, BoolGetter toggleGetter, StrGetter valueGetter, int pillColor, ClickAction onClick) {
            this.tab = tab;
            this.title = title;
            this.desc = desc;
            this.searchKey = (title + " " + desc).toLowerCase(Locale.US);
            this.toggleGetter = toggleGetter;
            this.valueGetter = valueGetter;
            this.pillColor = pillColor;
            this.onClick = onClick;
        }
    }

    // 11 Separated NEF-Style Categories
    private static final String[] TABS = {
            "General",
            "Visuals",
            "Hollows",
            "Routes",
            "HUD",
            "Beacons",
            "Inv Btns",
            "Recipes",
            "Slot Lock",
            "Customizer",
            "Enchants"
    };

    private static final int CARD_H = 26;
    private static final int CARD_GAP = 4;

    private final McQueenConfig config;
    private final CompassTracker tracker;
    private final RouteManager routeManager;
    private final RecipeDatabase recipeDb;

    private final List<SettingCard> allCards = new ArrayList<SettingCard>();
    private final List<ClickZone> clickZones = new ArrayList<ClickZone>();

    private int activeTab = 0;
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private int sidebarScroll = 0;

    private GuiTextField searchField;

    // Routes Tab state
    private int routeSection = 0;
    private GuiTextField routeNameField;

    // HUD Tab state
    private int selectedHud = 0;
    private boolean draggingHud = false;

    // Beacons Tab rename state
    private int renamingIndex = -1;
    private GuiTextField renameField;

    // Custom Enchant Rule input
    private GuiTextField ruleField;

    // Layout bounds
    private int panelX, panelY, panelW, panelH;
    private int sideW;
    private int contentX, contentY, contentW, contentH;

    public McQueenGui(McQueenConfig config, CompassTracker tracker, RouteManager routeManager, RecipeDatabase recipeDb) {
        this.config = config;
        this.tracker = tracker;
        this.routeManager = routeManager;
        this.recipeDb = recipeDb;
        buildSettingCards();
    }

    private void buildSettingCards() {
        allCards.clear();

        // --- TAB 0: General ---
        addToggle(0, "Mod Enabled", "Master switch for McQueen's mod features",
                new BoolGetter() { public boolean get() { return config.enabled; } },
                new ClickAction() { public void run() { config.enabled = !config.enabled; config.save(); } });

        addCycle(0, "Compass Tracking Mode", "1-Click instant packet vs 2-Click triangulation",
                new StrGetter() { public String get() { return config.twoClickMode ? "2-Click" : "1-Click"; } },
                0xFF2C3444,
                new ClickAction() { public void run() { config.twoClickMode = !config.twoClickMode; config.save(); } });

        addToggle(0, "Nucleus Beacon", "Show Crystal Nucleus waypoint inside Hollows",
                new BoolGetter() { public boolean get() { return config.nucleusEnabled; } },
                new ClickAction() { public void run() { config.nucleusEnabled = !config.nucleusEnabled; config.save(); } });

        addToggle(0, "Debug Chat Logs", "Print packet coordinates and lobby reset logs",
                new BoolGetter() { public boolean get() { return config.debugMode; } },
                new ClickAction() { public void run() { config.debugMode = !config.debugMode; config.save(); } });

        addCycle(0, "Spawn Test Beacon", "Place a test waypoint 15 blocks ahead",
                new StrGetter() { public String get() { return "Spawn"; } },
                0xFF234538,
                new ClickAction() { public void run() { tracker.spawnTestBeacon(); mc.displayGuiScreen(null); } });

        addCycle(0, "Clear All Beacons", "Remove all beacons including Crystal Nucleus",
                new StrGetter() { public String get() { return "Clear"; } },
                0xFF5A2525,
                new ClickAction() { public void run() { tracker.clearAll(true); } });

        // --- TAB 1: Visuals ---
        addToggle(1, "Show Waypoint Coords", "Show X, Y, Z coordinates under waypoint name",
                new BoolGetter() { public boolean get() { return config.showCoords; } },
                new ClickAction() { public void run() { config.showCoords = !config.showCoords; config.save(); } });

        addToggle(1, "Auto-Color by Structure", "Unique beam color per Crystal Hollows biome",
                new BoolGetter() { public boolean get() { return config.autoColorByStructure; } },
                new ClickAction() { public void run() { config.autoColorByStructure = !config.autoColorByStructure; config.save(); } });

        addCycle(1, "Manual Beam Color", "Color preset when Auto-Color is OFF",
                new StrGetter() { public String get() { return config.getColorPresetName(); } },
                0xFF2C3444,
                new ClickAction() { public void run() { config.cycleBeamColor(); } });

        addCycle(1, "Beam Thickness", "Clean slim beam vs classic wide beam",
                new StrGetter() { public String get() { return config.slimBeam ? "Slim" : "Wide"; } },
                0xFF2C3444,
                new ClickAction() { public void run() { config.slimBeam = !config.slimBeam; config.save(); } });

        addToggle(1, "Target Tracer Line", "Draw line from crosshair to nearest beacon",
                new BoolGetter() { public boolean get() { return config.tracerEnabled; } },
                new ClickAction() { public void run() { config.tracerEnabled = !config.tracerEnabled; config.save(); } });

        addToggle(1, "Hide Beam When Near", "Hide beam within 8 blocks to keep view clear",
                new BoolGetter() { public boolean get() { return config.hideNearEnabled; } },
                new ClickAction() { public void run() { config.hideNearEnabled = !config.hideNearEnabled; config.save(); } });

        addToggle(1, "Auto-Hide Finished Crystals", "Hide beacon once crystal is done in Tab",
                new BoolGetter() { public boolean get() { return config.autoHideFinished; } },
                new ClickAction() { public void run() { config.autoHideFinished = !config.autoHideFinished; config.save(); } });

        // --- TAB 2: Hollows ---
        addToggle(2, "Block & Fairy Grotto Scan", "Auto-detect Fairy Grottos and confirm Divan/Bal",
                new BoolGetter() { public boolean get() { return config.blockScanEnabled; } },
                new ClickAction() { public void run() { config.blockScanEnabled = !config.blockScanEnabled; config.save(); } });

        addToggle(2, "Metal Detector Solver", "Pin buried Mines of Divan treasure after 3 steps",
                new BoolGetter() { public boolean get() { return config.metalDetectorEnabled; } },
                new ClickAction() { public void run() { config.metalDetectorEnabled = !config.metalDetectorEnabled; config.save(); } });

        addToggle(2, "Rare Mob Radar", "Alert & mark Corleone, Key Guardian, Worm/Scatha",
                new BoolGetter() { public boolean get() { return config.rareMobRadarEnabled; } },
                new ClickAction() { public void run() { config.rareMobRadarEnabled = !config.rareMobRadarEnabled; config.save(); } });

        addToggle(2, "Powder Chest Highlighter", "Highlight nearby hard-stone chests & play chime",
                new BoolGetter() { public boolean get() { return config.chestEspEnabled; } },
                new ClickAction() { public void run() { config.chestEspEnabled = !config.chestEspEnabled; config.save(); } });

        addToggle(2, "Chat Coordinate Beacons", "Auto-add waypoints from chat coordinates",
                new BoolGetter() { public boolean get() { return config.chatCoordsEnabled; } },
                new ClickAction() { public void run() { config.chatCoordsEnabled = !config.chatCoordsEnabled; config.save(); } });

        // --- TAB 6: Inventory Quick Buttons ---
        addToggle(6, "Inventory Quick Buttons", "Show NEU-style command icons around inventory",
                new BoolGetter() { public boolean get() { return config.invButtonsEnabled; } },
                new ClickAction() { public void run() { config.invButtonsEnabled = !config.invButtonsEnabled; config.save(); } });

        addCycle(6, "NEU Button & 100+ Icon Editor", "Place, drag, edit icons, presets & copy/paste",
                new StrGetter() { public String get() { return "Open Editor"; } },
                0xFF234538,
                new ClickAction() { public void run() { mc.displayGuiScreen(new InvButtonEditorGui(McQueenGui.this, config, recipeDb)); } });

        addCycle(6, "Quick Button Style", "Visual theme for inventory command buttons",
                new StrGetter() { public String get() { return config.getInvButtonStyleName(); } },
                0xFF2C3444,
                new ClickAction() { public void run() { config.cycleInvButtonStyle(); } });

        addToggle(6, "Show Buttons in Chests", "Display quick buttons on chest GUIs too",
                new BoolGetter() { public boolean get() { return config.invButtonsInChests; } },
                new ClickAction() { public void run() { config.invButtonsInChests = !config.invButtonsInChests; config.save(); } });

        addToggle(6, "Editor Grid Snap", "Snap dragged buttons neatly into aligned rows",
                new BoolGetter() { public boolean get() { return config.invButtonGridSnap; } },
                new ClickAction() { public void run() { config.invButtonGridSnap = !config.invButtonGridSnap; config.save(); } });

        // --- TAB 7: Recipes & NEU Toolbar ---
        addCycle(7, "Sync Full SkyBlock Repo (4,000+)", "1-time download from NEU-REPO, cached offline",
                new StrGetter() { public String get() { return recipeDb.isSyncing() ? "Syncing..." : "Sync Now"; } },
                0xFF234538,
                new ClickAction() { public void run() { recipeDb.syncFromGithubAsync(); } });

        addToggle(7, "Right-Side Recipe Item Grid", "Show searchable SkyBlock item & recipe panel",
                new BoolGetter() { public boolean get() { return config.recipePanelEnabled; } },
                new ClickAction() { public void run() { config.recipePanelEnabled = !config.recipePanelEnabled; config.save(); } });

        addToggle(7, "Bottom NEU Search Toolbar", "Bottom search bar + 1-tap show/hide button",
                new BoolGetter() { public boolean get() { return config.toolbarEnabled; } },
                new ClickAction() { public void run() { config.toolbarEnabled = !config.toolbarEnabled; config.save(); } });

        addToggle(7, "Double-Click Slot Highlight", "Dim non-matching items when double-clicking search",
                new BoolGetter() { public boolean get() { return config.searchHighlightEnabled; } },
                new ClickAction() { public void run() { config.searchHighlightEnabled = !config.searchHighlightEnabled; config.save(); } });

        addToggle(7, "Show Panel in Chests", "Keep item browser visible inside chests/menus",
                new BoolGetter() { public boolean get() { return config.recipePanelInChests; } },
                new ClickAction() { public void run() { config.recipePanelInChests = !config.recipePanelInChests; config.save(); } });

        addCycle(7, "Item Grid Columns", "Number of columns on right-side item browser",
                new StrGetter() { public String get() { return config.recipePanelCols + " Cols"; } },
                0xFF2C3444,
                new ClickAction() { public void run() { config.cycleRecipeCols(); } });

        addCycle(7, "Reload Local / Cached Recipes", "Refresh offline cache + config/mcqueen_recipes/",
                new StrGetter() { public String get() { return recipeDb.getTotalCount() + " Items"; } },
                0xFF2C3444,
                new ClickAction() {
                    public void run() {
                        recipeDb.reloadAll();
                        CompassTracker.sendChat(EnumChatFormatting.GREEN + "Loaded " + recipeDb.getTotalCount() + " SkyBlock items.");
                    }
                });

        // --- TAB 8: Slot Locking & Binding ---
        addToggle(8, "Slot Locking & Binding (L Key)", "Press L to lock slot; hold L + drag to bind hotbar",
                new BoolGetter() { public boolean get() { return config.slotLockEnabled; } },
                new ClickAction() { public void run() { config.slotLockEnabled = !config.slotLockEnabled; config.save(); } });

        addToggle(8, "Protect Locked Slots in Menus", "Prevent moving locked items inside chests/NPCs",
                new BoolGetter() { public boolean get() { return config.slotLockInMenus; } },
                new ClickAction() { public void run() { config.slotLockInMenus = !config.slotLockInMenus; config.save(); } });

        addCycle(8, "Clear All Locked Slots", "Unlock all currently locked inventory slots",
                new StrGetter() { public String get() { return "Clear (" + config.lockedSlots.size() + ")"; } },
                0xFF5A2525,
                new ClickAction() {
                    public void run() {
                        config.lockedSlots.clear();
                        config.save();
                        CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Unlocked all slots.");
                    }
                });

        addCycle(8, "Clear All Slot Bindings", "Remove all hotbar <-> inventory Shift-swap binds",
                new StrGetter() { public String get() { return "Clear (" + config.slotBindings.size() + ")"; } },
                0xFF5A2525,
                new ClickAction() {
                    public void run() {
                        config.slotBindings.clear();
                        config.save();
                        CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Cleared all slot bindings.");
                    }
                });

        // --- TAB 9: Item Customizer ---
        addToggle(9, "Item Customizer Enabled", "Apply custom client-side names & lore tags",
                new BoolGetter() { public boolean get() { return config.customizerEnabled; } },
                new ClickAction() { public void run() { config.customizerEnabled = !config.customizerEnabled; config.save(); } });

        addCycle(9, "Customize Held Item (/mq cust)", "Open live color editor for item in your hand",
                new StrGetter() { public String get() { return "Open"; } },
                0xFF234538,
                new ClickAction() {
                    public void run() {
                        ItemStack held = (mc.thePlayer != null) ? mc.thePlayer.getHeldItem() : null;
                        mc.displayGuiScreen(new ItemCustomizer.CustomizerGui(McQueenGui.this, config, held));
                    }
                });

        addCycle(9, "Reset All Custom Items", "Restore all customized items to server defaults",
                new StrGetter() { public String get() { return "Reset (" + config.customItems.size() + ")"; } },
                0xFF5A2525,
                new ClickAction() {
                    public void run() {
                        config.customItems.clear();
                        config.save();
                        CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Cleared all custom item names.");
                    }
                });

        // --- TAB 10: Custom Enchant Colors ---
        addToggle(10, "Custom Enchant Colors", "Recolor Ultimate & Maxed enchants on tooltips",
                new BoolGetter() { public boolean get() { return config.enchantColorsEnabled; } },
                new ClickAction() { public void run() { config.enchantColorsEnabled = !config.enchantColorsEnabled; config.save(); } });

        addToggle(10, "Highlight Ultimate Enchants", "Stand-out color for Ultimate Wise, Legion, etc.",
                new BoolGetter() { public boolean get() { return config.highlightUltimateEnchants; } },
                new ClickAction() { public void run() { config.highlightUltimateEnchants = !config.highlightUltimateEnchants; config.save(); } });

        addCycle(10, "Ultimate Enchant Color", "Color applied to Ultimate enchantments",
                new StrGetter() { public String get() { return config.getUltimateColorName(); } },
                0xFF3E2447,
                new ClickAction() { public void run() { config.cycleUltimateColor(); } });

        addToggle(10, "Highlight Maxed Enchants", "Stand-out color for Pristine V, Fortune IV, etc.",
                new BoolGetter() { public boolean get() { return config.highlightMaxedEnchants; } },
                new ClickAction() { public void run() { config.highlightMaxedEnchants = !config.highlightMaxedEnchants; config.save(); } });

        addCycle(10, "Maxed Enchant Color", "Color applied to Maxed / T6+ enchantments",
                new StrGetter() { public String get() { return config.getMaxedColorName(); } },
                0xFF47371C,
                new ClickAction() { public void run() { config.cycleMaxedColor(); } });
    }

    private void addToggle(int tab, String title, String desc, BoolGetter getter, ClickAction onClick) {
        allCards.add(new SettingCard(tab, title, desc, getter, null, 0, onClick));
    }

    private void addCycle(int tab, String title, String desc, StrGetter valGetter, int color, ClickAction onClick) {
        allCards.add(new SettingCard(tab, title, desc, null, valGetter, color, onClick));
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        computeLayout();

        String oldSearch = (searchField != null) ? searchField.getText() : "";
        searchField = new GuiTextField(9001, this.fontRendererObj, panelX + panelW - 140, panelY + 6, 114, 14);
        searchField.setMaxStringLength(32);
        searchField.setText(oldSearch);

        String oldRoute = (routeNameField != null) ? routeNameField.getText() : "";
        routeNameField = new GuiTextField(9002, this.fontRendererObj, contentX + 4, contentY + 26, Math.max(70, contentW - 140), 15);
        routeNameField.setMaxStringLength(24);
        routeNameField.setText(oldRoute);

        String oldRule = (ruleField != null) ? ruleField.getText() : "";
        ruleField = new GuiTextField(9004, this.fontRendererObj, contentX + 4, contentY + contentH - 18, Math.max(80, contentW - 76), 14);
        ruleField.setMaxStringLength(36);
        ruleField.setText(oldRule);

        if (renamingIndex >= 0 && renamingIndex < tracker.getAllSavedWaypoints().size()) {
            String prevRename = (renameField != null) ? renameField.getText() : tracker.getAllSavedWaypoints().get(renamingIndex).name;
            renameField = new GuiTextField(9003, this.fontRendererObj, contentX + 20, contentY + 46, Math.max(100, contentW - 40), 18);
            renameField.setMaxStringLength(32);
            renameField.setText(prevRename);
            renameField.setFocused(true);
        } else {
            renamingIndex = -1;
            renameField = null;
        }
    }

    private void computeLayout() {
        panelW = Math.min(420, this.width - 12);
        panelH = Math.min(236, this.height - 12);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        sideW = Math.min(86, Math.max(70, panelW / 5));

        contentX = panelX + sideW + 10;
        contentY = panelY + 34;
        contentW = panelW - sideW - 18;
        contentH = panelH - 42;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        computeLayout();
        clickZones.clear();

        boolean hudPreviewMode = (activeTab == 4 && getSearchQuery().isEmpty());
        drawRect(0, 0, this.width, this.height, hudPreviewMode ? 0x33000000 : 0x77000000);

        // NEF-Style Matte Charcoal Outer Window with Double Hairline Border
        int outerBg = hudPreviewMode ? 0xAA1B1B20 : 0xF51B1B20;
        InventoryOverlay.drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, outerBg, 0xFF3A3A44);
        InventoryOverlay.drawBorderedRect(panelX + 2, panelY + 2, panelX + panelW - 2, panelY + panelH - 2, 0x00000000, 0xFF282830);

        // Header Bar
        drawRect(panelX + 3, panelY + 3, panelX + panelW - 3, panelY + 24, 0xFF212128);
        drawRect(panelX + 3, panelY + 24, panelX + panelW - 3, panelY + 25, 0xFF34343E);
        this.drawCenteredString(this.fontRendererObj,
                EnumChatFormatting.GRAY + "McQueen's mod [Fakepixel] " + EnumChatFormatting.AQUA + "v4.0",
                panelX + sideW + (panelW - sideW) / 2 - 42, panelY + 9, 0xCCCCCC);

        // Top-right Search Field
        int searchW = Math.min(118, Math.max(72, panelW - 230));
        searchField.xPosition = panelX + panelW - searchW - 26;
        searchField.yPosition = panelY + 6;
        searchField.width = searchW;
        searchField.height = 14;
        searchField.drawTextBox();
        if (!searchField.isFocused() && searchField.getText().isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.DARK_GRAY + "Search...", searchField.xPosition + 4, searchField.yPosition + 3, 0x666666);
        }

        // Top-right Close [X]
        int closeX = panelX + panelW - 22;
        int closeY = panelY + 6;
        boolean hovClose = InventoryOverlay.inRect(mouseX, mouseY, closeX, closeY, 15, 14);
        InventoryOverlay.drawBorderedRect(closeX, closeY, closeX + 15, closeY + 14, hovClose ? 0xFF7D2A2A : 0xFF272730, 0xFF42424F);
        this.drawCenteredString(this.fontRendererObj, "X", closeX + 8, closeY + 3, 0xDDDDDD);
        registerClick(closeX, closeY, 15, 14, new ClickAction() {
            public void run() { mc.displayGuiScreen(null); }
        });

        // Left Unboxed NEF-Style Categories Sidebar
        int sideBoxX1 = panelX + 6;
        int sideBoxY1 = panelY + 30;
        int sideBoxX2 = panelX + sideW + 2;
        int sideBoxY2 = panelY + panelH - 6;
        InventoryOverlay.drawBorderedRect(sideBoxX1, sideBoxY1, sideBoxX2, sideBoxY2, hudPreviewMode ? 0x99141418 : 0xFF141418, 0xFF2D2D36);

        this.drawCenteredString(this.fontRendererObj, "Categories", (sideBoxX1 + sideBoxX2) / 2, sideBoxY1 + 5, 0xFF9F7AE8);
        drawRect(sideBoxX1 + 6, sideBoxY1 + 16, sideBoxX2 - 6, sideBoxY1 + 17, 0xFF282832);

        int listTop = sideBoxY1 + 20;
        int listBottom = sideBoxY2 - 4;
        int rowStep = 16;
        int visibleTabs = Math.max(1, (listBottom - listTop) / rowStep);
        int maxSideScroll = Math.max(0, TABS.length - visibleTabs);
        if (sidebarScroll > maxSideScroll) sidebarScroll = maxSideScroll;
        if (sidebarScroll < 0) sidebarScroll = 0;

        String query = getSearchQuery();
        int endTab = Math.min(TABS.length, sidebarScroll + visibleTabs);
        for (int i = sidebarScroll; i < endTab; i++) {
            final int tabIdx = i;
            int ty = listTop + (i - sidebarScroll) * rowStep;
            boolean selected = (activeTab == i && query.isEmpty());
            boolean hov = InventoryOverlay.inRect(mouseX, mouseY, sideBoxX1 + 2, ty, (sideBoxX2 - sideBoxX1) - 4, rowStep);

            if (hov && !selected) {
                drawRect(sideBoxX1 + 2, ty, sideBoxX2 - 2, ty + rowStep - 1, 0x44323240);
            }

            if (selected) {
                this.fontRendererObj.drawStringWithShadow(">", sideBoxX1 + 5, ty + 4, 0xFF55CCFF);
            } else {
                this.fontRendererObj.drawStringWithShadow(">", sideBoxX1 + 5, ty + 4, 0xFF555562);
            }

            int txtCol = selected ? 0xFF55CCFF : (hov ? 0xFFFFFFFF : 0xFFB8B8C4);
            this.fontRendererObj.drawStringWithShadow(TABS[i], sideBoxX1 + 14, ty + 4, txtCol);
            if (selected) {
                int tw = this.fontRendererObj.getStringWidth(TABS[i]);
                drawRect(sideBoxX1 + 14, ty + 13, sideBoxX1 + 14 + tw, ty + 14, 0xFF55CCFF);
            }

            registerClick(sideBoxX1 + 2, ty, (sideBoxX2 - sideBoxX1) - 4, rowStep, new ClickAction() {
                public void run() {
                    activeTab = tabIdx;
                    scrollOffset = 0;
                    renamingIndex = -1;
                    renameField = null;
                    if (searchField != null) {
                        searchField.setText("");
                        searchField.setFocused(false);
                    }
                }
            });
        }

        // Right Recessed Content Panel
        InventoryOverlay.drawBorderedRect(contentX - 4, sideBoxY1, panelX + panelW - 6, sideBoxY2,
                hudPreviewMode ? 0x88141418 : 0xFF141418, 0xFF2D2D36);

        if (!query.isEmpty()) {
            drawSearchResults(query, mouseX, mouseY);
        } else if (activeTab == 3) {
            drawRoutesTab(mouseX, mouseY);
        } else if (activeTab == 4) {
            drawHudTab(mouseX, mouseY);
        } else if (activeTab == 5) {
            drawBeaconsTab(mouseX, mouseY);
        } else {
            drawCardListTab(activeTab, mouseX, mouseY);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawSearchResults(String query, int mouseX, int mouseY) {
        List<SettingCard> matches = new ArrayList<SettingCard>();
        for (int i = 0; i < allCards.size(); i++) {
            SettingCard c = allCards.get(i);
            if (c.searchKey.contains(query) || TABS[c.tab].toLowerCase(Locale.US).contains(query)) {
                matches.add(c);
            }
        }
        this.fontRendererObj.drawStringWithShadow(
                EnumChatFormatting.AQUA + "Search Results " + EnumChatFormatting.GRAY + "(" + matches.size() + ")",
                contentX, contentY, 0xFFFFFF
        );
        drawScrollableCards(matches, contentY + 13, contentH - 13, mouseX, mouseY);
    }

    private void drawCardListTab(int tabIndex, int mouseX, int mouseY) {
        List<SettingCard> list = new ArrayList<SettingCard>();
        for (int i = 0; i < allCards.size(); i++) {
            SettingCard c = allCards.get(i);
            if (c.tab == tabIndex) list.add(c);
        }

        String header = EnumChatFormatting.AQUA + TABS[tabIndex];
        if (tabIndex == 7) {
            header += EnumChatFormatting.GRAY + "  [" + recipeDb.getSyncStatus() + "]";
        } else if (tabIndex == 8) {
            header += EnumChatFormatting.GRAY + "  (Locked: " + config.lockedSlots.size() + ", Bound: " + config.slotBindings.size() + ")";
        } else if (tabIndex == 9) {
            header += EnumChatFormatting.GRAY + "  (Customized: " + config.customItems.size() + ")";
        }
        this.fontRendererObj.drawStringWithShadow(trimToWidth(header, contentW), contentX, contentY, 0xFFFFFF);

        int reservedBottom = (tabIndex == 10) ? 22 : 0;
        drawScrollableCards(list, contentY + 13, contentH - 13 - reservedBottom, mouseX, mouseY);

        // On Enchants Tab, show quick custom rule adder at bottom (e.g. "Fortune:4:&a&l")
        if (tabIndex == 10 && ruleField != null) {
            int ry = contentY + contentH - 17;
            ruleField.xPosition = contentX;
            ruleField.yPosition = ry;
            ruleField.width = Math.max(80, contentW - 86);
            ruleField.height = 14;
            ruleField.drawTextBox();
            if (!ruleField.isFocused() && ruleField.getText().isEmpty()) {
                this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.DARK_GRAY + "Rule: Name:Lvl:&Color", ruleField.xPosition + 3, ry + 3, 0x666666);
            }
            int addX = contentX + ruleField.width + 4;
            drawActionPill(addX, ry, 38, 14, "+Add", 0xFF234538, InventoryOverlay.inRect(mouseX, mouseY, addX, ry, 38, 14));
            registerClick(addX, ry, 38, 14, new ClickAction() {
                public void run() {
                    String txt = ruleField.getText().trim();
                    if (txt.split(":").length >= 3) {
                        config.customEnchantRules.add(txt);
                        config.save();
                        ruleField.setText("");
                        CompassTracker.sendChat(EnumChatFormatting.GREEN + "Added enchant rule: " + EnumChatFormatting.AQUA + txt);
                    } else {
                        CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Format: EnchantName:MinLevel:&Color (e.g. Pristine:5:&6&l)");
                    }
                }
            });
            drawActionPill(addX + 41, ry, 40, 14, "Reset", 0xFF5A2525, InventoryOverlay.inRect(mouseX, mouseY, addX + 41, ry, 40, 14));
            registerClick(addX + 41, ry, 40, 14, new ClickAction() {
                public void run() {
                    config.customEnchantRules.clear();
                    config.customEnchantRules.add("Pristine:5:&6&l");
                    config.customEnchantRules.add("Efficiency:10:&b&l");
                    config.save();
                    CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Reset custom enchant rules.");
                }
            });
        }
    }

    private void drawScrollableCards(List<SettingCard> cards, int startY, int availH, int mouseX, int mouseY) {
        if (cards.isEmpty()) {
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "No matching settings.", contentX + contentW / 2, startY + 34, 0xAAAAAA);
            maxScroll = 0;
            scrollOffset = 0;
            return;
        }

        int visibleCount = Math.max(1, availH / (CARD_H + CARD_GAP));
        maxScroll = Math.max(0, cards.size() - visibleCount);
        if (scrollOffset > maxScroll) scrollOffset = maxScroll;
        if (scrollOffset < 0) scrollOffset = 0;

        boolean hasScroll = maxScroll > 0;
        int cardW = hasScroll ? (contentW - 14) : contentW;

        int end = Math.min(cards.size(), scrollOffset + visibleCount);
        for (int i = scrollOffset; i < end; i++) {
            final SettingCard c = cards.get(i);
            int row = i - scrollOffset;
            int cy = startY + row * (CARD_H + CARD_GAP);
            boolean hovCard = InventoryOverlay.inRect(mouseX, mouseY, contentX, cy, cardW, CARD_H);

            // Clean matte NEF card
            InventoryOverlay.drawBorderedRect(contentX, cy, contentX + cardW, cy + CARD_H,
                    hovCard ? 0xFF23232C : 0xFF1C1C23, 0xFF30303B);

            int pillW = (c.toggleGetter != null) ? 42 : 66;
            int maxTextW = cardW - pillW - 14;
            this.fontRendererObj.drawStringWithShadow(trimToWidth(EnumChatFormatting.WHITE + c.title, maxTextW), contentX + 6, cy + 4, 0xFFFFFF);
            this.fontRendererObj.drawStringWithShadow(trimToWidth(EnumChatFormatting.GRAY + c.desc, maxTextW), contentX + 6, cy + 15, 0x999999);

            int px = contentX + cardW - pillW - 5;
            int py = cy + 5;
            int ph = 16;

            if (c.toggleGetter != null) {
                drawTogglePill(px, py, pillW, ph, c.toggleGetter.get());
            } else {
                String txt = c.valueGetter != null ? c.valueGetter.get() : "Run";
                drawActionPill(px, py, pillW, ph, txt, c.pillColor, InventoryOverlay.inRect(mouseX, mouseY, px, py, pillW, ph));
            }

            registerClick(contentX, cy, cardW, CARD_H, c.onClick);
        }

        if (hasScroll) {
            drawSlimScrollControls(contentX + contentW - 10, startY, availH, mouseX, mouseY);
        }
    }

    // --- TAB 3: 2-Section Auto Path Recorder (CH Lobby-Only + SkyBlock Permanent) ---

    private void drawRoutesTab(int mouseX, int mouseY) {
        int halfW = (contentW - 4) / 2;
        boolean chSel = (routeSection == 0);
        boolean sbSel = (routeSection == 1);

        int chCount = routeManager.getCrystalHollowsRoutes().size();
        int sbCount = routeManager.getSkyBlockRoutes().size();

        drawActionPill(contentX, contentY, halfW, 17,
                (chSel ? EnumChatFormatting.LIGHT_PURPLE : EnumChatFormatting.GRAY) + "CH Lobby (" + chCount + ")",
                chSel ? 0xFF332142 : 0xFF1E1E26, InventoryOverlay.inRect(mouseX, mouseY, contentX, contentY, halfW, 17));
        registerClick(contentX, contentY, halfW, 17, new ClickAction() { public void run() { routeSection = 0; scrollOffset = 0; } });

        drawActionPill(contentX + halfW + 4, contentY, halfW, 17,
                (sbSel ? EnumChatFormatting.GREEN : EnumChatFormatting.GRAY) + "SkyBlock (" + sbCount + ")",
                sbSel ? 0xFF1C3A2B : 0xFF1E1E26, InventoryOverlay.inRect(mouseX, mouseY, contentX + halfW + 4, contentY, halfW, 17));
        registerClick(contentX + halfW + 4, contentY, halfW, 17, new ClickAction() { public void run() { routeSection = 1; scrollOffset = 0; } });

        int recY = contentY + 21;
        if (routeManager.isRecording()) {
            RouteManager.SavedRoute rec = routeManager.getRecordingRoute();
            InventoryOverlay.drawBorderedRect(contentX, recY, contentX + contentW, recY + 34, 0xFF28181D, 0xFF8C3240);
            String state = routeManager.isPaused() ? (EnumChatFormatting.YELLOW + "PAUSED") : (EnumChatFormatting.RED + "REC");
            this.fontRendererObj.drawStringWithShadow(
                    state + " " + EnumChatFormatting.AQUA + trimToWidth(rec.name, contentW - 85) + EnumChatFormatting.GRAY + " (" + rec.nodes.size() + " pts)",
                    contentX + 5, recY + 4, 0xFFFFFF
            );
            int btnY = recY + 15;
            int bw = (contentW - 18) / 4;
            drawActionPill(contentX + 3, btnY, bw, 15, "+ Mark", 0xFF253A4F, InventoryOverlay.inRect(mouseX, mouseY, contentX + 3, btnY, bw, 15));
            registerClick(contentX + 3, btnY, bw, 15, new ClickAction() { public void run() { routeManager.markStopPoint(); } });

            drawActionPill(contentX + 7 + bw, btnY, bw, 15, routeManager.isPaused() ? "Resume" : "Pause", 0xFF4F3E1C, InventoryOverlay.inRect(mouseX, mouseY, contentX + 7 + bw, btnY, bw, 15));
            registerClick(contentX + 7 + bw, btnY, bw, 15, new ClickAction() { public void run() { routeManager.togglePauseRecording(); } });

            drawActionPill(contentX + 11 + bw * 2, btnY, bw, 15, "Save", 0xFF1F4D34, InventoryOverlay.inRect(mouseX, mouseY, contentX + 11 + bw * 2, btnY, bw, 15));
            registerClick(contentX + 11 + bw * 2, btnY, bw, 15, new ClickAction() { public void run() { routeManager.stopRecording(true); } });

            drawActionPill(contentX + 15 + bw * 3, btnY, bw, 15, "Cancel", 0xFF5A2525, InventoryOverlay.inRect(mouseX, mouseY, contentX + 15 + bw * 3, btnY, bw, 15));
            registerClick(contentX + 15 + bw * 3, btnY, bw, 15, new ClickAction() { public void run() { routeManager.stopRecording(false); } });
        } else {
            InventoryOverlay.drawBorderedRect(contentX, recY, contentX + contentW, recY + 34, 0xFF1C1C23, 0xFF30303B);
            int startBtnW = 68;
            routeNameField.xPosition = contentX + 4;
            routeNameField.yPosition = recY + 3;
            routeNameField.width = Math.max(60, contentW - startBtnW - 12);
            routeNameField.height = 13;
            routeNameField.drawTextBox();
            if (!routeNameField.isFocused() && routeNameField.getText().isEmpty()) {
                this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.DARK_GRAY + "Route name...", routeNameField.xPosition + 3, routeNameField.yPosition + 3, 0x666666);
            }

            int sx = contentX + contentW - startBtnW - 4;
            drawActionPill(sx, recY + 2, startBtnW, 15, EnumChatFormatting.RED + "* Start Rec", 0xFF3D1D23, InventoryOverlay.inRect(mouseX, mouseY, sx, recY + 2, startBtnW, 15));
            registerClick(sx, recY + 2, startBtnW, 15, new ClickAction() {
                public void run() {
                    RouteManager.RouteScope scope = (routeSection == 0) ? RouteManager.RouteScope.CRYSTAL_HOLLOWS : RouteManager.RouteScope.SKYBLOCK;
                    routeManager.startRecording(routeNameField.getText(), scope);
                    routeNameField.setText("");
                }
            });

            int optY = recY + 19;
            int ow = (contentW - 12) / 3;
            drawActionPill(contentX + 3, optY, ow, 12, "Show: " + (config.routesRenderEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"), 0xFF23232D, InventoryOverlay.inRect(mouseX, mouseY, contentX + 3, optY, ow, 12));
            registerClick(contentX + 3, optY, ow, 12, new ClickAction() { public void run() { config.routesRenderEnabled = !config.routesRenderEnabled; config.save(); } });

            drawActionPill(contentX + 6 + ow, optY, ow, 12, "Lines: " + (config.routeShowLines ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"), 0xFF23232D, InventoryOverlay.inRect(mouseX, mouseY, contentX + 6 + ow, optY, ow, 12));
            registerClick(contentX + 6 + ow, optY, ow, 12, new ClickAction() { public void run() { config.routeShowLines = !config.routeShowLines; config.save(); } });

            drawActionPill(contentX + 9 + ow * 2, optY, ow, 12, "Step: " + (int) config.routeRecordSpacing + "m", 0xFF23232D, InventoryOverlay.inRect(mouseX, mouseY, contentX + 9 + ow * 2, optY, ow, 12));
            registerClick(contentX + 9 + ow * 2, optY, ow, 12, new ClickAction() { public void run() { config.cycleRecordSpacing(); } });
        }

        List<RouteManager.SavedRoute> routes = (routeSection == 0) ? routeManager.getCrystalHollowsRoutes() : routeManager.getSkyBlockRoutes();
        int listY = recY + 38;
        int footH = (routeManager.getActiveRoute() != null) ? 20 : 12;
        int listH = Math.max(30, (contentY + contentH) - listY - footH);

        if (routes.isEmpty()) {
            maxScroll = 0;
            scrollOffset = 0;
            String t1 = (routeSection == 0) ? (EnumChatFormatting.LIGHT_PURPLE + "No CH routes in this lobby") : (EnumChatFormatting.GREEN + "No Permanent SkyBlock routes yet");
            String t2 = (routeSection == 0) ? (EnumChatFormatting.GRAY + "CH routes auto-clear whenever you hop lobbies.") : (EnumChatFormatting.GRAY + "Permanent routes stay across every SkyBlock lobby.");
            this.drawCenteredString(this.fontRendererObj, t1, contentX + contentW / 2, listY + 18, 0xFFFFFF);
            this.drawCenteredString(this.fontRendererObj, trimToWidth(t2, contentW - 8), contentX + contentW / 2, listY + 31, 0xAAAAAA);
        } else {
            int rowH = 24;
            int gap = 3;
            int visible = Math.max(1, listH / (rowH + gap));
            maxScroll = Math.max(0, routes.size() - visible);
            if (scrollOffset > maxScroll) scrollOffset = maxScroll;
            if (scrollOffset < 0) scrollOffset = 0;

            boolean hasScroll = maxScroll > 0;
            int rowW = hasScroll ? (contentW - 14) : contentW;

            int end = Math.min(routes.size(), scrollOffset + visible);
            for (int i = scrollOffset; i < end; i++) {
                final RouteManager.SavedRoute r = routes.get(i);
                int ry = listY + (i - scrollOffset) * (rowH + gap);
                final boolean isLoaded = (routeManager.getActiveRoute() == r);

                InventoryOverlay.drawBorderedRect(contentX, ry, contentX + rowW, ry + rowH,
                        isLoaded ? 0xFF1A2D24 : 0xFF1C1C23, isLoaded ? 0xFF3AD67F : 0xFF30303B);

                int btnsTotalW = 104;
                int maxNameW = rowW - btnsTotalW - 10;
                this.fontRendererObj.drawStringWithShadow(trimToWidth(EnumChatFormatting.AQUA + r.name, maxNameW), contentX + 5, ry + 3, 0xFFFFFF);
                this.fontRendererObj.drawStringWithShadow(trimToWidth(EnumChatFormatting.GRAY + r.areaTag + " - " + r.nodes.size() + " pts", maxNameW), contentX + 5, ry + 13, 0xAAAAAA);

                int bx = contentX + rowW - btnsTotalW;
                drawActionPill(bx, ry + 4, 42, 16, isLoaded ? "Unload" : "Load", isLoaded ? 0xFF52401D : 0xFF1F4D34, InventoryOverlay.inRect(mouseX, mouseY, bx, ry + 4, 42, 16));
                registerClick(bx, ry + 4, 42, 16, new ClickAction() {
                    public void run() { if (isLoaded) routeManager.unloadRoute(); else routeManager.loadRoute(r); }
                });

                drawActionPill(bx + 45, ry + 4, 30, 16, r.loop ? "Loop" : "1x", r.loop ? 0xFF253C54 : 0xFF262630, InventoryOverlay.inRect(mouseX, mouseY, bx + 45, ry + 4, 30, 16));
                registerClick(bx + 45, ry + 4, 30, 16, new ClickAction() { public void run() { routeManager.toggleRouteLoop(r); } });

                drawActionPill(bx + 78, ry + 4, 22, 16, "Del", 0xFF5A2525, InventoryOverlay.inRect(mouseX, mouseY, bx + 78, ry + 4, 22, 16));
                registerClick(bx + 78, ry + 4, 22, 16, new ClickAction() { public void run() { routeManager.deleteRoute(r); } });
            }

            if (hasScroll) drawSlimScrollControls(contentX + contentW - 10, listY, listH, mouseX, mouseY);
        }

        int footY = contentY + contentH - footH + 2;
        if (routeManager.getActiveRoute() != null) {
            this.fontRendererObj.drawStringWithShadow(trimToWidth(EnumChatFormatting.GREEN + "Active: " + EnumChatFormatting.WHITE + routeManager.getActiveRoute().name, contentW - 126), contentX, footY + 4, 0xFFFFFF);
            int ax = contentX + contentW - 122;
            drawActionPill(ax, footY, 36, 15, "Next", 0xFF28374D, InventoryOverlay.inRect(mouseX, mouseY, ax, footY, 36, 15));
            registerClick(ax, footY, 36, 15, new ClickAction() { public void run() { routeManager.advanceActiveNode(); } });
            drawActionPill(ax + 39, footY, 40, 15, "Rev", 0xFF28374D, InventoryOverlay.inRect(mouseX, mouseY, ax + 39, footY, 40, 15));
            registerClick(ax + 39, footY, 40, 15, new ClickAction() { public void run() { routeManager.toggleActiveReversed(); } });
            drawActionPill(ax + 82, footY, 40, 15, "+Stop", 0xFF1F4D34, InventoryOverlay.inRect(mouseX, mouseY, ax + 82, footY, 40, 15));
            registerClick(ax + 82, footY, 40, 15, new ClickAction() { public void run() { routeManager.markStopPoint(); } });
        }
    }

    // --- TAB 4: HUD Layout & Mover ---

    private void drawHudTab(int mouseX, int mouseY) {
        maxScroll = 0;
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "HUD Layout & Position", contentX, contentY, 0xFFFFFF);

        int y = contentY + 16;
        int tw = (contentW - 8) / 3;

        drawActionPill(contentX, y, tw, 18, "Timer: " + (config.timerHudEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"), 0xFF23232D, InventoryOverlay.inRect(mouseX, mouseY, contentX, y, tw, 18));
        registerClick(contentX, y, tw, 18, new ClickAction() { public void run() { config.timerHudEnabled = !config.timerHudEnabled; config.save(); } });

        drawActionPill(contentX + tw + 4, y, tw, 18, "Crystals: " + (config.checklistHudEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"), 0xFF23232D, InventoryOverlay.inRect(mouseX, mouseY, contentX + tw + 4, y, tw, 18));
        registerClick(contentX + tw + 4, y, tw, 18, new ClickAction() { public void run() { config.checklistHudEnabled = !config.checklistHudEnabled; config.save(); } });

        drawActionPill(contentX + (tw + 4) * 2, y, tw, 18, "Day: " + (config.lobbyDayEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"), 0xFF23232D, InventoryOverlay.inRect(mouseX, mouseY, contentX + (tw + 4) * 2, y, tw, 18));
        registerClick(contentX + (tw + 4) * 2, y, tw, 18, new ClickAction() { public void run() { config.lobbyDayEnabled = !config.lobbyDayEnabled; config.save(); } });

        y += 26;
        String selText = "Moving: " + EnumChatFormatting.AQUA + (selectedHud == 0 ? "Compass Timer HUD" : "Checklist & Day HUD") + EnumChatFormatting.GRAY + " (Tap to switch)";
        drawActionPill(contentX, y, contentW, 20, selText, 0xFF252E3D, InventoryOverlay.inRect(mouseX, mouseY, contentX, y, contentW, 20));
        registerClick(contentX, y, contentW, 20, new ClickAction() { public void run() { selectedHud = (selectedHud == 0) ? 1 : 0; } });

        int midX = contentX + contentW / 2;
        y += 30;
        drawActionPill(midX - 34, y, 68, 18, "Up", 0xFF262630, InventoryOverlay.inRect(mouseX, mouseY, midX - 34, y, 68, 18));
        registerClick(midX - 34, y, 68, 18, new ClickAction() { public void run() { nudgeSelectedHud(0, -6); } });

        y += 22;
        drawActionPill(midX - 106, y, 68, 18, "Left", 0xFF262630, InventoryOverlay.inRect(mouseX, mouseY, midX - 106, y, 68, 18));
        registerClick(midX - 106, y, 68, 18, new ClickAction() { public void run() { nudgeSelectedHud(-6, 0); } });

        drawActionPill(midX - 34, y, 68, 18, "Reset", 0xFF52401D, InventoryOverlay.inRect(mouseX, mouseY, midX - 34, y, 68, 18));
        registerClick(midX - 34, y, 68, 18, new ClickAction() {
            public void run() {
                if (selectedHud == 0) { config.hudX = 10; config.hudY = 10; }
                else { config.checklistX = 10; config.checklistY = 34; }
                config.save();
            }
        });

        drawActionPill(midX + 38, y, 68, 18, "Right", 0xFF262630, InventoryOverlay.inRect(mouseX, mouseY, midX + 38, y, 68, 18));
        registerClick(midX + 38, y, 68, 18, new ClickAction() { public void run() { nudgeSelectedHud(6, 0); } });

        y += 22;
        drawActionPill(midX - 34, y, 68, 18, "Down", 0xFF262630, InventoryOverlay.inRect(mouseX, mouseY, midX - 34, y, 68, 18));
        registerClick(midX - 34, y, 68, 18, new ClickAction() { public void run() { nudgeSelectedHud(0, 6); } });

        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "Drag anywhere outside this window to place HUD freely", contentX + contentW / 2, contentY + contentH - 12, 0xAAAAAA);
    }

    // --- TAB 5: Individual Beacon Manager ---

    private void drawBeaconsTab(int mouseX, int mouseY) {
        List<CompassTracker.Waypoint> all = tracker.getAllSavedWaypoints();

        if (renamingIndex >= 0 && renamingIndex < all.size() && renameField != null) {
            maxScroll = 0;
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "Rename Beacon", contentX, contentY, 0xFFFFFF);
            renameField.xPosition = contentX + 16;
            renameField.yPosition = contentY + 42;
            renameField.width = Math.max(100, contentW - 32);
            renameField.drawTextBox();

            int by = contentY + 70;
            drawActionPill(contentX + 16, by, 76, 18, "Save Name", 0xFF1F4D34, InventoryOverlay.inRect(mouseX, mouseY, contentX + 16, by, 76, 18));
            registerClick(contentX + 16, by, 76, 18, new ClickAction() {
                public void run() { tracker.renameWaypoint(renamingIndex, renameField.getText()); renamingIndex = -1; renameField = null; }
            });
            drawActionPill(contentX + 98, by, 68, 18, "Cancel", 0xFF5A2525, InventoryOverlay.inRect(mouseX, mouseY, contentX + 98, by, 68, 18));
            registerClick(contentX + 98, by, 68, 18, new ClickAction() {
                public void run() { renamingIndex = -1; renameField = null; }
            });
            return;
        }

        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "Saved Beacons " + EnumChatFormatting.GRAY + "(" + all.size() + ")", contentX, contentY + 3, 0xFFFFFF);

        int clearX = contentX + contentW - 56;
        drawActionPill(clearX, contentY, 56, 16, "Clear All", 0xFF5A2525, InventoryOverlay.inRect(mouseX, mouseY, clearX, contentY, 56, 16));
        registerClick(clearX, contentY, 56, 16, new ClickAction() { public void run() { tracker.clearAll(true); scrollOffset = 0; } });

        int addX = clearX - 66;
        drawActionPill(addX, contentY, 62, 16, "+ Add Here", 0xFF1F4D34, InventoryOverlay.inRect(mouseX, mouseY, addX, contentY, 62, 16));
        registerClick(addX, contentY, 62, 16, new ClickAction() { public void run() { tracker.addManualWaypoint("Saved Spot"); } });

        int listY = contentY + 22;
        int listH = contentH - 22;

        if (all.isEmpty()) {
            maxScroll = 0;
            scrollOffset = 0;
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "No saved beacons in this lobby.", contentX + contentW / 2, listY + 34, 0xAAAAAA);
            return;
        }

        int rowH = 24;
        int gap = 3;
        int visible = Math.max(1, listH / (rowH + gap));
        maxScroll = Math.max(0, all.size() - visible);
        if (scrollOffset > maxScroll) scrollOffset = maxScroll;
        if (scrollOffset < 0) scrollOffset = 0;

        boolean hasScroll = maxScroll > 0;
        int rowW = hasScroll ? (contentW - 14) : contentW;

        int end = Math.min(all.size(), scrollOffset + visible);
        for (int i = scrollOffset; i < end; i++) {
            final int idx = i;
            CompassTracker.Waypoint wp = all.get(i);
            int ry = listY + (i - scrollOffset) * (rowH + gap);

            InventoryOverlay.drawBorderedRect(contentX, ry, contentX + rowW, ry + rowH, 0xFF1C1C23, 0xFF30303B);
            int btnsW = 116;
            int maxTextW = rowW - btnsW - 10;
            this.fontRendererObj.drawStringWithShadow(trimToWidth((wp.hidden ? EnumChatFormatting.GRAY : EnumChatFormatting.AQUA) + wp.name, maxTextW), contentX + 5, ry + 3, 0xFFFFFF);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "" + (int) Math.round(wp.x) + ", " + (int) Math.round(wp.y) + ", " + (int) Math.round(wp.z), contentX + 5, ry + 13, 0xAAAAAA);

            int bx = contentX + rowW - btnsW;
            drawActionPill(bx, ry + 4, 40, 16, wp.hidden ? "Hidden" : "Shown", wp.hidden ? 0xFF4F2227 : 0xFF1F4D34, InventoryOverlay.inRect(mouseX, mouseY, bx, ry + 4, 40, 16));
            registerClick(bx, ry + 4, 40, 16, new ClickAction() { public void run() { tracker.toggleWaypointHidden(idx); } });

            drawActionPill(bx + 43, ry + 4, 44, 16, "Rename", 0xFF52401D, InventoryOverlay.inRect(mouseX, mouseY, bx + 43, ry + 4, 44, 16));
            registerClick(bx + 43, ry + 4, 44, 16, new ClickAction() {
                public void run() {
                    renamingIndex = idx;
                    renameField = new GuiTextField(9003, fontRendererObj, contentX + 16, contentY + 42, Math.max(100, contentW - 32), 18);
                    renameField.setMaxStringLength(32);
                    renameField.setText(tracker.getAllSavedWaypoints().get(idx).name);
                    renameField.setFocused(true);
                }
            });

            drawActionPill(bx + 90, ry + 4, 22, 16, "Del", 0xFF5A2525, InventoryOverlay.inRect(mouseX, mouseY, bx + 90, ry + 4, 22, 16));
            registerClick(bx + 90, ry + 4, 22, 16, new ClickAction() { public void run() { tracker.removeWaypoint(idx); } });
        }

        if (hasScroll) drawSlimScrollControls(contentX + contentW - 10, listY, listH, mouseX, mouseY);
    }

    // --- Slim NEF-Style Scrollbar & Pill Controls ---

    private void drawSlimScrollControls(int sx, int sy, int sh, int mouseX, int mouseY) {
        drawActionPill(sx, sy, 10, 12, "^", 0xFF23232D, InventoryOverlay.inRect(mouseX, mouseY, sx, sy, 10, 12));
        registerClick(sx, sy, 10, 12, new ClickAction() { public void run() { if (scrollOffset > 0) scrollOffset--; } });

        int downY = sy + sh - 12;
        drawActionPill(sx, downY, 10, 12, "v", 0xFF23232D, InventoryOverlay.inRect(mouseX, mouseY, sx, downY, 10, 12));
        registerClick(sx, downY, 10, 12, new ClickAction() { public void run() { if (scrollOffset < maxScroll) scrollOffset++; } });

        int trackTop = sy + 14;
        int trackH = Math.max(10, downY - trackTop - 2);
        drawRect(sx + 3, trackTop, sx + 7, trackTop + trackH, 0xFF22222A);
        int thumbH = Math.max(10, trackH / (maxScroll + 1));
        int thumbY = trackTop + (int) (((trackH - thumbH) * (float) scrollOffset) / Math.max(1, maxScroll));
        drawRect(sx + 2, thumbY, sx + 8, thumbY + thumbH, 0xFF5A5A6B);
    }

    private void drawTogglePill(int x, int y, int w, int h, boolean on) {
        int bg = on ? 0xFF1F4E35 : 0xFF4F2227;
        int border = on ? 0xFF3FD982 : 0xFFB84550;
        InventoryOverlay.drawBorderedRect(x, y, x + w, y + h, bg, border);
        int knobW = 9;
        int knobX = on ? (x + w - knobW - 2) : (x + 2);
        drawRect(knobX, y + 2, knobX + knobW, y + h - 2, 0xFFE8ECF5);
        this.fontRendererObj.drawStringWithShadow(on ? "ON" : "OFF", on ? (x + 5) : (x + knobW + 5), y + 4, 0xFFFFFF);
    }

    private void drawActionPill(int x, int y, int w, int h, String label, int baseColor, boolean hovered) {
        int bg = hovered ? brighten(baseColor) : baseColor;
        int border = hovered ? 0xFF55CCFF : 0xFF3E3E4C;
        InventoryOverlay.drawBorderedRect(x, y, x + w, y + h, bg, border);
        this.drawCenteredString(this.fontRendererObj, trimToWidth(label, w - 4), x + w / 2, y + (h - 8) / 2, 0xFFFFFF);
    }

    private static int brighten(int argb) {
        int a = (argb >>> 24) & 255;
        int r = Math.min(255, ((argb >>> 16) & 255) + 18);
        int g = Math.min(255, ((argb >>> 8) & 255) + 18);
        int b = Math.min(255, (argb & 255) + 22);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private void registerClick(int x, int y, int w, int h, ClickAction action) {
        clickZones.add(new ClickZone(x, y, w, h, action));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);

        if (searchField != null) searchField.mouseClicked(mouseX, mouseY, mouseButton);
        if (activeTab == 3 && getSearchQuery().isEmpty() && !routeManager.isRecording() && routeNameField != null) {
            routeNameField.mouseClicked(mouseX, mouseY, mouseButton);
        }
        if (activeTab == 5 && renameField != null) renameField.mouseClicked(mouseX, mouseY, mouseButton);
        if (activeTab == 10 && getSearchQuery().isEmpty() && ruleField != null) {
            ruleField.mouseClicked(mouseX, mouseY, mouseButton);
        }

        if (mouseButton != 0) return;

        for (int i = clickZones.size() - 1; i >= 0; i--) {
            ClickZone cz = clickZones.get(i);
            if (cz.contains(mouseX, mouseY)) {
                if (this.mc.thePlayer != null) this.mc.thePlayer.playSound("gui.button.press", 0.35F, 1.1F);
                cz.action.run();
                return;
            }
        }

        if (activeTab == 4 && getSearchQuery().isEmpty() && !InventoryOverlay.inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
            draggingHud = true;
            setSelectedHudPos(mouseX, mouseY);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (draggingHud && activeTab == 4) setSelectedHudPos(mouseX, mouseY);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        if (draggingHud) {
            draggingHud = false;
            config.save();
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mouseX = Mouse.getEventX() * this.width / Math.max(1, this.mc.displayWidth);
        if (mouseX < panelX + sideW + 4) {
            if (wheel > 0 && sidebarScroll > 0) sidebarScroll--;
            else if (wheel < 0) sidebarScroll++;
        } else if (maxScroll > 0) {
            if (wheel > 0 && scrollOffset > 0) scrollOffset--;
            else if (wheel < 0 && scrollOffset < maxScroll) scrollOffset++;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (renameField != null && renameField.isFocused()) {
            if (keyCode == Keyboard.KEY_RETURN) {
                tracker.renameWaypoint(renamingIndex, renameField.getText());
                renamingIndex = -1;
                renameField = null;
                return;
            }
            if (keyCode == Keyboard.KEY_ESCAPE) { renamingIndex = -1; renameField = null; return; }
            renameField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        if (searchField != null && searchField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) { searchField.setFocused(false); return; }
            searchField.textboxKeyTyped(typedChar, keyCode);
            scrollOffset = 0;
            return;
        }
        if (activeTab == 3 && routeNameField != null && routeNameField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) { routeNameField.setFocused(false); return; }
            if (keyCode == Keyboard.KEY_RETURN) {
                RouteManager.RouteScope scope = (routeSection == 0) ? RouteManager.RouteScope.CRYSTAL_HOLLOWS : RouteManager.RouteScope.SKYBLOCK;
                routeManager.startRecording(routeNameField.getText(), scope);
                routeNameField.setText("");
                routeNameField.setFocused(false);
                return;
            }
            routeNameField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        if (activeTab == 10 && ruleField != null && ruleField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) { ruleField.setFocused(false); return; }
            ruleField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (searchField != null) searchField.updateCursorCounter();
        if (routeNameField != null) routeNameField.updateCursorCounter();
        if (renameField != null) renameField.updateCursorCounter();
        if (ruleField != null) ruleField.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        config.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void nudgeSelectedHud(int dx, int dy) {
        if (selectedHud == 0) {
            config.hudX = clamp(config.hudX + dx, 2, Math.max(10, this.width - 40));
            config.hudY = clamp(config.hudY + dy, 2, Math.max(10, this.height - 14));
        } else {
            config.checklistX = clamp(config.checklistX + dx, 2, Math.max(10, this.width - 40));
            config.checklistY = clamp(config.checklistY + dy, 2, Math.max(10, this.height - 14));
        }
        config.save();
    }

    private void setSelectedHudPos(int x, int y) {
        int safeX = clamp(x, 2, Math.max(10, this.width - 40));
        int safeY = clamp(y, 2, Math.max(10, this.height - 14));
        if (selectedHud == 0) { config.hudX = safeX; config.hudY = safeY; }
        else { config.checklistX = safeX; config.checklistY = safeY; }
    }

    private String getSearchQuery() {
        return (searchField == null) ? "" : searchField.getText().trim().toLowerCase(Locale.US);
    }

    private String trimToWidth(String text, int maxW) {
        if (text == null || maxW <= 6) return "";
        if (this.fontRendererObj.getStringWidth(text) <= maxW) return text;
        String t = text;
        while (t.length() > 3 && this.fontRendererObj.getStringWidth(t + "..") > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "..";
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
