package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiChest;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

public class InventoryOverlay {

    private static final int BTN_SIZE = 20;
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_GAP = 2;

    private static Field fGuiLeft;
    private static Field fGuiTop;
    private static Field fXSize;
    private static Field fYSize;
    private static boolean fieldsInitialized = false;

    private final McQueenConfig config;
    private final RecipeDatabase recipeDb;

    private GuiTextField searchField;
    private String lastQuery = "";
    private List<RecipeDatabase.RecipeEntry> cachedResults = new ArrayList<RecipeDatabase.RecipeEntry>();
    private int recipePage = 0;
    private long lastCmdMs = 0L;

    // Cached recipe panel layout bounds for current frame
    private boolean panelVisibleThisFrame = false;
    private int panelX, panelY, panelW, panelH;
    private int tabX, tabY, tabW, tabH;
    private int gridStartX, gridStartY, gridCols, gridRows;
    private int prevBtnX, prevBtnY, nextBtnX, nextBtnY;
    private int clearBtnX, clearBtnY;

    public InventoryOverlay(McQueenConfig config, RecipeDatabase recipeDb) {
        this.config = config;
        this.recipeDb = recipeDb;
        refreshSearchResults("");
    }

    private void refreshSearchResults(String query) {
        lastQuery = query == null ? "" : query;
        cachedResults = recipeDb.search(lastQuery);
        recipePage = 0;
    }

    private boolean supportsQuickButtons(GuiContainer gui) {
        if (!config.enabled || !config.invButtonsEnabled) return false;
        if (gui instanceof GuiInventory) return true;
        return config.invButtonsInChests && (gui instanceof GuiChest);
    }

    private boolean supportsRecipePanel(GuiContainer gui) {
        if (!config.enabled || !config.recipePanelEnabled) return false;
        if (gui instanceof GuiInventory) return true;
        return config.recipePanelInChests && (gui instanceof GuiChest);
    }

