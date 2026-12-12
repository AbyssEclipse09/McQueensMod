package com.mcqueen.mod;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;

import java.io.IOException;

public class InvButtonEditorGui extends GuiScreen {

    private static final int BTN_SIZE = 20;
    private static final int INV_W = 176;
    private static final int INV_H = 166;

    private static final String[] PRESET_ICONS = {
            "minecraft:nether_star",
            "minecraft:prismarine_shard",
            "minecraft:ender_chest",
            "minecraft:gold_ingot",
            "minecraft:emerald",
            "minecraft:diamond_chestplate",
            "minecraft:bone",
            "minecraft:compass",
            "minecraft:barrier",
            "minecraft:diamond_pickaxe",
            "minecraft:diamond_sword",
            "minecraft:ender_pearl",
            "minecraft:chest",
            "minecraft:blaze_powder",
            "minecraft:book"
    };

    private final GuiScreen parentScreen;
    private final McQueenConfig config;

    private int invLeft;
    private int invTop;

    private int selectedIndex = -1;
    private boolean dragging = false;
    private int dragOffsetX = 0;
    private int dragOffsetY = 0;

    // Inline Edit Modal State
    private boolean editingModal = false;
    private GuiTextField labelField;
    private GuiTextField cmdField;
    private GuiTextField iconField;

