package com.mcqueen.mod;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.List;

public class McQueenGui extends GuiScreen {

    private static final int ROWS_PER_PAGE = 5;

    private final McQueenConfig config;
    private final CompassTracker tracker;

    private int activeTab = 0; // 0=General, 1=Utilities, 2=HUD, 3=Waypoints
    private int selectedHud = 0; // 0=Compass Timer, 1=Checklist/Day
    private boolean draggingHud = false;

    private int wpPage = 0;
    private int renamingIndex = -1;
    private GuiTextField renameField;

    public McQueenGui(McQueenConfig config, CompassTracker tracker) {
        this.config = config;
        this.tracker = tracker;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();

        int cx = this.width / 2;
        int top = Math.max(24, (this.height - 230) / 2);

        // Top Navigation Tabs
        this.buttonList.add(new GuiButton(1, cx - 156, top, 76, 18, tabLabel(0, "General")));
        this.buttonList.add(new GuiButton(2, cx - 78, top, 76, 18, tabLabel(1, "Utilities")));
        this.buttonList.add(new GuiButton(3, cx + 2, top, 76, 18, tabLabel(2, "HUD")));
        this.buttonList.add(new GuiButton(4, cx + 80, top, 76, 18, tabLabel(3, "Beacons")));

        int y = top + 28;

        if (activeTab == 0) {
            // General & Visuals
            this.buttonList.add(new GuiButton(100, cx - 155, y, 150, 20, boolBtn("Mod Enabled", config.enabled)));
            this.buttonList.add(new GuiButton(101, cx + 5, y, 150, 20, "Mode: " + (config.twoClickMode ? EnumChatFormatting.YELLOW + "2-Click" : EnumChatFormatting.GREEN + "1-Click")));
            y += 24;
            this.buttonList.add(new GuiButton(102, cx - 155, y, 150, 20, boolBtn("Nucleus Beacon", config.nucleusEnabled)));
            this.buttonList.add(new GuiButton(103, cx + 5, y, 150, 20, boolBtn("Show Coords", config.showCoords)));
            y += 24;
            this.buttonList.add(new GuiButton(104, cx - 155, y, 150, 20, boolBtn("Auto-Color", config.autoColorByStructure)));
            this.buttonList.add(new GuiButton(105, cx + 5, y, 150, 20, "Color: " + EnumChatFormatting.AQUA + config.getColorPresetName()));
            y += 24;
            this.buttonList.add(new GuiButton(106, cx - 155, y, 150, 20, "Beam: " + (config.slimBeam ? EnumChatFormatting.GREEN + "Slim" : EnumChatFormatting.YELLOW + "Wide")));
            this.buttonList.add(new GuiButton(107, cx + 5, y, 150, 20, boolBtn("Tracer Line", config.tracerEnabled)));
            y += 24;
            this.buttonList.add(new GuiButton(108, cx - 155, y, 150, 20, boolBtn("Hide Near", config.hideNearEnabled)));
            this.buttonList.add(new GuiButton(109, cx + 5, y, 150, 20, boolBtn("Auto-Hide Done", config.autoHideFinished)));
            y += 28;
            this.buttonList.add(new GuiButton(110, cx - 155, y, 150, 20, EnumChatFormatting.AQUA + "Spawn Test Beacon"));
            this.buttonList.add(new GuiButton(111, cx + 5, y, 150, 20, EnumChatFormatting.RED + "Clear All Beacons"));
        } else if (activeTab == 1) {
            // Crystal Hollows Utilities
            this.buttonList.add(new GuiButton(200, cx - 155, y, 150, 20, boolBtn("Block/Grotto Scan", config.blockScanEnabled)));
            this.buttonList.add(new GuiButton(201, cx + 5, y, 150, 20, boolBtn("Metal Detector", config.metalDetectorEnabled)));
            y += 24;
            this.buttonList.add(new GuiButton(202, cx - 155, y, 150, 20, boolBtn("Rare Mob Radar", config.rareMobRadarEnabled)));
            this.buttonList.add(new GuiButton(203, cx + 5, y, 150, 20, boolBtn("Powder Chest ESP", config.chestEspEnabled)));
            y += 24;
            this.buttonList.add(new GuiButton(204, cx - 155, y, 150, 20, boolBtn("Chat Coords", config.chatCoordsEnabled)));
            this.buttonList.add(new GuiButton(205, cx + 5, y, 150, 20, boolBtn("Mining Route", config.routeEnabled)));
            y += 24;
            this.buttonList.add(new GuiButton(206, cx - 155, y, 150, 20, boolBtn("Debug Logs", config.debugMode)));
            this.buttonList.add(new GuiButton(207, cx + 5, y, 150, 20, EnumChatFormatting.GREEN + "Route: Add Point"));
            y += 24;
            this.buttonList.add(new GuiButton(208, cx - 155, y, 100, 20, EnumChatFormatting.YELLOW + "Route: Next"));
            this.buttonList.add(new GuiButton(209, cx - 50, y, 100, 20, EnumChatFormatting.GOLD + "Route: Undo"));
            this.buttonList.add(new GuiButton(210, cx + 55, y, 100, 20, EnumChatFormatting.RED + "Route: Clear"));
        } else if (activeTab == 2) {
            // HUD Layout & Position
            this.buttonList.add(new GuiButton(300, cx - 155, y, 100, 20, boolBtn("Timer", config.timerHudEnabled)));
            this.buttonList.add(new GuiButton(301, cx - 50, y, 100, 20, boolBtn("Checklist", config.checklistHudEnabled)));
            this.buttonList.add(new GuiButton(302, cx + 55, y, 100, 20, boolBtn("Lobby Day", config.lobbyDayEnabled)));
            y += 26;
            this.buttonList.add(new GuiButton(303, cx - 155, y, 310, 20,
                    "Moving: " + EnumChatFormatting.AQUA + (selectedHud == 0 ? "Compass Timer HUD" : "Checklist & Day HUD")
                            + EnumChatFormatting.GRAY + " (Tap to switch)"));
            y += 28;
            this.buttonList.add(new GuiButton(304, cx - 35, y, 70, 20, "Up"));
            y += 22;
            this.buttonList.add(new GuiButton(305, cx - 110, y, 70, 20, "Left"));
            this.buttonList.add(new GuiButton(306, cx - 35, y, 70, 20, "Reset"));
            this.buttonList.add(new GuiButton(307, cx + 40, y, 70, 20, "Right"));
            y += 22;
            this.buttonList.add(new GuiButton(308, cx - 35, y, 70, 20, "Down"));
        } else if (activeTab == 3) {
            // Individual Waypoint Manager
            List<CompassTracker.Waypoint> all = tracker.getAllSavedWaypoints();
            int totalPages = Math.max(1, (all.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
            if (wpPage >= totalPages) wpPage = totalPages - 1;
            if (wpPage < 0) wpPage = 0;

            if (renamingIndex >= 0 && renamingIndex < all.size()) {
                renameField = new GuiTextField(449, this.fontRendererObj, cx - 110, y + 36, 220, 20);
                renameField.setMaxStringLength(32);
                renameField.setText(all.get(renamingIndex).name);
                renameField.setFocused(true);
                this.buttonList.add(new GuiButton(450, cx - 110, y + 66, 105, 20, EnumChatFormatting.GREEN + "Save Name"));
                this.buttonList.add(new GuiButton(451, cx + 5, y + 66, 105, 20, EnumChatFormatting.RED + "Cancel"));
            } else {
                renameField = null;
                int start = wpPage * ROWS_PER_PAGE;
                int end = Math.min(all.size(), start + ROWS_PER_PAGE);
                for (int i = start; i < end; i++) {
                    int row = i - start;
                    int rowY = y + row * 24;
                    CompassTracker.Waypoint wp = all.get(i);
                    String visTxt = wp.hidden ? (EnumChatFormatting.RED + "Hidden") : (EnumChatFormatting.GREEN + "Shown");
                    this.buttonList.add(new GuiButton(500 + row * 3, cx + 18, rowY, 46, 18, visTxt));
                    this.buttonList.add(new GuiButton(500 + row * 3 + 1, cx + 67, rowY, 50, 18, EnumChatFormatting.YELLOW + "Rename"));
                    this.buttonList.add(new GuiButton(500 + row * 3 + 2, cx + 120, rowY, 36, 18, EnumChatFormatting.RED + "Del"));
                }

                int footY = y + 126;
                this.buttonList.add(new GuiButton(460, cx - 155, footY, 52, 18, "< Prev"));
                this.buttonList.add(new GuiButton(461, cx - 100, footY, 52, 18, "Next >"));
                this.buttonList.add(new GuiButton(462, cx - 35, footY, 90, 18, EnumChatFormatting.GREEN + "+ Add Here"));
                this.buttonList.add(new GuiButton(463, cx + 60, footY, 95, 18, EnumChatFormatting.RED + "Clear All"));
            }
        }

        // Bottom Done Button
        this.buttonList.add(new GuiButton(99, cx - 50, top + 198, 100, 20, "Done"));
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        int id = button.id;

        if (id == 99) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (id >= 1 && id <= 4) {
            activeTab = id - 1;
            renamingIndex = -1;
            initGui();
            return;
        }

        // Tab 0: General & Visuals
        if (id == 100) { config.enabled = !config.enabled; config.save(); }
        else if (id == 101) { config.twoClickMode = !config.twoClickMode; config.save(); }
        else if (id == 102) { config.nucleusEnabled = !config.nucleusEnabled; config.save(); }
        else if (id == 103) { config.showCoords = !config.showCoords; config.save(); }
        else if (id == 104) { config.autoColorByStructure = !config.autoColorByStructure; config.save(); }
        else if (id == 105) { config.cycleBeamColor(); }
        else if (id == 106) { config.slimBeam = !config.slimBeam; config.save(); }
        else if (id == 107) { config.tracerEnabled = !config.tracerEnabled; config.save(); }
        else if (id == 108) { config.hideNearEnabled = !config.hideNearEnabled; config.save(); }
        else if (id == 109) { config.autoHideFinished = !config.autoHideFinished; config.save(); }
        else if (id == 110) { tracker.spawnTestBeacon(); this.mc.displayGuiScreen(null); return; }
        else if (id == 111) { tracker.clearAll(true); }

        // Tab 1: Utilities
        else if (id == 200) { config.blockScanEnabled = !config.blockScanEnabled; config.save(); }
        else if (id == 201) { config.metalDetectorEnabled = !config.metalDetectorEnabled; config.save(); }
        else if (id == 202) { config.rareMobRadarEnabled = !config.rareMobRadarEnabled; config.save(); }
        else if (id == 203) { config.chestEspEnabled = !config.chestEspEnabled; config.save(); }
        else if (id == 204) { config.chatCoordsEnabled = !config.chatCoordsEnabled; config.save(); }
        else if (id == 205) { config.routeEnabled = !config.routeEnabled; config.save(); }
        else if (id == 206) { config.debugMode = !config.debugMode; config.save(); }
        else if (id == 207) { tracker.addRoutePoint(); }
        else if (id == 208) { tracker.nextRoutePoint(); }
        else if (id == 209) { tracker.removeLastRoutePoint(); }
        else if (id == 210) { tracker.clearRoute(); }

        // Tab 2: HUD Layout
        else if (id == 300) { config.timerHudEnabled = !config.timerHudEnabled; config.save(); }
        else if (id == 301) { config.checklistHudEnabled = !config.checklistHudEnabled; config.save(); }
        else if (id == 302) { config.lobbyDayEnabled = !config.lobbyDayEnabled; config.save(); }
        else if (id == 303) { selectedHud = (selectedHud == 0) ? 1 : 0; }
        else if (id == 304) { nudgeSelectedHud(0, -6); }
        else if (id == 305) { nudgeSelectedHud(-6, 0); }
        else if (id == 306) {
            if (selectedHud == 0) { config.hudX = 10; config.hudY = 10; }
            else { config.checklistX = 10; config.checklistY = 34; }
            config.save();
        }
        else if (id == 307) { nudgeSelectedHud(6, 0); }
        else if (id == 308) { nudgeSelectedHud(0, 6); }

        // Tab 3: Waypoint Manager
        else if (id == 450 && renameField != null) {
            tracker.renameWaypoint(renamingIndex, renameField.getText());
            renamingIndex = -1;
        } else if (id == 451) {
            renamingIndex = -1;
        } else if (id == 460) {
            if (wpPage > 0) wpPage--;
        } else if (id == 461) {
            int maxPage = Math.max(0, (tracker.getAllSavedWaypoints().size() - 1) / ROWS_PER_PAGE);
            if (wpPage < maxPage) wpPage++;
        } else if (id == 462) {
            tracker.addManualWaypoint("Saved Spot");
        } else if (id == 463) {
            tracker.clearAll(true);
            wpPage = 0;
        } else if (id >= 500) {
            int offset = id - 500;
            int row = offset / 3;
            int action = offset % 3;
            int index = wpPage * ROWS_PER_PAGE + row;
            if (action == 0) tracker.toggleWaypointHidden(index);
            else if (action == 1) renamingIndex = index;
            else if (action == 2) tracker.removeWaypoint(index);
        }

        initGui();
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

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (renameField != null) {
            renameField.mouseClicked(mouseX, mouseY, mouseButton);
        }
        // Allow dragging selected HUD anywhere outside buttons while on Tab 2
        if (activeTab == 2 && mouseButton == 0 && !isMouseOverAnyButton(mouseX, mouseY)) {
            draggingHud = true;
            setSelectedHudPos(mouseX, mouseY);
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (activeTab == 2 && draggingHud) {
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

    private boolean isMouseOverAnyButton(int mx, int my) {
        for (int i = 0; i < this.buttonList.size(); i++) {
            GuiButton b = this.buttonList.get(i);
            if (mx >= b.xPosition && mx <= b.xPosition + b.width
                    && my >= b.yPosition && my <= b.yPosition + b.height) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (renameField != null) {
            if (keyCode == Keyboard.KEY_RETURN) {
                tracker.renameWaypoint(renamingIndex, renameField.getText());
                renamingIndex = -1;
                initGui();
                return;
            }
            if (keyCode == Keyboard.KEY_ESCAPE) {
                renamingIndex = -1;
                initGui();
                return;
            }
            renameField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (renameField != null) {
            renameField.updateCursorCounter();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        int cx = this.width / 2;
        int top = Math.max(24, (this.height - 230) / 2);

        // Clean translucent center panel (keeps HUD preview visible on Tab 2)
        int bgAlpha = (activeTab == 2) ? 0x66000000 : 0xB80F121A;
        drawRect(cx - 166, top - 18, cx + 166, top + 224, bgAlpha);

        this.drawCenteredString(
                this.fontRendererObj,
                EnumChatFormatting.GOLD + "McQueen's mod " + EnumChatFormatting.AQUA + "[Fakepixel] " + EnumChatFormatting.GREEN + "v2.0",
                cx, top - 13, 0xFFFFFF
        );

        int y = top + 28;
        if (activeTab == 1) {
            String routeInfo = EnumChatFormatting.GRAY + "Saved Route Points: " + EnumChatFormatting.AQUA + config.routePoints.size()
                    + EnumChatFormatting.GRAY + "  (Tip: /mq r add | /mq s)";
            this.drawCenteredString(this.fontRendererObj, routeInfo, cx, top + 180, 0xFFFFFF);
        } else if (activeTab == 2) {
            String tip = EnumChatFormatting.GRAY + "Drag anywhere outside buttons or use arrows to move HUD";
            this.drawCenteredString(this.fontRendererObj, tip, cx, top + 178, 0xFFFFFF);
        } else if (activeTab == 3) {
            List<CompassTracker.Waypoint> all = tracker.getAllSavedWaypoints();
            if (renamingIndex >= 0 && renameField != null) {
                this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.YELLOW + "Enter new beacon name:", cx, y + 20, 0xFFFFFF);
                renameField.drawTextBox();
            } else if (all.isEmpty()) {
                this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "No saved beacons yet in this lobby.", cx, y + 48, 0xFFFFFF);
                this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.DARK_GRAY + "Use a Wishing Compass or tap '+ Add Here'", cx, y + 62, 0xFFFFFF);
            } else {
                int start = wpPage * ROWS_PER_PAGE;
                int end = Math.min(all.size(), start + ROWS_PER_PAGE);
                for (int i = start; i < end; i++) {
                    int row = i - start;
                    int rowY = y + row * 24;
                    CompassTracker.Waypoint wp = all.get(i);
                    String title = wp.name;
                    if (title.length() > 19) title = title.substring(0, 18) + "..";
                    String coords = (int) Math.round(wp.x) + ", " + (int) Math.round(wp.y) + ", " + (int) Math.round(wp.z);
                    int col = wp.hidden ? 0xFF888888 : 0xFF55FFFF;
                    this.drawString(this.fontRendererObj, title, cx - 154, rowY + 1, col);
                    this.drawString(this.fontRendererObj, EnumChatFormatting.GRAY + coords, cx - 154, rowY + 10, 0xAAAAAA);
                }
            }
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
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

    private String tabLabel(int index, String label) {
        return (activeTab == index)
                ? (EnumChatFormatting.AQUA + "" + EnumChatFormatting.BOLD + label)
                : (EnumChatFormatting.GRAY + label);
    }

    private static String boolBtn(String name, boolean state) {
        return name + ": " + (state ? (EnumChatFormatting.GREEN + "ON") : (EnumChatFormatting.RED + "OFF"));
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
    }
