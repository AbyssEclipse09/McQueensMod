package com.mcqueen.mod;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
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

    private static final String[] TABS = {
            "General",
            "Visuals",
            "Hollows",
            "Routes",
            "HUD",
            "Beacons",
            "Inv Btns",
            "Recipes"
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

    // Top live search bar
    private GuiTextField searchField;

    // Routes tab state (0 = Crystal Hollows Lobby-Only, 1 = SkyBlock Permanent)
    private int routeSection = 0;
    private GuiTextField routeNameField;

    // HUD tab state
    private int selectedHud = 0; // 0 = Compass Timer, 1 = Checklist & Day
    private boolean draggingHud = false;

    // Beacons tab inline rename state
    private int renamingIndex = -1;
    private GuiTextField renameField;

    // Panel layout bounds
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
                0xFF285580,
                new ClickAction() { public void run() { config.twoClickMode = !config.twoClickMode; config.save(); } });

        addToggle(0, "Nucleus Beacon", "Show Crystal Nucleus waypoint inside Hollows",
                new BoolGetter() { public boolean get() { return config.nucleusEnabled; } },
                new ClickAction() { public void run() { config.nucleusEnabled = !config.nucleusEnabled; config.save(); } });

        addToggle(0, "Debug Chat Logs", "Print packet coordinates and lobby reset logs",
                new BoolGetter() { public boolean get() { return config.debugMode; } },
                new ClickAction() { public void run() { config.debugMode = !config.debugMode; config.save(); } });

        addCycle(0, "Spawn Test Beacon", "Place a test waypoint 15 blocks ahead",
                new StrGetter() { public String get() { return "Spawn"; } },
                0xFF1F6E5C,
                new ClickAction() { public void run() { tracker.spawnTestBeacon(); mc.displayGuiScreen(null); } });

        addCycle(0, "Clear All Beacons", "Remove all beacons including Crystal Nucleus",
                new StrGetter() { public String get() { return "Clear"; } },
                0xFF8A2C2C,
                new ClickAction() { public void run() { tracker.clearAll(true); } });

        // --- TAB 1: Visuals ---
        addToggle(1, "Show Waypoint Coords", "Show X, Y, Z numbers under waypoint name",
                new BoolGetter() { public boolean get() { return config.showCoords; } },
                new ClickAction() { public void run() { config.showCoords = !config.showCoords; config.save(); } });

        addToggle(1, "Auto-Color by Structure", "Unique beam color per Crystal Hollows biome",
                new BoolGetter() { public boolean get() { return config.autoColorByStructure; } },
                new ClickAction() { public void run() { config.autoColorByStructure = !config.autoColorByStructure; config.save(); } });

        addCycle(1, "Manual Beam Color", "Used when Auto-Color is OFF or on custom beacons",
                new StrGetter() { public String get() { return config.getColorPresetName(); } },
                0xFF285580,
                new ClickAction() { public void run() { config.cycleBeamColor(); } });

        addCycle(1, "Beam Thickness", "Clean slim beam vs classic wide beam",
                new StrGetter() { public String get() { return config.slimBeam ? "Slim" : "Wide"; } },
                0xFF285580,
                new ClickAction() { public void run() { config.slimBeam = !config.slimBeam; config.save(); } });

        addToggle(1, "Target Tracer Line", "Draw a thin line from crosshair to nearest beacon",
                new BoolGetter() { public boolean get() { return config.tracerEnabled; } },
                new ClickAction() { public void run() { config.tracerEnabled = !config.tracerEnabled; config.save(); } });

        addToggle(1, "Hide Beam When Near", "Hide beam within 8 blocks so view stays clear",
                new BoolGetter() { public boolean get() { return config.hideNearEnabled; } },
                new ClickAction() { public void run() { config.hideNearEnabled = !config.hideNearEnabled; config.save(); } });

        addToggle(1, "Auto-Hide Finished Crystals", "Hide beacon once its crystal is collected in Tab",
                new BoolGetter() { public boolean get() { return config.autoHideFinished; } },
                new ClickAction() { public void run() { config.autoHideFinished = !config.autoHideFinished; config.save(); } });

        // --- TAB 2: Hollows Tools ---
        addToggle(2, "Block & Fairy Grotto Scan", "Auto-detect Fairy Grottos and confirm Divan/Bal",
                new BoolGetter() { public boolean get() { return config.blockScanEnabled; } },
                new ClickAction() { public void run() { config.blockScanEnabled = !config.blockScanEnabled; config.save(); } });

        addToggle(2, "Metal Detector Solver", "Pin buried Mines of Divan treasure after 3 steps",
                new BoolGetter() { public boolean get() { return config.metalDetectorEnabled; } },
                new ClickAction() { public void run() { config.metalDetectorEnabled = !config.metalDetectorEnabled; config.save(); } });

        addToggle(2, "Rare Mob Radar", "Alert & mark Corleone, Key Guardian, Worm/Scatha",
                new BoolGetter() { public boolean get() { return config.rareMobRadarEnabled; } },
                new ClickAction() { public void run() { config.rareMobRadarEnabled = !config.rareMobRadarEnabled; config.save(); } });

        addToggle(2, "Powder Chest Highlighter", "Highlight nearby hard-stone chests & chime",
                new BoolGetter() { public boolean get() { return config.chestEspEnabled; } },
                new ClickAction() { public void run() { config.chestEspEnabled = !config.chestEspEnabled; config.save(); } });

        addToggle(2, "Chat Coordinate Beacons", "Auto-add waypoints from lobby & party chat coords",
                new BoolGetter() { public boolean get() { return config.chatCoordsEnabled; } },
                new ClickAction() { public void run() { config.chatCoordsEnabled = !config.chatCoordsEnabled; config.save(); } });

        // --- TAB 6: Inventory Quick Buttons ---
        addToggle(6, "Inventory Quick Buttons", "Show NEU-style command icons around inventory",
                new BoolGetter() { public boolean get() { return config.invButtonsEnabled; } },
                new ClickAction() { public void run() { config.invButtonsEnabled = !config.invButtonsEnabled; config.save(); } });

        addCycle(6, "Edit & Move Button Positions", "Open visual drag-and-drop editor with grid snap",
                new StrGetter() { public String get() { return "Open Editor"; } },
                0xFF1F6E5C,
                new ClickAction() { public void run() { mc.displayGuiScreen(new InvButtonEditorGui(McQueenGui.this, config)); } });

        addCycle(6, "Quick Button Style", "Visual theme for inventory command buttons",
                new StrGetter() { public String get() { return config.getInvButtonStyleName(); } },
                0xFF285580,
                new ClickAction() { public void run() { config.cycleInvButtonStyle(); } });

        addToggle(6, "Show in Chests / Menus", "Display quick buttons on chest GUIs too",
                new BoolGetter() { public boolean get() { return config.invButtonsInChests; } },
                new ClickAction() { public void run() { config.invButtonsInChests = !config.invButtonsInChests; config.save(); } });

        addToggle(6, "Editor Grid Snap", "Snap dragged buttons neatly into aligned rows",
                new BoolGetter() { public boolean get() { return config.invButtonGridSnap; } },
                new ClickAction() { public void run() { config.invButtonGridSnap = !config.invButtonGridSnap; config.save(); } });

        addCycle(6, "Reset Default Buttons", "Restore default warp & SkyBlock quick buttons",
                new StrGetter() { public String get() { return "Reset"; } },
                0xFF8A2C2C,
                new ClickAction() {
                    public void run() {
                        config.resetDefaultInvButtons();
                        config.save();
                        CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Reset inventory quick buttons to default.");
                    }
                });

        // --- TAB 7: Recipe Search Panel ---
        addToggle(7, "Inventory Recipe Panel", "Show right-side searchable item & recipe grid",
                new BoolGetter() { public boolean get() { return config.recipePanelEnabled; } },
                new ClickAction() { public void run() { config.recipePanelEnabled = !config.recipePanelEnabled; config.save(); } });

        addToggle(7, "Panel Collapsed", "Hide behind edge tab (or tap < / > in inventory)",
                new BoolGetter() { public boolean get() { return config.recipePanelCollapsed; } },
                new ClickAction() { public void run() { config.recipePanelCollapsed = !config.recipePanelCollapsed; config.save(); } });

        addToggle(7, "Show Panel in Chests", "Also display recipe search panel inside chests",
                new BoolGetter() { public boolean get() { return config.recipePanelInChests; } },
                new ClickAction() { public void run() { config.recipePanelInChests = !config.recipePanelInChests; config.save(); } });

        addCycle(7, "Grid Columns", "Number of item columns on right-side panel",
                new StrGetter() { public String get() { return config.recipePanelCols + " Cols"; } },
                0xFF285580,
                new ClickAction() { public void run() { config.cycleRecipeCols(); } });

        addCycle(7, "Reload Recipe Database", "Load extra NEU JSONs from " + recipeDb.getCustomFolderPath(),
                new StrGetter() { public String get() { return recipeDb.getTotalCount() + " Items"; } },
                0xFF1F6E5C,
                new ClickAction() {
                    public void run() {
                        recipeDb.reloadAll();
                        CompassTracker.sendChat(EnumChatFormatting.GREEN + "Loaded " + recipeDb.getTotalCount()
                                + " recipes (" + recipeDb.getCustomCount() + " custom JSONs).");
                    }
                });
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

        String oldRouteName = (routeNameField != null) ? routeNameField.getText() : "";
        routeNameField = new GuiTextField(9002, this.fontRendererObj, contentX + 4, contentY + 26, Math.max(70, contentW - 140), 15);
        routeNameField.setMaxStringLength(24);
        routeNameField.setText(oldRouteName);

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
        panelW = Math.min(410, this.width - 12);
        panelH = Math.min(232, this.height - 12);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
        sideW = Math.min(82, Math.max(66, panelW / 5));

        contentX = panelX + sideW + 8;
        contentY = panelY + 32;
        contentW = panelW - sideW - 16;
        contentH = panelH - 40;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        computeLayout();
        clickZones.clear();

        boolean hudPreviewMode = (activeTab == 4 && getSearchQuery().isEmpty());

        // Dim backdrop (lighter on HUD tab so user sees live HUD positions clearly)
        drawRect(0, 0, this.width, this.height, hudPreviewMode ? 0x33000000 : 0x77000000);

        // Main NEU-style dark window
        int bgCol = hudPreviewMode ? 0xAA10141F : 0xEE10141F;
        InventoryOverlay.drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, bgCol, 0xFF33415C);

        // Top Header Bar
        drawRect(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 26, 0xFF161D2C);
        drawRect(panelX + 1, panelY + 26, panelX + panelW - 1, panelY + 27, 0xFF2B88C6);

        String title = EnumChatFormatting.GOLD + "McQueen's mod " + EnumChatFormatting.AQUA + "v3.0";
        this.fontRendererObj.drawStringWithShadow(title, panelX + 8, panelY + 9, 0xFFFFFF);

        // Top Search Box
        int searchW = Math.min(126, Math.max(74, panelW - 180));
        searchField.xPosition = panelX + panelW - searchW - 26;
        searchField.yPosition = panelY + 6;
        searchField.width = searchW;
        searchField.height = 14;
        searchField.drawTextBox();
        if (!searchField.isFocused() && searchField.getText().isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.DARK_GRAY + "Search settings...", searchField.xPosition + 4, searchField.yPosition + 3, 0x666666);
        }

        // Top-right Close [X]
        int closeX = panelX + panelW - 21;
        int closeY = panelY + 5;
        boolean hovClose = InventoryOverlay.inRect(mouseX, mouseY, closeX, closeY, 16, 16);
        InventoryOverlay.drawBorderedRect(closeX, closeY, closeX + 16, closeY + 16, hovClose ? 0xFF9E2B2B : 0xFF232C40, 0xFF425170);
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.WHITE + "X", closeX + 8, closeY + 4, 0xFFFFFF);
        registerClick(closeX, closeY, 16, 16, new ClickAction() {
            public void run() { mc.displayGuiScreen(null); }
        });

        // Left Category Sidebar
        drawRect(panelX + 1, panelY + 27, panelX + sideW, panelY + panelH - 1, hudPreviewMode ? 0x99121723 : 0xFF131825);
        drawRect(panelX + sideW, panelY + 27, panelX + sideW + 1, panelY + panelH - 1, 0xFF263147);

        int tabY = panelY + 32;
        int tabH = 21;
        String query = getSearchQuery();
        for (int i = 0; i < TABS.length; i++) {
            final int tabIdx = i;
            int ty = tabY + i * (tabH + 2);
            boolean selected = (activeTab == i && query.isEmpty());
            boolean hovered = InventoryOverlay.inRect(mouseX, mouseY, panelX + 4, ty, sideW - 8, tabH);

            int tBg = selected ? 0xFF1E3250 : (hovered ? 0xFF1B2336 : 0xFF151B2A);
            int tBorder = selected ? 0xFF48B4FF : 0xFF253046;
            InventoryOverlay.drawBorderedRect(panelX + 4, ty, panelX + sideW - 4, ty + tabH, tBg, tBorder);
            if (selected) {
                drawRect(panelX + 4, ty + 1, panelX + 6, ty + tabH - 1, 0xFF55CCFF);
            }

            String label = (selected ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + TABS[i];
            this.fontRendererObj.drawStringWithShadow(label, panelX + 10, ty + 7, 0xFFFFFF);

            registerClick(panelX + 4, ty, sideW - 8, tabH, new ClickAction() {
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

        // Right Content Area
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

    // --- Scrollable Setting Cards (General, Visuals, Hollows, Inv Btns, Recipes & Live Search) ---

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
        this.fontRendererObj.drawStringWithShadow(
                EnumChatFormatting.AQUA + TABS[tabIndex] + " Settings",
                contentX, contentY, 0xFFFFFF
        );
        drawScrollableCards(list, contentY + 13, contentH - 13, mouseX, mouseY);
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
        int cardW = hasScroll ? (contentW - 18) : contentW;

        int end = Math.min(cards.size(), scrollOffset + visibleCount);
        for (int i = scrollOffset; i < end; i++) {
            final SettingCard c = cards.get(i);
            int row = i - scrollOffset;
            int cy = startY + row * (CARD_H + CARD_GAP);
            boolean hovCard = InventoryOverlay.inRect(mouseX, mouseY, contentX, cy, cardW, CARD_H);

            InventoryOverlay.drawBorderedRect(contentX, cy, contentX + cardW, cy + CARD_H, hovCard ? 0xFF1C2438 : 0xFF161C2B, 0xFF28334C);

            int pillW = (c.toggleGetter != null) ? 44 : 66;
            int maxTextW = cardW - pillW - 14;
            this.fontRendererObj.drawStringWithShadow(trimToWidth(EnumChatFormatting.WHITE + c.title, maxTextW), contentX + 6, cy + 4, 0xFFFFFF);
            this.fontRendererObj.drawStringWithShadow(trimToWidth(EnumChatFormatting.GRAY + c.desc, maxTextW), contentX + 6, cy + 15, 0x999999);

            int px = contentX + cardW - pillW - 5;
            int py = cy + 5;
            int ph = 16;

            if (c.toggleGetter != null) {
                boolean on = c.toggleGetter.get();
                drawTogglePill(px, py, pillW, ph, on);
            } else {
                String txt = c.valueGetter != null ? c.valueGetter.get() : "Run";
                drawActionPill(px, py, pillW, ph, txt, c.pillColor, InventoryOverlay.inRect(mouseX, mouseY, px, py, pillW, ph));
            }

            registerClick(contentX, cy, cardW, CARD_H, c.onClick);
        }

        if (hasScroll) {
            drawTouchScrollControls(contentX + contentW - 14, startY, availH, mouseX, mouseY);
        }
    }

    // --- TAB 3: 2-Section Auto Path Recorder & Multi-Route Manager ---

    private void drawRoutesTab(int mouseX, int mouseY) {
        // Section Selector: [Crystal Hollows (Lobby)]  |  [SkyBlock (Permanent)]
        int halfW = (contentW - 4) / 2;
        boolean chSel = (routeSection == 0);
        boolean sbSel = (routeSection == 1);

        int chCount = routeManager.getCrystalHollowsRoutes().size();
        int sbCount = routeManager.getSkyBlockRoutes().size();

        drawActionPill(contentX, contentY, halfW, 18,
                (chSel ? EnumChatFormatting.LIGHT_PURPLE : EnumChatFormatting.GRAY) + "CH Lobby (" + chCount + ")",
                chSel ? 0xFF3E2359 : 0xFF1A2133,
                InventoryOverlay.inRect(mouseX, mouseY, contentX, contentY, halfW, 18));
        registerClick(contentX, contentY, halfW, 18, new ClickAction() {
            public void run() { routeSection = 0; scrollOffset = 0; }
        });

        drawActionPill(contentX + halfW + 4, contentY, halfW, 18,
                (sbSel ? EnumChatFormatting.GREEN : EnumChatFormatting.GRAY) + "SkyBlock (" + sbCount + ")",
                sbSel ? 0xFF1B4A34 : 0xFF1A2133,
                InventoryOverlay.inRect(mouseX, mouseY, contentX + halfW + 4, contentY, halfW, 18));
        registerClick(contentX + halfW + 4, contentY, halfW, 18, new ClickAction() {
            public void run() { routeSection = 1; scrollOffset = 0; }
        });

        // Recording Controls Bar
        int recY = contentY + 22;
        if (routeManager.isRecording()) {
            RouteManager.SavedRoute rec = routeManager.getRecordingRoute();
            InventoryOverlay.drawBorderedRect(contentX, recY, contentX + contentW, recY + 34, 0xFF28151B, 0xFFAA3344);
            String state = routeManager.isPaused() ? (EnumChatFormatting.YELLOW + "PAUSED") : (EnumChatFormatting.RED + "REC");
            this.fontRendererObj.drawStringWithShadow(
                    state + " " + EnumChatFormatting.AQUA + trimToWidth(rec.name, contentW - 85)
                            + EnumChatFormatting.GRAY + " (" + rec.nodes.size() + " pts)",
                    contentX + 5, recY + 4, 0xFFFFFF
            );

            int btnY = recY + 15;
            int bw = (contentW - 18) / 4;
            drawActionPill(contentX + 3, btnY, bw, 15, "+ Mark", 0xFF24577A, InventoryOverlay.inRect(mouseX, mouseY, contentX + 3, btnY, bw, 15));
            registerClick(contentX + 3, btnY, bw, 15, new ClickAction() { public void run() { routeManager.markStopPoint(); } });

            drawActionPill(contentX + 7 + bw, btnY, bw, 15, routeManager.isPaused() ? "Resume" : "Pause", 0xFF6B531B, InventoryOverlay.inRect(mouseX, mouseY, contentX + 7 + bw, btnY, bw, 15));
            registerClick(contentX + 7 + bw, btnY, bw, 15, new ClickAction() { public void run() { routeManager.togglePauseRecording(); } });

            drawActionPill(contentX + 11 + bw * 2, btnY, bw, 15, "Save", 0xFF1F6E42, InventoryOverlay.inRect(mouseX, mouseY, contentX + 11 + bw * 2, btnY, bw, 15));
            registerClick(contentX + 11 + bw * 2, btnY, bw, 15, new ClickAction() { public void run() { routeManager.stopRecording(true); } });

            drawActionPill(contentX + 15 + bw * 3, btnY, bw, 15, "Cancel", 0xFF8A2C2C, InventoryOverlay.inRect(mouseX, mouseY, contentX + 15 + bw * 3, btnY, bw, 15));
            registerClick(contentX + 15 + bw * 3, btnY, bw, 15, new ClickAction() { public void run() { routeManager.stopRecording(false); } });
        } else {
            InventoryOverlay.drawBorderedRect(contentX, recY, contentX + contentW, recY + 34, 0xFF161C2B, 0xFF28334C);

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
            drawActionPill(sx, recY + 2, startBtnW, 15, EnumChatFormatting.RED + "* Start Rec", 0xFF421C24,
                    InventoryOverlay.inRect(mouseX, mouseY, sx, recY + 2, startBtnW, 15));
            registerClick(sx, recY + 2, startBtnW, 15, new ClickAction() {
                public void run() {
                    RouteManager.RouteScope scope = (routeSection == 0)
                            ? RouteManager.RouteScope.CRYSTAL_HOLLOWS
                            : RouteManager.RouteScope.SKYBLOCK;
                    routeManager.startRecording(routeNameField.getText(), scope);
                    routeNameField.setText("");
                }
            });

            // Quick route render toggles on row 2
            int optY = recY + 19;
            int ow = (contentW - 12) / 3;
            drawActionPill(contentX + 3, optY, ow, 12,
                    "Show: " + (config.routesRenderEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"),
                    0xFF1C2538, InventoryOverlay.inRect(mouseX, mouseY, contentX + 3, optY, ow, 12));
            registerClick(contentX + 3, optY, ow, 12, new ClickAction() {
                public void run() { config.routesRenderEnabled = !config.routesRenderEnabled; config.save(); }
            });

            drawActionPill(contentX + 6 + ow, optY, ow, 12,
                    "Lines: " + (config.routeShowLines ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"),
                    0xFF1C2538, InventoryOverlay.inRect(mouseX, mouseY, contentX + 6 + ow, optY, ow, 12));
            registerClick(contentX + 6 + ow, optY, ow, 12, new ClickAction() {
                public void run() { config.routeShowLines = !config.routeShowLines; config.save(); }
            });

            drawActionPill(contentX + 9 + ow * 2, optY, ow, 12,
                    "Step: " + (int) config.routeRecordSpacing + "m",
                    0xFF1C2538, InventoryOverlay.inRect(mouseX, mouseY, contentX + 9 + ow * 2, optY, ow, 12));
            registerClick(contentX + 9 + ow * 2, optY, ow, 12, new ClickAction() {
                public void run() { config.cycleRecordSpacing(); }
            });
        }

        // Saved Routes List for Active Section
        List<RouteManager.SavedRoute> routes = (routeSection == 0)
                ? routeManager.getCrystalHollowsRoutes()
                : routeManager.getSkyBlockRoutes();

        int listY = recY + 38;
        int footH = (routeManager.getActiveRoute() != null) ? 20 : 12;
        int listH = Math.max(30, (contentY + contentH) - listY - footH);

        if (routes.isEmpty()) {
            maxScroll = 0;
            scrollOffset = 0;
            String emptyTitle = (routeSection == 0)
                    ? (EnumChatFormatting.LIGHT_PURPLE + "No Crystal Hollows routes in this lobby")
                    : (EnumChatFormatting.GREEN + "No Permanent SkyBlock routes yet");
            String emptyHint = (routeSection == 0)
                    ? (EnumChatFormatting.GRAY + "CH routes auto-clear whenever you switch CH lobbies.")
                    : (EnumChatFormatting.GRAY + "Saved permanently for Dwarven Mines, Hub, End, Isle, etc.");
            this.drawCenteredString(this.fontRendererObj, emptyTitle, contentX + contentW / 2, listY + 18, 0xFFFFFF);
            this.drawCenteredString(this.fontRendererObj, trimToWidth(emptyHint, contentW - 8), contentX + contentW / 2, listY + 31, 0xAAAAAA);
        } else {
            int rowH = 24;
            int gap = 3;
            int visible = Math.max(1, listH / (rowH + gap));
            maxScroll = Math.max(0, routes.size() - visible);
            if (scrollOffset > maxScroll) scrollOffset = maxScroll;
            if (scrollOffset < 0) scrollOffset = 0;

            boolean hasScroll = maxScroll > 0;
            int rowW = hasScroll ? (contentW - 18) : contentW;

            int end = Math.min(routes.size(), scrollOffset + visible);
            for (int i = scrollOffset; i < end; i++) {
                final RouteManager.SavedRoute r = routes.get(i);
                int row = i - scrollOffset;
                int ry = listY + row * (rowH + gap);
                final boolean isLoaded = (routeManager.getActiveRoute() == r);

                InventoryOverlay.drawBorderedRect(contentX, ry, contentX + rowW, ry + rowH,
                        isLoaded ? 0xFF193026 : 0xFF161C2B, isLoaded ? 0xFF3AD67F : 0xFF28334C);

                int btnsTotalW = 104;
                int maxNameW = rowW - btnsTotalW - 10;
                this.fontRendererObj.drawStringWithShadow(trimToWidth(EnumChatFormatting.AQUA + r.name, maxNameW), contentX + 5, ry + 3, 0xFFFFFF);
                String meta = EnumChatFormatting.GRAY + r.areaTag + " - " + r.nodes.size() + " pts";
                this.fontRendererObj.drawStringWithShadow(trimToWidth(meta, maxNameW), contentX + 5, ry + 13, 0xAAAAAA);

                int bx = contentX + rowW - btnsTotalW;
                drawActionPill(bx, ry + 4, 42, 16, isLoaded ? "Unload" : "Load", isLoaded ? 0xFF6B531B : 0xFF1F6E42,
                        InventoryOverlay.inRect(mouseX, mouseY, bx, ry + 4, 42, 16));
                registerClick(bx, ry + 4, 42, 16, new ClickAction() {
                    public void run() {
                        if (isLoaded) routeManager.unloadRoute();
                        else routeManager.loadRoute(r);
                    }
                });

                drawActionPill(bx + 45, ry + 4, 30, 16, r.loop ? "Loop" : "1x", r.loop ? 0xFF255078 : 0xFF262D3F,
                        InventoryOverlay.inRect(mouseX, mouseY, bx + 45, ry + 4, 30, 16));
                registerClick(bx + 45, ry + 4, 30, 16, new ClickAction() {
                    public void run() { routeManager.toggleRouteLoop(r); }
                });

                drawActionPill(bx + 78, ry + 4, 22, 16, "Del", 0xFF8A2C2C,
                        InventoryOverlay.inRect(mouseX, mouseY, bx + 78, ry + 4, 22, 16));
                registerClick(bx + 78, ry + 4, 22, 16, new ClickAction() {
                    public void run() { routeManager.deleteRoute(r); }
                });
            }

            if (hasScroll) {
                drawTouchScrollControls(contentX + contentW - 14, listY, listH, mouseX, mouseY);
            }
        }

        // Bottom active route quick controls or scope tip
        int footY = contentY + contentH - footH + 2;
        if (routeManager.getActiveRoute() != null) {
            RouteManager.SavedRoute act = routeManager.getActiveRoute();
            this.fontRendererObj.drawStringWithShadow(
                    trimToWidth(EnumChatFormatting.GREEN + "Active: " + EnumChatFormatting.WHITE + act.name, contentW - 126),
                    contentX, footY + 4, 0xFFFFFF
            );
            int ax = contentX + contentW - 122;
            drawActionPill(ax, footY, 36, 15, "Next", 0xFF285580, InventoryOverlay.inRect(mouseX, mouseY, ax, footY, 36, 15));
            registerClick(ax, footY, 36, 15, new ClickAction() { public void run() { routeManager.advanceActiveNode(); } });

            drawActionPill(ax + 39, footY, 40, 15, "Rev", 0xFF285580, InventoryOverlay.inRect(mouseX, mouseY, ax + 39, footY, 40, 15));
            registerClick(ax + 39, footY, 40, 15, new ClickAction() { public void run() { routeManager.toggleActiveReversed(); } });

            drawActionPill(ax + 82, footY, 40, 15, "+Stop", 0xFF1F6E42, InventoryOverlay.inRect(mouseX, mouseY, ax + 82, footY, 40, 15));
            registerClick(ax + 82, footY, 40, 15, new ClickAction() { public void run() { routeManager.markStopPoint(); } });
        } else {
            String note = (routeSection == 0)
                    ? (EnumChatFormatting.DARK_GRAY + "CH routes clear on lobby change  |  Cmd: /mq r start <name>")
                    : (EnumChatFormatting.DARK_GRAY + "Permanent SkyBlock routes stay across all lobbies");
            this.fontRendererObj.drawStringWithShadow(trimToWidth(note, contentW), contentX, footY + 1, 0x888888);
        }
    }

    // --- TAB 4: HUD Layout & Mover ---

    private void drawHudTab(int mouseX, int mouseY) {
        maxScroll = 0;
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "HUD Layout & Position", contentX, contentY, 0xFFFFFF);

        int y = contentY + 16;
        int tw = (contentW - 8) / 3;

        drawActionPill(contentX, y, tw, 18,
                "Timer: " + (config.timerHudEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"),
                0xFF1A2236, InventoryOverlay.inRect(mouseX, mouseY, contentX, y, tw, 18));
        registerClick(contentX, y, tw, 18, new ClickAction() {
            public void run() { config.timerHudEnabled = !config.timerHudEnabled; config.save(); }
        });

        drawActionPill(contentX + tw + 4, y, tw, 18,
                "Crystals: " + (config.checklistHudEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"),
                0xFF1A2236, InventoryOverlay.inRect(mouseX, mouseY, contentX + tw + 4, y, tw, 18));
        registerClick(contentX + tw + 4, y, tw, 18, new ClickAction() {
            public void run() { config.checklistHudEnabled = !config.checklistHudEnabled; config.save(); }
        });

        drawActionPill(contentX + (tw + 4) * 2, y, tw, 18,
                "Day: " + (config.lobbyDayEnabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"),
                0xFF1A2236, InventoryOverlay.inRect(mouseX, mouseY, contentX + (tw + 4) * 2, y, tw, 18));
        registerClick(contentX + (tw + 4) * 2, y, tw, 18, new ClickAction() {
            public void run() { config.lobbyDayEnabled = !config.lobbyDayEnabled; config.save(); }
        });

        y += 26;
        String selText = "Moving: " + EnumChatFormatting.AQUA
                + (selectedHud == 0 ? "Compass Timer HUD" : "Checklist & Day HUD")
                + EnumChatFormatting.GRAY + " (Tap to switch)";
        drawActionPill(contentX, y, contentW, 20, selText, 0xFF1F2D45, InventoryOverlay.inRect(mouseX, mouseY, contentX, y, contentW, 20));
        registerClick(contentX, y, contentW, 20, new ClickAction() {
            public void run() { selectedHud = (selectedHud == 0) ? 1 : 0; }
        });

        // Directional Nudges
        int midX = contentX + contentW / 2;
        y += 30;
        drawActionPill(midX - 34, y, 68, 18, "Up", 0xFF23324D, InventoryOverlay.inRect(mouseX, mouseY, midX - 34, y, 68, 18));
        registerClick(midX - 34, y, 68, 18, new ClickAction() { public void run() { nudgeSelectedHud(0, -6); } });

        y += 22;
        drawActionPill(midX - 106, y, 68, 18, "Left", 0xFF23324D, InventoryOverlay.inRect(mouseX, mouseY, midX - 106, y, 68, 18));
        registerClick(midX - 106, y, 68, 18, new ClickAction() { public void run() { nudgeSelectedHud(-6, 0); } });

        drawActionPill(midX - 34, y, 68, 18, "Reset", 0xFF6B531B, InventoryOverlay.inRect(mouseX, mouseY, midX - 34, y, 68, 18));
        registerClick(midX - 34, y, 68, 18, new ClickAction() {
            public void run() {
                if (selectedHud == 0) { config.hudX = 10; config.hudY = 10; }
                else { config.checklistX = 10; config.checklistY = 34; }
                config.save();
            }
        });

        drawActionPill(midX + 38, y, 68, 18, "Right", 0xFF23324D, InventoryOverlay.inRect(mouseX, mouseY, midX + 38, y, 68, 18));
        registerClick(midX + 38, y, 68, 18, new ClickAction() { public void run() { nudgeSelectedHud(6, 0); } });

        y += 22;
        drawActionPill(midX - 34, y, 68, 18, "Down", 0xFF23324D, InventoryOverlay.inRect(mouseX, mouseY, midX - 34, y, 68, 18));
        registerClick(midX - 34, y, 68, 18, new ClickAction() { public void run() { nudgeSelectedHud(0, 6); } });

        this.drawCenteredString(this.fontRendererObj,
                EnumChatFormatting.GRAY + "Tip: Drag anywhere outside this window to place HUD freely",
                contentX + contentW / 2, contentY + contentH - 12, 0xAAAAAA);
    }

    // --- TAB 5: Individual Beacon Manager ---

    private void drawBeaconsTab(int mouseX, int mouseY) {
        List<CompassTracker.Waypoint> all = tracker.getAllSavedWaypoints();

        if (renamingIndex >= 0 && renamingIndex < all.size() && renameField != null) {
            maxScroll = 0;
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "Rename Beacon", contentX, contentY, 0xFFFFFF);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Enter new beacon label:", contentX + 16, contentY + 30, 0xCCCCCC);

            renameField.xPosition = contentX + 16;
            renameField.yPosition = contentY + 44;
            renameField.width = Math.max(100, contentW - 32);
            renameField.height = 18;
            renameField.drawTextBox();

            int by = contentY + 72;
            drawActionPill(contentX + 16, by, 76, 18, "Save Name", 0xFF1F6E42, InventoryOverlay.inRect(mouseX, mouseY, contentX + 16, by, 76, 18));
            registerClick(contentX + 16, by, 76, 18, new ClickAction() {
                public void run() {
                    tracker.renameWaypoint(renamingIndex, renameField.getText());
                    renamingIndex = -1;
                    renameField = null;
                }
            });

            drawActionPill(contentX + 98, by, 68, 18, "Cancel", 0xFF8A2C2C, InventoryOverlay.inRect(mouseX, mouseY, contentX + 98, by, 68, 18));
            registerClick(contentX + 98, by, 68, 18, new ClickAction() {
                public void run() {
                    renamingIndex = -1;
                    renameField = null;
                }
            });
            return;
        }

        // Top Header + Add / Clear
        this.fontRendererObj.drawStringWithShadow(
                EnumChatFormatting.AQUA + "Saved Beacons " + EnumChatFormatting.GRAY + "(" + all.size() + ")",
                contentX, contentY + 3, 0xFFFFFF
        );

        int clearX = contentX + contentW - 56;
        drawActionPill(clearX, contentY, 56, 16, "Clear All", 0xFF8A2C2C, InventoryOverlay.inRect(mouseX, mouseY, clearX, contentY, 56, 16));
        registerClick(clearX, contentY, 56, 16, new ClickAction() { public void run() { tracker.clearAll(true); scrollOffset = 0; } });

        int addX = clearX - 66;
        drawActionPill(addX, contentY, 62, 16, "+ Add Here", 0xFF1F6E42, InventoryOverlay.inRect(mouseX, mouseY, addX, contentY, 62, 16));
        registerClick(addX, contentY, 62, 16, new ClickAction() { public void run() { tracker.addManualWaypoint("Saved Spot"); } });

        int listY = contentY + 22;
        int listH = contentH - 22;

        if (all.isEmpty()) {
            maxScroll = 0;
            scrollOffset = 0;
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "No saved beacons in this lobby.", contentX + contentW / 2, listY + 34, 0xAAAAAA);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.DARK_GRAY + "Use a Wishing Compass or tap '+ Add Here'", contentX + contentW / 2, listY + 48, 0x777777);
            return;
        }

        int rowH = 24;
        int gap = 3;
        int visible = Math.max(1, listH / (rowH + gap));
        maxScroll = Math.max(0, all.size() - visible);
        if (scrollOffset > maxScroll) scrollOffset = maxScroll;
        if (scrollOffset < 0) scrollOffset = 0;

        boolean hasScroll = maxScroll > 0;
        int rowW = hasScroll ? (contentW - 18) : contentW;

        int end = Math.min(all.size(), scrollOffset + visible);
        for (int i = scrollOffset; i < end; i++) {
            final int idx = i;
            CompassTracker.Waypoint wp = all.get(i);
            int row = i - scrollOffset;
            int ry = listY + row * (rowH + gap);

            InventoryOverlay.drawBorderedRect(contentX, ry, contentX + rowW, ry + rowH, 0xFF161C2B, 0xFF28334C);

            int btnsW = 116;
            int maxTextW = rowW - btnsW - 10;
            String titleCol = wp.hidden ? EnumChatFormatting.GRAY.toString() : EnumChatFormatting.AQUA.toString();
            this.fontRendererObj.drawStringWithShadow(trimToWidth(titleCol + wp.name, maxTextW), contentX + 5, ry + 3, 0xFFFFFF);
            String xyz = (int) Math.round(wp.x) + ", " + (int) Math.round(wp.y) + ", " + (int) Math.round(wp.z);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + xyz, contentX + 5, ry + 13, 0xAAAAAA);

            int bx = contentX + rowW - btnsW;
            drawActionPill(bx, ry + 4, 40, 16, wp.hidden ? "Hidden" : "Shown", wp.hidden ? 0xFF5E2228 : 0xFF1F6E42,
                    InventoryOverlay.inRect(mouseX, mouseY, bx, ry + 4, 40, 16));
            registerClick(bx, ry + 4, 40, 16, new ClickAction() { public void run() { tracker.toggleWaypointHidden(idx); } });

            drawActionPill(bx + 43, ry + 4, 44, 16, "Rename", 0xFF6B531B,
                    InventoryOverlay.inRect(mouseX, mouseY, bx + 43, ry + 4, 44, 16));
            registerClick(bx + 43, ry + 4, 44, 16, new ClickAction() {
                public void run() {
                    renamingIndex = idx;
                    renameField = new GuiTextField(9003, fontRendererObj, contentX + 16, contentY + 44, Math.max(100, contentW - 32), 18);
                    renameField.setMaxStringLength(32);
                    renameField.setText(tracker.getAllSavedWaypoints().get(idx).name);
                    renameField.setFocused(true);
                }
            });

            drawActionPill(bx + 90, ry + 4, 22, 16, "Del", 0xFF8A2C2C,
                    InventoryOverlay.inRect(mouseX, mouseY, bx + 90, ry + 4, 22, 16));
            registerClick(bx + 90, ry + 4, 22, 16, new ClickAction() { public void run() { tracker.removeWaypoint(idx); } });
        }

        if (hasScroll) {
            drawTouchScrollControls(contentX + contentW - 14, listY, listH, mouseX, mouseY);
        }
    }

    // --- Touch-Friendly Scroll Controls + UI Drawing Helpers ---

    private void drawTouchScrollControls(int sx, int sy, int sh, int mouseX, int mouseY) {
        drawActionPill(sx, sy, 14, 16, "^", 0xFF1E2940, InventoryOverlay.inRect(mouseX, mouseY, sx, sy, 14, 16));
        registerClick(sx, sy, 14, 16, new ClickAction() {
            public void run() { if (scrollOffset > 0) scrollOffset--; }
        });

        int downY = sy + sh - 16;
        drawActionPill(sx, downY, 14, 16, "v", 0xFF1E2940, InventoryOverlay.inRect(mouseX, mouseY, sx, downY, 14, 16));
        registerClick(sx, downY, 14, 16, new ClickAction() {
            public void run() { if (scrollOffset < maxScroll) scrollOffset++; }
        });

        // Scroll track + thumb
        int trackTop = sy + 18;
        int trackH = Math.max(12, downY - trackTop - 2);
        drawRect(sx + 5, trackTop, sx + 9, trackTop + trackH, 0xFF1B2233);
        int thumbH = Math.max(10, trackH / (maxScroll + 1));
        int thumbY = trackTop + (int) (((trackH - thumbH) * (float) scrollOffset) / Math.max(1, maxScroll));
        drawRect(sx + 4, thumbY, sx + 10, thumbY + thumbH, 0xFF3E95D6);
    }

    private void drawTogglePill(int x, int y, int w, int h, boolean on) {
        int bg = on ? 0xFF1A5E3A : 0xFF5A2228;
        int border = on ? 0xFF3BE083 : 0xFFC74652;
        InventoryOverlay.drawBorderedRect(x, y, x + w, y + h, bg, border);
        int knobW = 10;
        int knobX = on ? (x + w - knobW - 2) : (x + 2);
        drawRect(knobX, y + 2, knobX + knobW, y + h - 2, 0xFFF2F6FF);
        String lbl = on ? "ON" : "OFF";
        int tx = on ? (x + 5) : (x + knobW + 6);
        this.fontRendererObj.drawStringWithShadow(lbl, tx, y + 4, 0xFFFFFF);
    }

    private void drawActionPill(int x, int y, int w, int h, String label, int baseColor, boolean hovered) {
        int bg = hovered ? brighten(baseColor) : baseColor;
        int border = hovered ? 0xFF66CCFF : 0xFF3B4A68;
        InventoryOverlay.drawBorderedRect(x, y, x + w, y + h, bg, border);
        this.drawCenteredString(this.fontRendererObj, trimToWidth(label, w - 4), x + w / 2, y + (h - 8) / 2, 0xFFFFFF);
    }

    private static int brighten(int argb) {
        int a = (argb >>> 24) & 255;
        int r = Math.min(255, ((argb >>> 16) & 255) + 22);
        int g = Math.min(255, ((argb >>> 8) & 255) + 22);
        int b = Math.min(255, (argb & 255) + 26);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private void registerClick(int x, int y, int w, int h, ClickAction action) {
        clickZones.add(new ClickZone(x, y, w, h, action));
    }

    // --- Input Handling ---

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);

        if (searchField != null) {
            searchField.mouseClicked(mouseX, mouseY, mouseButton);
        }
        if (activeTab == 3 && getSearchQuery().isEmpty() && !routeManager.isRecording() && routeNameField != null) {
            routeNameField.mouseClicked(mouseX, mouseY, mouseButton);
        }
        if (activeTab == 5 && renameField != null) {
            renameField.mouseClicked(mouseX, mouseY, mouseButton);
        }

        if (mouseButton != 0) return;

        // Check registered interactive zones (last registered on top)
        for (int i = clickZones.size() - 1; i >= 0; i--) {
            ClickZone cz = clickZones.get(i);
            if (cz.contains(mouseX, mouseY)) {
                if (this.mc.thePlayer != null) {
                    this.mc.thePlayer.playSound("gui.button.press", 0.35F, 1.1F);
                }
                cz.action.run();
                return;
            }
        }

        // HUD Dragging when clicking outside the panel on HUD Tab
        if (activeTab == 4 && getSearchQuery().isEmpty() && !InventoryOverlay.inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
            draggingHud = true;
            setSelectedHudPos(mouseX, mouseY);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (draggingHud && activeTab == 4) {
            setSelectedHudPos(mouseX, mouseY);
        }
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
        if (wheel != 0 && maxScroll > 0) {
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
            if (keyCode == Keyboard.KEY_ESCAPE) {
                renamingIndex = -1;
                renameField = null;
                return;
            }
            renameField.textboxKeyTyped(typedChar, keyCode);
            return;
        }

        if (searchField != null && searchField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                searchField.setFocused(false);
                return;
            }
            searchField.textboxKeyTyped(typedChar, keyCode);
            scrollOffset = 0;
            return;
        }

        if (activeTab == 3 && routeNameField != null && routeNameField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                routeNameField.setFocused(false);
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN) {
                RouteManager.RouteScope scope = (routeSection == 0)
                        ? RouteManager.RouteScope.CRYSTAL_HOLLOWS
                        : RouteManager.RouteScope.SKYBLOCK;
                routeManager.startRecording(routeNameField.getText(), scope);
                routeNameField.setText("");
                routeNameField.setFocused(false);
                return;
            }
            routeNameField.textboxKeyTyped(typedChar, keyCode);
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
        if (selectedHud == 0) {
            config.hudX = safeX;
            config.hudY = safeY;
        } else {
            config.checklistX = safeX;
            config.checklistY = safeY;
        }
    }

    private String getSearchQuery() {
        if (searchField == null) return "";
        return searchField.getText().trim().toLowerCase(Locale.US);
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