    public InvButtonEditorGui(GuiScreen parentScreen, McQueenConfig config) {
        this.parentScreen = parentScreen;
        this.config = config;
        if (!config.invButtons.isEmpty()) {
            selectedIndex = 0;
        }
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();

        invLeft = (this.width - INV_W) / 2;
        invTop = Math.max(30, (this.height - INV_H) / 2 + 6);

        if (editingModal && hasValidSelection()) {
            McQueenConfig.InvButton btn = config.invButtons.get(selectedIndex);
            int mx = (this.width - 230) / 2;
            int my = (this.height - 166) / 2;

            labelField = new GuiTextField(801, this.fontRendererObj, mx + 12, my + 28, 206, 16);
            labelField.setMaxStringLength(28);
            labelField.setText(btn.label);

            cmdField = new GuiTextField(802, this.fontRendererObj, mx + 12, my + 60, 206, 16);
            cmdField.setMaxStringLength(64);
            cmdField.setText(btn.command);

            iconField = new GuiTextField(803, this.fontRendererObj, mx + 12, my + 92, 148, 16);
            iconField.setMaxStringLength(48);
            iconField.setText(btn.iconItem);

            this.buttonList.add(new GuiButton(20, mx + 164, my + 90, 54, 20, "Cycle"));
            this.buttonList.add(new GuiButton(21, mx + 12, my + 116, 100, 18,
                    "Active: " + (btn.enabled ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF")));
            this.buttonList.add(new GuiButton(22, mx + 118, my + 116, 100, 18, EnumChatFormatting.RED + "Delete"));
            this.buttonList.add(new GuiButton(23, mx + 12, my + 140, 100, 18, EnumChatFormatting.GREEN + "Save"));
            this.buttonList.add(new GuiButton(24, mx + 118, my + 140, 100, 18, "Cancel"));
            return;
        }

        labelField = null;
        cmdField = null;
        iconField = null;

        // Top compact toolbar (clear of inventory drag zone)
        int barW = 366;
        int startX = Math.max(4, (this.width - barW) / 2);
        int y = 5;
        this.buttonList.add(new GuiButton(1, startX, y, 52, 18, EnumChatFormatting.GREEN + "+ Add"));
        this.buttonList.add(new GuiButton(2, startX + 55, y, 72, 18, EnumChatFormatting.AQUA + "Edit Item"));
        this.buttonList.add(new GuiButton(3, startX + 130, y, 68, 18, "Snap: " + (config.invButtonGridSnap ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF")));
        this.buttonList.add(new GuiButton(4, startX + 201, y, 64, 18, config.getInvButtonStyleName()));
        this.buttonList.add(new GuiButton(5, startX + 268, y, 48, 18, EnumChatFormatting.YELLOW + "Reset"));
        this.buttonList.add(new GuiButton(6, startX + 319, y, 46, 18, "Done"));
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        int id = button.id;

        if (editingModal && hasValidSelection()) {
            McQueenConfig.InvButton btn = config.invButtons.get(selectedIndex);
            if (id == 20) { // Cycle preset icon
                btn.iconItem = nextPresetIcon(iconField.getText());
                iconField.setText(btn.iconItem);
            } else if (id == 21) { // Toggle active
                btn.enabled = !btn.enabled;
                config.save();
                initGui();
            } else if (id == 22) { // Delete
                config.invButtons.remove(selectedIndex);
                selectedIndex = config.invButtons.isEmpty() ? -1 : Math.min(selectedIndex, config.invButtons.size() - 1);
                editingModal = false;
                config.save();
                initGui();
            } else if (id == 23) { // Save
                String lbl = labelField.getText().trim();
                String cmd = cmdField.getText().trim();
                String ico = iconField.getText().trim();
                if (!lbl.isEmpty()) btn.label = lbl;
                if (!cmd.isEmpty()) btn.command = cmd;
                if (!ico.isEmpty()) btn.iconItem = ico;
                editingModal = false;
                config.save();
                initGui();
            } else if (id == 24) { // Cancel
                editingModal = false;
                initGui();
            }
            return;
        }

        if (id == 1) { // + Add new button on top edge
            int offsetX = 2 + (config.invButtons.size() % 7) * 23;
            config.invButtons.add(new McQueenConfig.InvButton("New Button", "/warp hub", "minecraft:nether_star", offsetX, -24, true));
            selectedIndex = config.invButtons.size() - 1;
            config.save();
            editingModal = true;
            initGui();
        } else if (id == 2) { // Edit selected button
            if (hasValidSelection()) {
                editingModal = true;
                initGui();
            }
        } else if (id == 3) { // Grid Snap
            config.invButtonGridSnap = !config.invButtonGridSnap;
            config.save();
            initGui();
        } else if (id == 4) { // Style
            config.cycleInvButtonStyle();
            initGui();
        } else if (id == 5) { // Reset default layout
            config.resetDefaultInvButtons();
            config.save();
            selectedIndex = config.invButtons.isEmpty() ? -1 : 0;
            initGui();
        } else if (id == 6) { // Done
            config.save();
            this.mc.displayGuiScreen(parentScreen);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, this.width, this.height, 0xAA080B12);

        // Draw mock inventory window in the center so player sees exact relative positions
        InventoryOverlay.drawBorderedRect(invLeft, invTop, invLeft + INV_W, invTop + INV_H, 0xCC1E2434, 0xFF4A5C7D);
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "Inventory Preview (176x166)", invLeft + INV_W / 2, invTop + 62, 0xAAAAAA);
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.DARK_GRAY + "Drag any button around edges", invLeft + INV_W / 2, invTop + 76, 0x888888);
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.DARK_GRAY + "Right-click or tap 'Edit Item'", invLeft + INV_W / 2, invTop + 88, 0x888888);

        // Draw all configurable quick buttons
        for (int i = 0; i < config.invButtons.size(); i++) {
            McQueenConfig.InvButton btn = config.invButtons.get(i);
            int bx = invLeft + btn.relX;
            int by = invTop + btn.relY;
            boolean isSel = (i == selectedIndex);
            boolean hov = !editingModal && InventoryOverlay.inRect(mouseX, mouseY, bx, by, BTN_SIZE, BTN_SIZE);

            InventoryOverlay.drawStyledButtonBox(bx, by, BTN_SIZE, BTN_SIZE, config.invButtonStyle, hov || isSel);
            if (isSel) {
                InventoryOverlay.drawBorderedRect(bx - 1, by - 1, bx + BTN_SIZE + 1, by + BTN_SIZE + 1, 0x00000000, 0xFF33FF99);
            }

            ItemStack icon = RecipeDatabase.resolveItemStack(btn.iconItem, 0);
            RenderHelper.enableGUIStandardItemLighting();
            this.itemRender.renderItemAndEffectIntoGUI(icon, bx + 2, by + 2);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableLighting();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

            if (!btn.enabled) {
                drawRect(bx + 1, by + 1, bx + BTN_SIZE - 1, by + BTN_SIZE - 1, 0x99440000);
            }
        }

        // Bottom info strip showing selected button details
        if (!editingModal) {
            String status = hasValidSelection()
                    ? (EnumChatFormatting.AQUA + config.invButtons.get(selectedIndex).label
                    + EnumChatFormatting.GRAY + " (" + config.invButtons.get(selectedIndex).command + ")  "
                    + EnumChatFormatting.YELLOW + "Offset: " + config.invButtons.get(selectedIndex).relX + ", " + config.invButtons.get(selectedIndex).relY)
                    : (EnumChatFormatting.GRAY + "Tap a button to select & drag, or tap '+ Add'");
            this.drawCenteredString(this.fontRendererObj, status, this.width / 2, this.height - 13, 0xFFFFFF);
        }

        // Inline Edit Modal Dialog
        if (editingModal && hasValidSelection()) {
            drawRect(0, 0, this.width, this.height, 0x99000000);
            int mx = (this.width - 230) / 2;
            int my = (this.height - 166) / 2;
            InventoryOverlay.drawBorderedRect(mx, my, mx + 230, my + 166, 0xF5121722, 0xFF3E8FD6);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.AQUA + "Edit Quick Button", mx + 115, my + 6, 0xFFFFFF);

            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Label:", mx + 12, my + 18, 0xCCCCCC);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Command (e.g. /warp cn, /mq c):", mx + 12, my + 50, 0xCCCCCC);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Icon Item ID:", mx + 12, my + 82, 0xCCCCCC);

            if (labelField != null) labelField.drawTextBox();
            if (cmdField != null) cmdField.drawTextBox();
            if (iconField != null) iconField.drawTextBox();
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);

        if (editingModal) {
            if (labelField != null) labelField.mouseClicked(mouseX, mouseY, mouseButton);
            if (cmdField != null) cmdField.mouseClicked(mouseX, mouseY, mouseButton);
            if (iconField != null) iconField.mouseClicked(mouseX, mouseY, mouseButton);
            return;
        }

        // Check click on any quick button
        for (int i = config.invButtons.size() - 1; i >= 0; i--) {
            McQueenConfig.InvButton btn = config.invButtons.get(i);
            int bx = invLeft + btn.relX;
            int by = invTop + btn.relY;
            if (InventoryOverlay.inRect(mouseX, mouseY, bx, by, BTN_SIZE, BTN_SIZE)) {
                selectedIndex = i;
                if (mouseButton == 1) { // Right-click opens edit modal directly
                    editingModal = true;
                    initGui();
                } else if (mouseButton == 0) {
                    dragging = true;
                    dragOffsetX = mouseX - bx;
                    dragOffsetY = mouseY - by;
                }
                return;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (!editingModal && dragging && hasValidSelection()) {
            McQueenConfig.InvButton btn = config.invButtons.get(selectedIndex);
            int rawRelX = (mouseX - dragOffsetX) - invLeft;
            int rawRelY = (mouseY - dragOffsetY) - invTop;

            if (config.invButtonGridSnap) {
                rawRelX = snapCoord(rawRelX, INV_W);
                rawRelY = snapCoord(rawRelY, INV_H);
            }

            // Keep button inside screen bounds
            int minRelX = -invLeft + 2;
            int maxRelX = (this.width - BTN_SIZE - 2) - invLeft;
            int minRelY = 26 - invTop;
            int maxRelY = (this.height - BTN_SIZE - 16) - invTop;

            btn.relX = clamp(rawRelX, minRelX, maxRelX);
            btn.relY = clamp(rawRelY, minRelY, maxRelY);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        if (dragging) {
            dragging = false;
            config.save();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (editingModal) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                editingModal = false;
                initGui();
                return;
            }
            if (labelField != null && labelField.isFocused()) labelField.textboxKeyTyped(typedChar, keyCode);
            else if (cmdField != null && cmdField.isFocused()) cmdField.textboxKeyTyped(typedChar, keyCode);
            else if (iconField != null && iconField.isFocused()) iconField.textboxKeyTyped(typedChar, keyCode);
            return;
        }

        if (keyCode == Keyboard.KEY_ESCAPE) {
            config.save();
            this.mc.displayGuiScreen(parentScreen);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (labelField != null) labelField.updateCursorCounter();
        if (cmdField != null) cmdField.updateCursorCounter();
        if (iconField != null) iconField.updateCursorCounter();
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

    private boolean hasValidSelection() {
        return selectedIndex >= 0 && selectedIndex < config.invButtons.size();
    }

    private static int snapCoord(int val, int invSpan) {
        if (val < -8) {
            return -24 + Math.round((val + 24) / 23.0F) * 23;
        }
        if (val > invSpan - 8) {
            return (invSpan + 4) + Math.round((val - (invSpan + 4)) / 23.0F) * 23;
        }
        return 2 + Math.round((val - 2) / 23.0F) * 23;
    }

    private static String nextPresetIcon(String current) {
        for (int i = 0; i < PRESET_ICONS.length; i++) {
            if (PRESET_ICONS[i].equalsIgnoreCase(current)) {
                return PRESET_ICONS[(i + 1) % PRESET_ICONS.length];
            }
        }
        return PRESET_ICONS[0];
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}