    @SubscribeEvent
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof GuiContainer)) {
            if (searchField != null) {
                searchField.setFocused(false);
            }
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (searchField == null && mc.fontRendererObj != null) {
            searchField = new GuiTextField(7701, mc.fontRendererObj, 0, 0, 80, 14);
            searchField.setMaxStringLength(32);
            searchField.setText(lastQuery);
        }
        if (searchField != null) {
            searchField.setFocused(false);
        }
        cachedResults = recipeDb.search(lastQuery);
    }

    @SubscribeEvent
    public void onDrawScreenPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.gui instanceof GuiContainer)) return;
        GuiContainer gui = (GuiContainer) event.gui;
        boolean showBtns = supportsQuickButtons(gui);
        boolean showRecipes = supportsRecipePanel(gui);
        if (!showBtns && !showRecipes) return;

        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer fr = mc.fontRendererObj;
        if (fr == null) return;

        int[] bounds = getContainerBounds(gui);
        int guiLeft = bounds[0];
        int guiTop = bounds[1];
        int xSize = bounds[2];

        List<String> hoverTooltip = null;

        // 1. Movable NEU-Style Inventory Quick Buttons
        if (showBtns) {
            for (int i = 0; i < config.invButtons.size(); i++) {
                McQueenConfig.InvButton btn = config.invButtons.get(i);
                if (!btn.enabled) continue;

                int bx = guiLeft + btn.relX;
                int by = guiTop + btn.relY;
                boolean hovered = inRect(event.mouseX, event.mouseY, bx, by, BTN_SIZE, BTN_SIZE);

                drawStyledButtonBox(bx, by, BTN_SIZE, BTN_SIZE, config.invButtonStyle, hovered);
                ItemStack icon = RecipeDatabase.resolveItemStack(btn.iconItem, 0);
                renderItemIcon(mc, icon, bx + 2, by + 2);

                if (hovered) {
                    hoverTooltip = new ArrayList<String>();
                    hoverTooltip.add(EnumChatFormatting.AQUA + btn.label);
                    hoverTooltip.add(EnumChatFormatting.GRAY + btn.command);
                }
            }
        }

        // 2. Right-Side NEU Recipe Search Panel
        panelVisibleThisFrame = false;
        if (showRecipes) {
            List<String> recipeTip = drawRecipePanel(mc, fr, gui, guiLeft + xSize, event.mouseX, event.mouseY);
            if (recipeTip != null) {
                hoverTooltip = recipeTip;
            }
        }

        // 3. Hover Tooltip drawn cleanly on top
        if (hoverTooltip != null && !hoverTooltip.isEmpty()) {
            drawFloatingTooltip(fr, hoverTooltip, event.mouseX, event.mouseY, gui.width, gui.height);
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private List<String> drawRecipePanel(Minecraft mc, FontRenderer fr, GuiContainer gui, int invRight, int mouseX, int mouseY) {
        panelVisibleThisFrame = true;

        // Collapsed state -> small 1-tap toggle tab on right edge
        if (config.recipePanelCollapsed) {
            tabW = 14;
            tabH = 44;
            tabX = gui.width - tabW - 2;
            tabY = Math.max(8, (gui.height - tabH) / 2);
            boolean hov = inRect(mouseX, mouseY, tabX, tabY, tabW, tabH);
            drawBorderedRect(tabX, tabY, tabX + tabW, tabY + tabH, hov ? 0xEE1F2B42 : 0xDD111520, 0xFF3A82C4);
            fr.drawStringWithShadow(EnumChatFormatting.AQUA + "<", tabX + 4, tabY + 18, 0xFFFFFF);
            if (hov) {
                List<String> tip = new ArrayList<String>();
                tip.add(EnumChatFormatting.AQUA + "Open Recipe Panel");
                return tip;
            }
            return null;
        }

        // Compute responsive panel width so it never overlaps the inventory
        int availRight = gui.width - invRight - 10;
        int cols = config.recipePanelCols;
        while (cols > 3 && (cols * (SLOT_SIZE + SLOT_GAP) + 14) > availRight) {
            cols--;
        }
        if (availRight < 66) {
            // Very narrow screen fallback -> show collapsed tab
            tabW = 14;
            tabH = 44;
            tabX = gui.width - tabW - 2;
            tabY = Math.max(8, (gui.height - tabH) / 2);
            drawBorderedRect(tabX, tabY, tabX + tabW, tabY + tabH, 0xDD111520, 0xFF3A82C4);
            fr.drawStringWithShadow(EnumChatFormatting.AQUA + "<", tabX + 4, tabY + 18, 0xFFFFFF);
            return null;
        }

        gridCols = cols;
        panelW = cols * (SLOT_SIZE + SLOT_GAP) + 12;
        panelX = gui.width - panelW - 4;
        panelY = 8;
        panelH = Math.max(120, gui.height - 16);

        // Collapse tab attached to left edge of panel
        tabW = 12;
        tabH = 30;
        tabX = panelX - tabW;
        tabY = panelY + 20;
        boolean hovTab = inRect(mouseX, mouseY, tabX, tabY, tabW, tabH);
        drawBorderedRect(tabX, tabY, tabX + tabW, tabY + tabH, hovTab ? 0xEE1F2B42 : 0xDD111520, 0xFF34415A);
        fr.drawStringWithShadow(EnumChatFormatting.AQUA + ">", tabX + 3, tabY + 11, 0xFFFFFF);

        // Main Panel Background
        drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xE610141F, 0xFF34415A);
        Gui.drawRect(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 16, 0xFF171E2E);
        Gui.drawRect(panelX + 1, panelY + 16, panelX + panelW - 1, panelY + 17, 0xFF2B88C6);
        fr.drawStringWithShadow(EnumChatFormatting.AQUA + "Recipes " + EnumChatFormatting.GRAY + "(" + cachedResults.size() + ")", panelX + 5, panelY + 5, 0xFFFFFF);

        // Search Field + Clear [x]
        if (searchField == null) {
            searchField = new GuiTextField(7701, fr, panelX + 5, panelY + 21, panelW - 24, 14);
            searchField.setMaxStringLength(32);
            searchField.setText(lastQuery);
        }
        searchField.xPosition = panelX + 5;
        searchField.yPosition = panelY + 21;
        searchField.width = panelW - 24;
        searchField.height = 14;
        searchField.drawTextBox();

        if (!searchField.isFocused() && searchField.getText().isEmpty()) {
            fr.drawStringWithShadow(EnumChatFormatting.DARK_GRAY + "Search item...", searchField.xPosition + 4, searchField.yPosition + 3, 0x666666);
        }

        clearBtnX = panelX + panelW - 17;
        clearBtnY = panelY + 21;
        boolean hovClear = inRect(mouseX, mouseY, clearBtnX, clearBtnY, 13, 14);
        drawBorderedRect(clearBtnX, clearBtnY, clearBtnX + 13, clearBtnY + 14, hovClear ? 0xFF7A2828 : 0xFF1D2436, 0xFF3B4863);
        fr.drawStringWithShadow(EnumChatFormatting.GRAY + "x", clearBtnX + 4, clearBtnY + 3, 0xCCCCCC);

        // Item Grid Area
        gridStartX = panelX + 6;
        gridStartY = panelY + 40;
        int footerY = panelY + panelH - 18;
        int gridAvailH = Math.max(SLOT_SIZE, footerY - gridStartY - 4);
        gridRows = Math.max(1, gridAvailH / (SLOT_SIZE + SLOT_GAP));

        int perPage = gridCols * gridRows;
        int totalPages = Math.max(1, (cachedResults.size() + perPage - 1) / perPage);
        if (recipePage >= totalPages) recipePage = totalPages - 1;
        if (recipePage < 0) recipePage = 0;

        List<String> hoveredItemTip = null;
        int startIdx = recipePage * perPage;
        int endIdx = Math.min(cachedResults.size(), startIdx + perPage);

        for (int i = startIdx; i < endIdx; i++) {
            int local = i - startIdx;
            int col = local % gridCols;
            int row = local / gridCols;
            int sx = gridStartX + col * (SLOT_SIZE + SLOT_GAP);
            int sy = gridStartY + row * (SLOT_SIZE + SLOT_GAP);

            RecipeDatabase.RecipeEntry entry = cachedResults.get(i);
            boolean hov = inRect(mouseX, mouseY, sx, sy, SLOT_SIZE, SLOT_SIZE);
            drawBorderedRect(sx, sy, sx + SLOT_SIZE, sy + SLOT_SIZE, hov ? 0xFF2B3A57 : 0xFF192030, hov ? 0xFF55CCFF : 0xFF2B344A);
            renderItemIcon(mc, entry.getIconStack(), sx + 1, sy + 1);

            if (hov) {
                hoveredItemTip = new ArrayList<String>();
                hoveredItemTip.add(entry.displayName);
                String kind = entry.type == RecipeDatabase.RecipeType.FORGE
                        ? (EnumChatFormatting.GOLD + "Forge" + (entry.forgeTime.isEmpty() ? "" : " (" + entry.forgeTime + ")"))
                        : (entry.type == RecipeDatabase.RecipeType.CRAFTING ? (EnumChatFormatting.AQUA + "Crafting") : (EnumChatFormatting.YELLOW + "Info"));
                hoveredItemTip.add(EnumChatFormatting.GRAY + entry.category + " - " + kind);
                hoveredItemTip.add(EnumChatFormatting.GREEN + "Click to view recipe");
            }
        }

        // Footer Pagination (< Page 1/2 >)
        prevBtnX = panelX + 5;
        prevBtnY = footerY;
        nextBtnX = panelX + panelW - 21;
        nextBtnY = footerY;

        boolean hovPrev = inRect(mouseX, mouseY, prevBtnX, prevBtnY, 16, 13);
        boolean hovNext = inRect(mouseX, mouseY, nextBtnX, nextBtnY, 16, 13);
        drawBorderedRect(prevBtnX, prevBtnY, prevBtnX + 16, prevBtnY + 13, hovPrev ? 0xFF283A57 : 0xFF1A2233, 0xFF394763);
        drawBorderedRect(nextBtnX, nextBtnY, nextBtnX + 16, nextBtnY + 13, hovNext ? 0xFF283A57 : 0xFF1A2233, 0xFF394763);
        fr.drawStringWithShadow("<", prevBtnX + 5, prevBtnY + 3, 0xDDDDDD);
        fr.drawStringWithShadow(">", nextBtnX + 6, nextBtnY + 3, 0xDDDDDD);

        String pgText = (recipePage + 1) + "/" + totalPages;
        int pw = fr.getStringWidth(pgText);
        fr.drawStringWithShadow(EnumChatFormatting.GRAY + pgText, panelX + (panelW - pw) / 2, footerY + 3, 0xAAAAAA);

        if (hovTab && hoveredItemTip == null) {
            List<String> tip = new ArrayList<String>();
            tip.add(EnumChatFormatting.GRAY + "Hide Recipe Panel");
            return tip;
        }
        return hoveredItemTip;
    }

    @SubscribeEvent
    public void onMouseInputPre(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!(event.gui instanceof GuiContainer)) return;
        GuiContainer gui = (GuiContainer) event.gui;
        boolean showBtns = supportsQuickButtons(gui);
        boolean showRecipes = supportsRecipePanel(gui);
        if (!showBtns && !showRecipes) return;

        Minecraft mc = Minecraft.getMinecraft();
        int mouseX = Mouse.getEventX() * gui.width / Math.max(1, mc.displayWidth);
        int mouseY = gui.height - Mouse.getEventY() * gui.height / Math.max(1, mc.displayHeight) - 1;

        // Mouse Wheel Scroll inside Recipe Panel
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && showRecipes && panelVisibleThisFrame && !config.recipePanelCollapsed) {
            if (inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
                int perPage = Math.max(1, gridCols * gridRows);
                int totalPages = Math.max(1, (cachedResults.size() + perPage - 1) / perPage);
                if (wheel > 0 && recipePage > 0) recipePage--;
                else if (wheel < 0 && recipePage < totalPages - 1) recipePage++;
                event.setCanceled(true);
                return;
            }
        }

        if (!Mouse.getEventButtonState() || Mouse.getEventButton() != 0) return;

        // 1. Check Quick Buttons Click
        if (showBtns) {
            int[] bounds = getContainerBounds(gui);
            int guiLeft = bounds[0];
            int guiTop = bounds[1];

            for (int i = 0; i < config.invButtons.size(); i++) {
                McQueenConfig.InvButton btn = config.invButtons.get(i);
                if (!btn.enabled) continue;
                int bx = guiLeft + btn.relX;
                int by = guiTop + btn.relY;
                if (inRect(mouseX, mouseY, bx, by, BTN_SIZE, BTN_SIZE)) {
                    executeQuickCommand(mc, btn.command);
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // 2. Check Recipe Panel Clicks
        if (showRecipes && panelVisibleThisFrame) {
            // Collapse / Expand Tab
            if (inRect(mouseX, mouseY, tabX, tabY, tabW, tabH)) {
                config.recipePanelCollapsed = !config.recipePanelCollapsed;
                config.save();
                if (searchField != null) searchField.setFocused(false);
                event.setCanceled(true);
                return;
            }

            if (config.recipePanelCollapsed) return;

            // Search box click
            if (searchField != null) {
                boolean overSearch = inRect(mouseX, mouseY, searchField.xPosition, searchField.yPosition, searchField.width, searchField.height);
                searchField.mouseClicked(mouseX, mouseY, 0);
                if (overSearch) {
                    event.setCanceled(true);
                    return;
                }
            }

            // Clear search [x]
            if (inRect(mouseX, mouseY, clearBtnX, clearBtnY, 13, 14)) {
                if (searchField != null) searchField.setText("");
                refreshSearchResults("");
                event.setCanceled(true);
                return;
            }

            // Prev / Next Page
            int perPage = Math.max(1, gridCols * gridRows);
            int totalPages = Math.max(1, (cachedResults.size() + perPage - 1) / perPage);
            if (inRect(mouseX, mouseY, prevBtnX, prevBtnY, 16, 13)) {
                if (recipePage > 0) recipePage--;
                event.setCanceled(true);
                return;
            }
            if (inRect(mouseX, mouseY, nextBtnX, nextBtnY, 16, 13)) {
                if (recipePage < totalPages - 1) recipePage++;
                event.setCanceled(true);
                return;
            }

            // Recipe Item Slot Click
            int startIdx = recipePage * perPage;
            int endIdx = Math.min(cachedResults.size(), startIdx + perPage);
            for (int i = startIdx; i < endIdx; i++) {
                int local = i - startIdx;
                int col = local % gridCols;
                int row = local / gridCols;
                int sx = gridStartX + col * (SLOT_SIZE + SLOT_GAP);
                int sy = gridStartY + row * (SLOT_SIZE + SLOT_GAP);
                if (inRect(mouseX, mouseY, sx, sy, SLOT_SIZE, SLOT_SIZE)) {
                    RecipeDatabase.RecipeEntry entry = cachedResults.get(i);
                    mc.displayGuiScreen(new RecipePopupGui(gui, recipeDb, entry));
                    event.setCanceled(true);
                    return;
                }
            }

            // Swallow clicks inside the panel border so items aren't accidentally dropped
            if (inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onKeyboardInputPre(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (!(event.gui instanceof GuiContainer)) return;
        GuiContainer gui = (GuiContainer) event.gui;
        if (!supportsRecipePanel(gui) || config.recipePanelCollapsed) return;
        if (searchField == null || !searchField.isFocused()) return;

        if (!Keyboard.getEventKeyState()) return;
        int keyCode = Keyboard.getEventKey();
        char typed = Keyboard.getEventCharacter();

        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN) {
            searchField.setFocused(false);
            event.setCanceled(true);
            return;
        }

        if (searchField.textboxKeyTyped(typed, keyCode)) {
            refreshSearchResults(searchField.getText());
        }
        // Always cancel while search is focused so pressing 'E' does not close inventory
        event.setCanceled(true);
    }

    private void executeQuickCommand(Minecraft mc, String rawCmd) {
        if (mc.thePlayer == null || rawCmd == null || rawCmd.trim().isEmpty()) return;
        long now = System.currentTimeMillis();
        if (now - lastCmdMs < 300L) return; // Safe 0.3s click guard
        lastCmdMs = now;

        String cmd = rawCmd.trim();
        mc.thePlayer.playSound("gui.button.press", 0.5F, 1.0F);

        if (cmd.startsWith("/")) {
            int handled = ClientCommandHandler.instance.executeCommand(mc.thePlayer, cmd);
            if (handled != 0) {
                return;
            }
        }
        mc.thePlayer.sendChatMessage(cmd);
    }

    private static void renderItemIcon(Minecraft mc, ItemStack stack, int x, int y) {
        if (stack == null) return;
        RenderItem ri = mc.getRenderItem();
        if (ri == null) return;
        GlStateManager.pushMatrix();
        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.enableDepth();
        ri.zLevel = 120.0F;
        ri.renderItemAndEffectIntoGUI(stack, x, y);
        ri.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    public static void drawStyledButtonBox(int x, int y, int w, int h, int style, boolean hovered) {
        if (style == 1) { // Glass
            int bg = hovered ? 0xBB2C3F5E : 0x77121826;
            int border = hovered ? 0xFF66D9FF : 0xAA4A5D80;
            drawBorderedRect(x, y, x + w, y + h, bg, border);
        } else if (style == 2) { // Gold Rim
            int bg = hovered ? 0xEE2B2418 : 0xDD171410;
            int border = hovered ? 0xFFFFD84D : 0xFFB88A28;
            drawBorderedRect(x, y, x + w, y + h, bg, border);
        } else { // NEU Dark
            int bg = hovered ? 0xEE243047 : 0xDD141926;
            int border = hovered ? 0xFF55CCFF : 0xFF33405A;
            drawBorderedRect(x, y, x + w, y + h, bg, border);
        }
    }

    private static void drawFloatingTooltip(FontRenderer fr, List<String> lines, int mouseX, int mouseY, int screenW, int screenH) {
        int maxW = 0;
        for (String s : lines) {
            int w = fr.getStringWidth(s);
            if (w > maxW) maxW = w;
        }
        int boxW = maxW + 10;
        int boxH = lines.size() * 10 + 6;
        int x = mouseX + 10;
        int y = mouseY - 12;
        if (x + boxW > screenW - 4) x = mouseX - boxW - 6;
        if (x < 4) x = 4;
        if (y + boxH > screenH - 4) y = screenH - boxH - 4;
        if (y < 4) y = 4;

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 300.0F);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();

        drawBorderedRect(x, y, x + boxW, y + boxH, 0xF010131C, 0xFF3B8AC4);
        for (int i = 0; i < lines.size(); i++) {
            fr.drawStringWithShadow(lines.get(i), x + 5, y + 4 + i * 10, 0xFFFFFF);
        }

        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private static int[] getContainerBounds(GuiContainer gui) {
        initReflection();
        try {
            if (fGuiLeft != null && fGuiTop != null && fXSize != null && fYSize != null) {
                return new int[]{
                        fGuiLeft.getInt(gui),
                        fGuiTop.getInt(gui),
                        fXSize.getInt(gui),
                        fYSize.getInt(gui)
                };
            }
        } catch (Exception ignored) {
        }
        int xSize = 176;
        int ySize = 166;
        return new int[]{(gui.width - xSize) / 2, (gui.height - ySize) / 2, xSize, ySize};
    }

    private static void initReflection() {
        if (fieldsInitialized) return;
        fieldsInitialized = true;
        fGuiLeft = findField("guiLeft", "field_147003_i");
        fGuiTop = findField("guiTop", "field_147009_r");
        fXSize = findField("xSize", "field_146999_f");
        fYSize = findField("ySize", "field_147000_g");
    }

    private static Field findField(String mcp, String srg) {
        String[] names = {srg, mcp};
        for (String name : names) {
            try {
                Field f = GuiContainer.class.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    public static boolean inRect(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public static void drawBorderedRect(int x1, int y1, int x2, int y2, int bg, int border) {
        Gui.drawRect(x1, y1, x2, y2, bg);
        Gui.drawRect(x1, y1, x2, y1 + 1, border);
        Gui.drawRect(x1, y2 - 1, x2, y2, border);
        Gui.drawRect(x1, y1, x1 + 1, y2, border);
        Gui.drawRect(x2 - 1, y1, x2, y2, border);
    }
}