package com.mcqueen.mod;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class InvButtonEditorGui extends GuiScreen {

    private static final int BTN_SIZE = 20;
    private static final int INV_W = 176;
    private static final int INV_H = 166;

    // Exact NEU clickable anchor slots: Left, Right, Top, Bottom + INNER 2x2 Crafting Area!
    private static final int[][] NEU_ANCHORS = {
            // Left column (7)
            {-24, 2}, {-24, 25}, {-24, 48}, {-24, 71}, {-24, 94}, {-24, 117}, {-24, 140},
            // Right column (7)
            {180, 2}, {180, 25}, {180, 48}, {180, 71}, {180, 94}, {180, 117}, {180, 140},
            // Top row (8)
            {2, -24}, {25, -24}, {48, -24}, {71, -24}, {94, -24}, {117, -24}, {140, -24}, {163, -24},
            // Bottom row (8)
            {2, 170}, {25, 170}, {48, 170}, {71, 170}, {94, 170}, {117, 170}, {140, 170}, {163, 170},
            // Inner NEU 2x2 Crafting Area + Output Slot (5 slots inside inventory!)
            {86, 24}, {108, 24}, {86, 46}, {108, 46}, {142, 34}
    };

    private final GuiScreen parentScreen;
    private final McQueenConfig config;
    private final RecipeDatabase recipeDb;

    private int invLeft;
    private int invTop;

    private int selectedIndex = -1;
    private boolean dragging = false;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    private int modalMode = 0; // 0 = Canvas, 1 = Edit Modal, 2 = 100+ Icon Picker
    private GuiTextField labelField;
    private GuiTextField cmdField;
    private GuiTextField iconSearchField;

    private int iconPickerTab = 0;
    private int iconPickerPage = 0;
    private List<IconLibrary.IconEntry> pickerResults = new ArrayList<IconLibrary.IconEntry>();

    private String statusBanner = "";
    private long statusExpireMs = 0L;

    public InvButtonEditorGui(GuiScreen parentScreen, McQueenConfig config, RecipeDatabase recipeDb) {
        this.parentScreen = parentScreen;
        this.config = config;
        this.recipeDb = recipeDb;
        IconLibrary.init();
        if (!config.invButtons.isEmpty()) selectedIndex = 0;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        invLeft = (this.width - INV_W) / 2;
        invTop = Math.max(30, (this.height - INV_H) / 2);

        if (modalMode == 1 && hasValidSelection()) {
            McQueenConfig.InvButton btn = config.invButtons.get(selectedIndex);
            int mx = (this.width - 236) / 2;
            int my = (this.height - 166) / 2;
            labelField = new GuiTextField(811, this.fontRendererObj, mx + 12, my + 30, 212, 15);
            labelField.setMaxStringLength(28);
            labelField.setText(btn.label);
            cmdField = new GuiTextField(812, this.fontRendererObj, mx + 12, my + 62, 212, 15);
            cmdField.setMaxStringLength(64);
            cmdField.setText(btn.command);
        } else if (modalMode == 2) {
            int pw = Math.min(286, this.width - 20);
            int ph = Math.min(204, this.height - 20);
            int px = (this.width - pw) / 2;
            int py = (this.height - ph) / 2;
            String oldQ = (iconSearchField != null) ? iconSearchField.getText() : "";
            iconSearchField = new GuiTextField(813, this.fontRendererObj, px + 10, py + 44, pw - 20, 14);
            iconSearchField.setMaxStringLength(32);
            iconSearchField.setText(oldQ);
            iconSearchField.setFocused(true);
            refreshIconPicker();
        }
    }

    private void refreshIconPicker() {
        String q = (iconSearchField != null) ? iconSearchField.getText() : "";
        pickerResults = IconLibrary.searchIcons(iconPickerTab, q, recipeDb);
        iconPickerPage = 0;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, this.width, this.height, 0xCC0D0D12);

        this.drawCenteredString(this.fontRendererObj,
                EnumChatFormatting.AQUA + "NEU Button Editor " + EnumChatFormatting.GRAY + "(Tap outer or inner 2x2 boxes, or drag)",
                this.width / 2, 7, 0xFFFFFF);

        // Left Tools Sidebar
        int leftPanelX = Math.max(6, invLeft - 114);
        int sideY = invTop;
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "Layout", leftPanelX + 40, sideY + 2, 0xAAAAAA);
        drawFlatBtn(leftPanelX, sideY + 14, 80, 17, EnumChatFormatting.GREEN + "+ Add Btn", 0xFF1F3E2D, mouseX, mouseY);
        drawFlatBtn(leftPanelX, sideY + 34, 80, 17, EnumChatFormatting.AQUA + "Edit Selected", 0xFF1F3145, mouseX, mouseY);
        drawFlatBtn(leftPanelX, sideY + 54, 80, 17, "Snap: " + (config.invButtonGridSnap ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"), 0xFF23232D, mouseX, mouseY);
        drawFlatBtn(leftPanelX, sideY + 74, 80, 17, config.getInvButtonStyleName(), 0xFF23232D, mouseX, mouseY);
        drawFlatBtn(leftPanelX, sideY + 98, 80, 17, EnumChatFormatting.YELLOW + "Copy Layout", 0xFF332D1B, mouseX, mouseY);
        drawFlatBtn(leftPanelX, sideY + 118, 80, 17, EnumChatFormatting.YELLOW + "Paste Layout", 0xFF332D1B, mouseX, mouseY);
        drawFlatBtn(leftPanelX, sideY + 144, 80, 18, EnumChatFormatting.WHITE + "Done", 0xFF2D2D38, mouseX, mouseY);

        // Right Presets Sidebar
        int rightPanelX = Math.min(this.width - 88, invLeft + INV_W + 32);
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "Presets", rightPanelX + 41, sideY + 2, 0xAAAAAA);
        drawFlatBtn(rightPanelX, sideY + 14, 82, 17, "NEU Classic", 0xFF232A38, mouseX, mouseY);
        drawFlatBtn(rightPanelX, sideY + 34, 82, 17, "Hollows Pro", 0xFF2D2238, mouseX, mouseY);
        drawFlatBtn(rightPanelX, sideY + 54, 82, 17, "Slayer/Dng", 0xFF382424, mouseX, mouseY);
        drawFlatBtn(rightPanelX, sideY + 78, 82, 17, EnumChatFormatting.RED + "Clear All", 0xFF4A2020, mouseX, mouseY);

        // Center Inventory Preview (Shows Armor + Character Box + 2x2 Crafting Area + Main Inventory)
        InventoryOverlay.drawBorderedRect(invLeft, invTop, invLeft + INV_W, invTop + INV_H, 0xE6191920, 0xFF424250);
        InventoryOverlay.drawBorderedRect(invLeft + 25, invTop + 7, invLeft + 77, invTop + 77, 0xAA121217, 0xFF30303C);
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.DARK_GRAY + "Player", invLeft + 51, invTop + 38, 0x666666);
        InventoryOverlay.drawBorderedRect(invLeft + 7, invTop + 83, invLeft + 169, invTop + 159, 0xAA121217, 0xFF30303C);
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "Main Inventory Slots", invLeft + 88, invTop + 114, 0x888888);

        // Draw Empty Textured NEU Anchor Slots (Outer + Inner 2x2!)
        for (int i = 0; i < NEU_ANCHORS.length; i++) {
            int ax = invLeft + NEU_ANCHORS[i][0];
            int ay = invTop + NEU_ANCHORS[i][1];
            if (isAnchorOccupied(NEU_ANCHORS[i][0], NEU_ANCHORS[i][1])) continue;
            boolean hov = (modalMode == 0) && InventoryOverlay.inRect(mouseX, mouseY, ax, ay, BTN_SIZE, BTN_SIZE);
            InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_BUTTONS, ax, ay, hov ? 22 : 0, 44, BTN_SIZE, BTN_SIZE, 128.0F, 64.0F);
        }

        // Draw Configured Buttons with Real PNG Sprites
        for (int i = 0; i < config.invButtons.size(); i++) {
            McQueenConfig.InvButton btn = config.invButtons.get(i);
            int bx = invLeft + btn.relX;
            int by = invTop + btn.relY;
            boolean isSel = (i == selectedIndex);
            boolean hov = (modalMode == 0) && InventoryOverlay.inRect(mouseX, mouseY, bx, by, BTN_SIZE, BTN_SIZE);

            InventoryOverlay.drawStyledButtonBox(this.mc, bx, by, BTN_SIZE, BTN_SIZE, config.invButtonStyle, hov || isSel);
            if (isSel) {
                InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_BUTTONS, bx, by, 44, 44, BTN_SIZE, BTN_SIZE, 128.0F, 64.0F);
            }
            ItemStack icon = IconLibrary.resolveIcon(btn.iconItem, recipeDb);
            renderItem(icon, bx + 2, by + 2);
            if (!btn.enabled) {
                drawRect(bx + 1, by + 1, bx + BTN_SIZE - 1, by + BTN_SIZE - 1, 0x99440000);
            }
        }

        // Bottom Status
        String bottomTxt;
        if (System.currentTimeMillis() < statusExpireMs && !statusBanner.isEmpty()) {
            bottomTxt = statusBanner;
        } else if (hasValidSelection()) {
            McQueenConfig.InvButton b = config.invButtons.get(selectedIndex);
            bottomTxt = EnumChatFormatting.AQUA + b.label + EnumChatFormatting.GRAY + " (" + b.command + ")  "
                    + EnumChatFormatting.DARK_GRAY + "Pos: " + b.relX + ", " + b.relY;
        } else {
            bottomTxt = EnumChatFormatting.GRAY + "Tap any empty slot around or inside the 2x2 area to add a button";
        }
        this.drawCenteredString(this.fontRendererObj, bottomTxt, this.width / 2, this.height - 13, 0xFFFFFF);

        if (modalMode == 1 && hasValidSelection()) drawEditModal(mouseX, mouseY);
        else if (modalMode == 2 && hasValidSelection()) drawIconPickerModal(mouseX, mouseY);
    }

    private void drawEditModal(int mouseX, int mouseY) {
        GlStateManager.pushMatrix();
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        GlStateManager.translate(0.0F, 0.0F, 260.0F);
        drawRect(0, 0, this.width, this.height, 0x99000000);
        McQueenConfig.InvButton btn = config.invButtons.get(selectedIndex);
        int mx = (this.width - 236) / 2;
        int my = (this.height - 166) / 2;

        InventoryOverlay.drawBorderedRect(mx, my, mx + 236, my + 166, 0xF519191E, 0xFF454554);
        drawRect(mx + 1, my + 1, mx + 235, my + 18, 0xFF22222A);
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.AQUA + "Edit Quick Button", mx + 118, my + 5, 0xFFFFFF);

        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Tooltip Label:", mx + 12, my + 21, 0xBBBBBB);
        if (labelField != null) labelField.drawTextBox();

        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Command (e.g. /warp cn, /ec, /mq c):", mx + 12, my + 53, 0xBBBBBB);
        if (cmdField != null) cmdField.drawTextBox();

        InventoryOverlay.drawBorderedRect(mx + 12, my + 86, mx + 36, my + 110, 0xFF141418, 0xFF3E3E4C);
        renderItem(IconLibrary.resolveIcon(btn.iconItem, recipeDb), mx + 16, my + 90);
        drawFlatBtn(mx + 42, my + 89, 182, 18, EnumChatFormatting.AQUA + "Pick Icon (100+ Heads & Items)", 0xFF1F3347, mouseX, mouseY);

        drawFlatBtn(mx + 12, my + 116, 102, 18,
                "Active: " + (btn.enabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"), 0xFF23232D, mouseX, mouseY);
        drawFlatBtn(mx + 122, my + 116, 102, 18, EnumChatFormatting.RED + "Delete", 0xFF522222, mouseX, mouseY);

        drawFlatBtn(mx + 12, my + 140, 102, 18, EnumChatFormatting.GREEN + "Save", 0xFF1F4D34, mouseX, mouseY);
        drawFlatBtn(mx + 122, my + 140, 102, 18, "Cancel", 0xFF2B2B36, mouseX, mouseY);
        GlStateManager.popMatrix();
    }

    private void drawIconPickerModal(int mouseX, int mouseY) {
        GlStateManager.pushMatrix();
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        GlStateManager.translate(0.0F, 0.0F, 260.0F);
        drawRect(0, 0, this.width, this.height, 0xAA000000);
        int pw = Math.min(286, this.width - 20);
        int ph = Math.min(204, this.height - 20);
        int px = (this.width - pw) / 2;
        int py = (this.height - ph) / 2;

        InventoryOverlay.drawBorderedRect(px, py, px + pw, py + ph, 0xF519191E, 0xFF454554);
        drawRect(px + 1, py + 1, px + pw - 1, py + 20, 0xFF22222A);
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "Choose Icon (" + pickerResults.size() + ")", px + 8, py + 6, 0xFFFFFF);
        drawFlatBtn(px + pw - 22, py + 3, 18, 14, "X", 0xFF5A2525, mouseX, mouseY);

        int tw = (pw - 24) / 3;
        drawFlatBtn(px + 8, py + 24, tw, 15, (iconPickerTab == 0 ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + "SkyBlock", iconPickerTab == 0 ? 0xFF243447 : 0xFF1E1E26, mouseX, mouseY);
        drawFlatBtn(px + 12 + tw, py + 24, tw, 15, (iconPickerTab == 1 ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + "Vanilla", iconPickerTab == 1 ? 0xFF243447 : 0xFF1E1E26, mouseX, mouseY);
        drawFlatBtn(px + 16 + tw * 2, py + 24, tw, 15, (iconPickerTab == 2 ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + "Repo Items", iconPickerTab == 2 ? 0xFF243447 : 0xFF1E1E26, mouseX, mouseY);

        if (iconSearchField != null) {
            iconSearchField.xPosition = px + 8;
            iconSearchField.yPosition = py + 43;
            iconSearchField.width = pw - 16;
            iconSearchField.drawTextBox();
            if (!iconSearchField.isFocused() && iconSearchField.getText().isEmpty()) {
                this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.DARK_GRAY + "Search icons...", px + 12, py + 46, 0x666666);
            }
        }

        int gx = px + 8;
        int gy = py + 62;
        int cell = 22;
        int gap = 3;
        int cols = Math.max(1, (pw - 16) / (cell + gap));
        int rows = Math.max(1, (ph - 84) / (cell + gap));
        int perPage = cols * rows;
        int totalPages = Math.max(1, (pickerResults.size() + perPage - 1) / perPage);
        if (iconPickerPage >= totalPages) iconPickerPage = totalPages - 1;
        if (iconPickerPage < 0) iconPickerPage = 0;

        int start = iconPickerPage * perPage;
        int end = Math.min(pickerResults.size(), start + perPage);
        String hoveredLabel = null;

        for (int i = start; i < end; i++) {
            int local = i - start;
            int col = local % cols;
            int row = local / cols;
            int cx = gx + col * (cell + gap);
            int cy = gy + row * (cell + gap);
            IconLibrary.IconEntry ie = pickerResults.get(i);
            boolean hov = InventoryOverlay.inRect(mouseX, mouseY, cx, cy, cell, cell);
            InventoryOverlay.drawBorderedRect(cx, cy, cx + cell, cy + cell, hov ? 0xFF2C3B52 : 0xFF1E1E26, hov ? 0xFF55CCFF : 0xFF33333F);
            renderItem(ie.getStack(recipeDb), cx + 3, cy + 3);
            if (hov) hoveredLabel = ie.label;
        }

        int fy = py + ph - 19;
        drawFlatBtn(px + 8, fy, 26, 14, "<", 0xFF23232D, mouseX, mouseY);
        drawFlatBtn(px + pw - 34, fy, 26, 14, ">", 0xFF23232D, mouseX, mouseY);
        String centerTxt = hoveredLabel != null ? (EnumChatFormatting.AQUA + hoveredLabel)
                : (EnumChatFormatting.GRAY + "Page " + (iconPickerPage + 1) + "/" + totalPages);
        this.drawCenteredString(this.fontRendererObj, centerTxt, px + pw / 2, fy + 3, 0xFFFFFF);
        GlStateManager.popMatrix();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);

        if (modalMode == 2) { handleIconPickerClick(mouseX, mouseY, mouseButton); return; }
        if (modalMode == 1) { handleEditModalClick(mouseX, mouseY, mouseButton); return; }

        int leftPanelX = Math.max(6, invLeft - 114);
        int sideY = invTop;
        int rightPanelX = Math.min(this.width - 88, invLeft + INV_W + 32);

        if (mouseButton == 0) {
            if (InventoryOverlay.inRect(mouseX, mouseY, leftPanelX, sideY + 14, 80, 17)) {
                createAndEditButton(2 + (config.invButtons.size() % 7) * 23, -24);
                return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, leftPanelX, sideY + 34, 80, 17) && hasValidSelection()) {
                modalMode = 1; initGui(); return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, leftPanelX, sideY + 54, 80, 17)) {
                config.invButtonGridSnap = !config.invButtonGridSnap; config.save(); return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, leftPanelX, sideY + 74, 80, 17)) {
                config.cycleInvButtonStyle(); return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, leftPanelX, sideY + 98, 80, 17)) {
                GuiScreen.setClipboardString(config.exportInvButtons());
                showStatus(EnumChatFormatting.GREEN + "Copied button layout to clipboard!");
                return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, leftPanelX, sideY + 118, 80, 17)) {
                if (config.importInvButtons(GuiScreen.getClipboardString())) {
                    selectedIndex = config.invButtons.isEmpty() ? -1 : 0;
                    showStatus(EnumChatFormatting.GREEN + "Imported button layout!");
                } else {
                    showStatus(EnumChatFormatting.RED + "Clipboard has no valid layout.");
                }
                return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, leftPanelX, sideY + 144, 80, 18)) {
                config.save(); this.mc.displayGuiScreen(parentScreen); return;
            }

            if (InventoryOverlay.inRect(mouseX, mouseY, rightPanelX, sideY + 14, 82, 17)) {
                config.applyInvPreset(0); config.save(); selectedIndex = 0; showStatus(EnumChatFormatting.AQUA + "Applied NEU Classic preset."); return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, rightPanelX, sideY + 34, 82, 17)) {
                config.applyInvPreset(1); config.save(); selectedIndex = 0; showStatus(EnumChatFormatting.LIGHT_PURPLE + "Applied Hollows Pro preset."); return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, rightPanelX, sideY + 54, 82, 17)) {
                config.applyInvPreset(2); config.save(); selectedIndex = 0; showStatus(EnumChatFormatting.GOLD + "Applied Slayer/Dng preset."); return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, rightPanelX, sideY + 78, 82, 17)) {
                config.invButtons.clear(); config.save(); selectedIndex = -1; showStatus(EnumChatFormatting.YELLOW + "Cleared all buttons."); return;
            }
        }

        for (int i = config.invButtons.size() - 1; i >= 0; i--) {
            McQueenConfig.InvButton btn = config.invButtons.get(i);
            int bx = invLeft + btn.relX;
            int by = invTop + btn.relY;
            if (InventoryOverlay.inRect(mouseX, mouseY, bx, by, BTN_SIZE, BTN_SIZE)) {
                selectedIndex = i;
                if (mouseButton == 1) { modalMode = 1; initGui(); }
                else if (mouseButton == 0) { dragging = true; dragOffsetX = mouseX - bx; dragOffsetY = mouseY - by; }
                return;
            }
        }

        if (mouseButton == 0) {
            for (int i = 0; i < NEU_ANCHORS.length; i++) {
                int rx = NEU_ANCHORS[i][0];
                int ry = NEU_ANCHORS[i][1];
                if (isAnchorOccupied(rx, ry)) continue;
                if (InventoryOverlay.inRect(mouseX, mouseY, invLeft + rx, invTop + ry, BTN_SIZE, BTN_SIZE)) {
                    createAndEditButton(rx, ry);
                    return;
                }
            }
        }
    }

    private void handleEditModalClick(int mouseX, int mouseY, int mouseButton) {
        if (labelField != null) labelField.mouseClicked(mouseX, mouseY, mouseButton);
        if (cmdField != null) cmdField.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0 || !hasValidSelection()) return;

        McQueenConfig.InvButton btn = config.invButtons.get(selectedIndex);
        int mx = (this.width - 236) / 2;
        int my = (this.height - 166) / 2;

        if (InventoryOverlay.inRect(mouseX, mouseY, mx + 42, my + 89, 182, 18)) {
            if (!labelField.getText().trim().isEmpty()) btn.label = labelField.getText().trim();
            if (!cmdField.getText().trim().isEmpty()) btn.command = cmdField.getText().trim();
            modalMode = 2; initGui(); return;
        }
        if (InventoryOverlay.inRect(mouseX, mouseY, mx + 12, my + 116, 102, 18)) { btn.enabled = !btn.enabled; config.save(); return; }
        if (InventoryOverlay.inRect(mouseX, mouseY, mx + 122, my + 116, 102, 18)) {
            config.invButtons.remove(selectedIndex);
            selectedIndex = config.invButtons.isEmpty() ? -1 : Math.min(selectedIndex, config.invButtons.size() - 1);
            modalMode = 0; config.save(); return;
        }
        if (InventoryOverlay.inRect(mouseX, mouseY, mx + 12, my + 140, 102, 18)) {
            if (!labelField.getText().trim().isEmpty()) btn.label = labelField.getText().trim();
            if (!cmdField.getText().trim().isEmpty()) btn.command = cmdField.getText().trim();
            modalMode = 0; config.save(); return;
        }
        if (InventoryOverlay.inRect(mouseX, mouseY, mx + 122, my + 140, 102, 18)) modalMode = 0;
    }

    private void handleIconPickerClick(int mouseX, int mouseY, int mouseButton) {
        if (iconSearchField != null) iconSearchField.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0 || !hasValidSelection()) return;

        int pw = Math.min(286, this.width - 20);
        int ph = Math.min(204, this.height - 20);
        int px = (this.width - pw) / 2;
        int py = (this.height - ph) / 2;

        if (InventoryOverlay.inRect(mouseX, mouseY, px + pw - 22, py + 3, 18, 14)) { modalMode = 1; initGui(); return; }

        int tw = (pw - 24) / 3;
        if (InventoryOverlay.inRect(mouseX, mouseY, px + 8, py + 24, tw, 15)) { iconPickerTab = 0; refreshIconPicker(); return; }
        if (InventoryOverlay.inRect(mouseX, mouseY, px + 12 + tw, py + 24, tw, 15)) { iconPickerTab = 1; refreshIconPicker(); return; }
        if (InventoryOverlay.inRect(mouseX, mouseY, px + 16 + tw * 2, py + 24, tw, 15)) { iconPickerTab = 2; refreshIconPicker(); return; }

        int fy = py + ph - 19;
        if (InventoryOverlay.inRect(mouseX, mouseY, px + 8, fy, 26, 14)) { if (iconPickerPage > 0) iconPickerPage--; return; }
        if (InventoryOverlay.inRect(mouseX, mouseY, px + pw - 34, fy, 26, 14)) { iconPickerPage++; return; }

        int gx = px + 8;
        int gy = py + 62;
        int cell = 22;
        int gap = 3;
        int cols = Math.max(1, (pw - 16) / (cell + gap));
        int rows = Math.max(1, (ph - 84) / (cell + gap));
        int perPage = cols * rows;
        int start = iconPickerPage * perPage;
        int end = Math.min(pickerResults.size(), start + perPage);

        for (int i = start; i < end; i++) {
            int local = i - start;
            int col = local % cols;
            int row = local / cols;
            int cx = gx + col * (cell + gap);
            int cy = gy + row * (cell + gap);
            if (InventoryOverlay.inRect(mouseX, mouseY, cx, cy, cell, cell)) {
                config.invButtons.get(selectedIndex).iconItem = pickerResults.get(i).id;
                config.save();
                modalMode = 1;
                initGui();
                return;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (modalMode == 0 && dragging && hasValidSelection()) {
            McQueenConfig.InvButton btn = config.invButtons.get(selectedIndex);
            int rawRelX = (mouseX - dragOffsetX) - invLeft;
            int rawRelY = (mouseY - dragOffsetY) - invTop;
            if (config.invButtonGridSnap) {
                rawRelX = snapCoord(rawRelX, INV_W);
                rawRelY = snapCoord(rawRelY, INV_H);
            }
            btn.relX = clamp(rawRelX, -invLeft + 2, (this.width - BTN_SIZE - 2) - invLeft);
            btn.relY = clamp(rawRelY, 20 - invTop, (this.height - BTN_SIZE - 16) - invTop);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        if (dragging) { dragging = false; config.save(); }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && modalMode == 2) {
            if (wheel > 0 && iconPickerPage > 0) iconPickerPage--;
            else if (wheel < 0) iconPickerPage++;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (modalMode == 2) {
            if (keyCode == Keyboard.KEY_ESCAPE) { modalMode = 1; initGui(); return; }
            if (iconSearchField != null && iconSearchField.textboxKeyTyped(typedChar, keyCode)) refreshIconPicker();
            return;
        }
        if (modalMode == 1) {
            if (keyCode == Keyboard.KEY_ESCAPE) { modalMode = 0; return; }
            if (labelField != null && labelField.isFocused()) labelField.textboxKeyTyped(typedChar, keyCode);
            else if (cmdField != null && cmdField.isFocused()) cmdField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) { config.save(); this.mc.displayGuiScreen(parentScreen); return; }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (labelField != null) labelField.updateCursorCounter();
        if (cmdField != null) cmdField.updateCursorCounter();
        if (iconSearchField != null) iconSearchField.updateCursorCounter();
    }

    @Override
    public void onGuiClosed() { Keyboard.enableRepeatEvents(false); config.save(); }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    private void createAndEditButton(int relX, int relY) {
        config.invButtons.add(new McQueenConfig.InvButton("Quick Cmd", "/warp hub", "skull:hub", relX, relY, true));
        selectedIndex = config.invButtons.size() - 1;
        config.save();
        modalMode = 1;
        initGui();
    }

    private boolean isAnchorOccupied(int rx, int ry) {
        for (int i = 0; i < config.invButtons.size(); i++) {
            McQueenConfig.InvButton b = config.invButtons.get(i);
            if (Math.abs(b.relX - rx) <= 8 && Math.abs(b.relY - ry) <= 8) return true;
        }
        return false;
    }

    private void showStatus(String msg) { statusBanner = msg; statusExpireMs = System.currentTimeMillis() + 3000L; }
    private boolean hasValidSelection() { return selectedIndex >= 0 && selectedIndex < config.invButtons.size(); }

    private void drawFlatBtn(int x, int y, int w, int h, String txt, int bg, int mx, int my) {
        boolean hov = (modalMode == 0 || y > 18) && InventoryOverlay.inRect(mx, my, x, y, w, h);
        InventoryOverlay.drawBorderedRect(x, y, x + w, y + h, hov ? (bg + 0x00101014) : bg, hov ? 0xFF55CCFF : 0xFF3E3E4C);
        this.drawCenteredString(this.fontRendererObj, txt, x + w / 2, y + (h - 8) / 2, 0xFFFFFF);
    }

    private void renderItem(ItemStack stack, int x, int y) {
        if (stack == null) return;
        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.enableGUIStandardItemLighting();
        this.itemRender.renderItemAndEffectIntoGUI(stack, x, y);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.disableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private static int snapCoord(int val, int invSpan) {
        if (val < -8) return -24 + Math.round((val + 24) / 23.0F) * 23;
        if (val > invSpan - 8) return (invSpan + 4) + Math.round((val - (invSpan + 4)) / 23.0F) * 23;
        return 2 + Math.round((val - 2) / 23.0F) * 23;
    }

    private static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }
}
