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
import net.minecraft.inventory.Slot;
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
import java.util.Locale;

public class InventoryOverlay {

    private static final int BTN_SIZE = 20;
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_GAP = 1;

    private static Field fGuiLeft;
    private static Field fGuiTop;
    private static Field fXSize;
    private static Field fYSize;
    private static boolean fieldsInitialized = false;

    private static boolean searchCurrentlyFocused = false;

    private final McQueenConfig config;
    private final RecipeDatabase recipeDb;

    private GuiTextField searchField;
    private String lastQuery = "";
    private int rarityFilterIdx = 0;
    private int typeFilterIdx = 0;
    private List<RecipeDatabase.RecipeEntry> cachedResults = new ArrayList<RecipeDatabase.RecipeEntry>();
    private int recipePage = 0;
    private long lastCmdMs = 0L;

    // NEU Double-Click Search Highlight Mode
    private boolean searchHighlightActive = false;
    private long lastSearchClickMs = 0L;

    // Hovered item in recipe grid (for R / U / F hotkeys)
    private RecipeDatabase.RecipeEntry hoveredGridEntry = null;

    // Cached layout bounds
    private boolean panelVisibleThisFrame = false;
    private boolean toolbarVisibleThisFrame = false;
    private int panelX, panelY, panelW, panelH;
    private int gridStartX, gridStartY, gridCols, gridRows;
    private int prevBtnX, prevBtnY, nextBtnX, nextBtnY;
    private int rarityBtnX, rarityBtnY, rarityBtnW;
    private int typeBtnX, typeBtnY, typeBtnW;

    // Bottom toolbar bounds
    private int clearBtnX, clearBtnY;
    private int hlBtnX, hlBtnY;
    private int togglePanelBtnX, togglePanelBtnY;

    public InventoryOverlay(McQueenConfig config, RecipeDatabase recipeDb) {
        this.config = config;
        this.recipeDb = recipeDb;
        refreshSearchResults();
    }

    public static boolean isSearchFocused() {
        return searchCurrentlyFocused;
    }

    private void refreshSearchResults() {
        String rarity = RecipeDatabase.RARITY_FILTERS[rarityFilterIdx];
        String type = RecipeDatabase.TYPE_FILTERS[typeFilterIdx];
        cachedResults = recipeDb.search(lastQuery, rarity, type, config.favoriteItems);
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

    private boolean supportsBottomToolbar(GuiContainer gui) {
        if (!config.enabled || !config.toolbarEnabled) return false;
        return (gui instanceof GuiInventory) || (gui instanceof GuiChest);
    }

    @SubscribeEvent
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof GuiContainer)) {
            searchCurrentlyFocused = false;
            hoveredGridEntry = null;
            if (searchField != null) searchField.setFocused(false);
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (searchField == null && mc.fontRendererObj != null) {
            searchField = new GuiTextField(7701, mc.fontRendererObj, 0, 0, 120, 16);
            searchField.setMaxStringLength(36);
            searchField.setText(lastQuery);
        }
        if (searchField != null) {
            searchField.setFocused(false);
        }
        searchCurrentlyFocused = false;
        refreshSearchResults();
    }

    @SubscribeEvent
    public void onDrawScreenPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!(event.gui instanceof GuiContainer)) return;
        GuiContainer gui = (GuiContainer) event.gui;
        boolean showBtns = supportsQuickButtons(gui);
        boolean showRecipes = supportsRecipePanel(gui);
        boolean showToolbar = supportsBottomToolbar(gui);
        if (!showBtns && !showRecipes && !showToolbar) return;

        Minecraft mc = Minecraft.getMinecraft();
        FontRenderer fr = mc.fontRendererObj;
        if (fr == null) return;

        int[] bounds = getContainerBounds(gui);
        int guiLeft = bounds[0];
        int guiTop = bounds[1];
        int xSize = bounds[2];
        int ySize = bounds[3];

        List<String> hoverTooltip = null;
        hoveredGridEntry = null;

        // 1. NEU Double-Click Search Highlighting across Inventory / Chest slots
        if (config.searchHighlightEnabled && searchHighlightActive && !lastQuery.trim().isEmpty()) {
            drawSlotSearchHighlight(gui, guiLeft, guiTop);
        }

        // 2. Movable NEU-Style Inventory Quick Buttons
        if (showBtns) {
            for (int i = 0; i < config.invButtons.size(); i++) {
                McQueenConfig.InvButton btn = config.invButtons.get(i);
                if (!btn.enabled) continue;

                int bx = guiLeft + btn.relX;
                int by = guiTop + btn.relY;
                boolean hovered = inRect(event.mouseX, event.mouseY, bx, by, BTN_SIZE, BTN_SIZE);

                drawStyledButtonBox(bx, by, BTN_SIZE, BTN_SIZE, config.invButtonStyle, hovered);
                ItemStack icon = IconLibrary.resolveIcon(btn.iconItem, recipeDb);
                renderItemIcon(mc, icon, bx + 2, by + 2);

                if (hovered) {
                    hoverTooltip = new ArrayList<String>();
                    hoverTooltip.add(EnumChatFormatting.AQUA + btn.label);
                    hoverTooltip.add(EnumChatFormatting.GRAY + btn.command);
                }
            }
        }

        // 3. NEU Bottom-Center Search Toolbar (with 1-Tap Panel Show/Hide button right beside it!)
        toolbarVisibleThisFrame = false;
        if (showToolbar) {
            List<String> tbTip = drawBottomToolbar(fr, gui, guiTop + ySize, showRecipes, event.mouseX, event.mouseY);
            if (tbTip != null) hoverTooltip = tbTip;
        }

        // 4. Right-Side Full SkyBlock Item Browser (Positioned below top-right FPS button!)
        panelVisibleThisFrame = false;
        if (showRecipes && !config.recipePanelCollapsed) {
            List<String> recipeTip = drawRecipePanel(mc, fr, gui, guiLeft + xSize, event.mouseX, event.mouseY);
            if (recipeTip != null) hoverTooltip = recipeTip;
        } else if (showRecipes && config.recipePanelCollapsed && !showToolbar) {
            // Fallback tiny edge tab if bottom toolbar is disabled
            togglePanelBtnX = gui.width - 15;
            togglePanelBtnY = Math.max(26, gui.height / 2 - 20);
            boolean hov = inRect(event.mouseX, event.mouseY, togglePanelBtnX, togglePanelBtnY, 13, 36);
            drawBorderedRect(togglePanelBtnX, togglePanelBtnY, togglePanelBtnX + 13, togglePanelBtnY + 36, hov ? 0xEE2B2B36 : 0xDD191920, 0xFF424250);
            fr.drawStringWithShadow(EnumChatFormatting.AQUA + "<", togglePanelBtnX + 4, togglePanelBtnY + 14, 0xFFFFFF);
        }

        // 5. Tooltip on top
        if (hoverTooltip != null && !hoverTooltip.isEmpty()) {
            drawFloatingTooltip(fr, hoverTooltip, event.mouseX, event.mouseY, gui.width, gui.height);
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void drawSlotSearchHighlight(GuiContainer gui, int guiLeft, int guiTop) {
        if (gui.inventorySlots == null) return;
        String q = lastQuery.trim().toLowerCase(Locale.US);
        List<Slot> slots = gui.inventorySlots.inventorySlots;

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 240.0F);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();

        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            int sx = guiLeft + s.xDisplayPosition;
            int sy = guiTop + s.yDisplayPosition;
            boolean match = false;
            if (s.getHasStack() && s.getStack() != null) {
                String clean = CrystalState.stripClean(s.getStack().getDisplayName());
                if (clean.contains(q)) match = true;
            }
            if (match) {
                drawBorderedRect(sx - 1, sy - 1, sx + 17, sy + 17, 0x22FFD84D, 0xEEFFD84D);
            } else {
                Gui.drawRect(sx, sy, sx + 16, sy + 16, 0xAA000000);
            }
        }

        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private List<String> drawBottomToolbar(FontRenderer fr, GuiContainer gui, int invBottom, boolean hasRecipePanel, int mouseX, int mouseY) {
        toolbarVisibleThisFrame = true;
        int searchW = 128;
        int totalW = 18 + 3 + searchW + 3 + 18 + (hasRecipePanel ? 21 : 0);
        int startX = (gui.width - totalW) / 2;
        int barY = Math.min(gui.height - 22, Math.max(invBottom + 10, gui.height - 46));
        int barH = 16;

        List<String> tip = null;

        // [X] Clear button
        clearBtnX = startX;
        clearBtnY = barY;
        boolean hovClear = inRect(mouseX, mouseY, clearBtnX, clearBtnY, 16, barH);
        drawBorderedRect(clearBtnX, clearBtnY, clearBtnX + 16, clearBtnY + barH, hovClear ? 0xEE5E2424 : 0xDD1A1A22, 0xFF3E3E4C);
        fr.drawStringWithShadow(EnumChatFormatting.RED + "x", clearBtnX + 5, clearBtnY + 4, 0xFFFFFF);
        if (hovClear) {
            tip = new ArrayList<String>();
            tip.add(EnumChatFormatting.GRAY + "Clear Search");
        }

        // Search Box
        int sfX = clearBtnX + 19;
        if (searchField == null) {
            searchField = new GuiTextField(7701, fr, sfX, barY, searchW, barH);
            searchField.setMaxStringLength(36);
            searchField.setText(lastQuery);
        }
        searchField.xPosition = sfX;
        searchField.yPosition = barY;
        searchField.width = searchW;
        searchField.height = barH;
        searchField.drawTextBox();

        // Yellow border when NEU Double-Click Highlight Mode is active
        if (searchHighlightActive) {
            drawBorderedRect(sfX - 1, barY - 1, sfX + searchW + 1, barY + barH + 1, 0x00000000, 0xFFFFD84D);
        }
        if (!searchField.isFocused() && searchField.getText().isEmpty()) {
            fr.drawStringWithShadow(EnumChatFormatting.DARK_GRAY + "Search... (2x click = glow)", sfX + 4, barY + 4, 0x777777);
        }

        // Highlight Mode Toggle Button (right of search bar)
        hlBtnX = sfX + searchW + 3;
        hlBtnY = barY;
        boolean hovHl = inRect(mouseX, mouseY, hlBtnX, hlBtnY, 16, barH);
        drawBorderedRect(hlBtnX, hlBtnY, hlBtnX + 16, hlBtnY + barH,
                searchHighlightActive ? 0xEE59481A : (hovHl ? 0xEE2B2B36 : 0xDD1A1A22),
                searchHighlightActive ? 0xFFFFD84D : 0xFF3E3E4C);
        fr.drawStringWithShadow((searchHighlightActive ? EnumChatFormatting.YELLOW : EnumChatFormatting.GRAY) + "S", hlBtnX + 5, hlBtnY + 4, 0xFFFFFF);
        if (hovHl) {
            tip = new ArrayList<String>();
            tip.add(EnumChatFormatting.YELLOW + "Search Highlight: " + (searchHighlightActive ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"));
            tip.add(EnumChatFormatting.GRAY + "Darkens non-matching items in inventory/chests");
        }

        // 1-Tap Show/Hide Right Recipe Panel Toggle right next to search bar!
        if (hasRecipePanel) {
            togglePanelBtnX = hlBtnX + 19;
            togglePanelBtnY = barY;
            boolean hovTog = inRect(mouseX, mouseY, togglePanelBtnX, togglePanelBtnY, 18, barH);
            boolean open = !config.recipePanelCollapsed;
            drawBorderedRect(togglePanelBtnX, togglePanelBtnY, togglePanelBtnX + 18, togglePanelBtnY + barH,
                    hovTog ? 0xEE2B3648 : (open ? 0xDD1E2634 : 0xDD1A1A22),
                    open ? 0xFF55CCFF : 0xFF3E3E4C);
            fr.drawStringWithShadow(EnumChatFormatting.AQUA + (open ? ">" : "<"), togglePanelBtnX + 6, togglePanelBtnY + 4, 0xFFFFFF);
            if (hovTog) {
                tip = new ArrayList<String>();
                tip.add(EnumChatFormatting.AQUA + (open ? "Hide Item List" : "Show Item List"));
            }
        }

        return tip;
    }

    private List<String> drawRecipePanel(Minecraft mc, FontRenderer fr, GuiContainer gui, int invRight, int mouseX, int mouseY) {
        int availRight = gui.width - invRight - 10;
        if (availRight < 84) return null;

        panelVisibleThisFrame = true;

        int cols = config.recipePanelCols;
        while (cols > 4 && (cols * (SLOT_SIZE + SLOT_GAP) + 10) > availRight) {
            cols--;
        }

        gridCols = cols;
        panelW = cols * (SLOT_SIZE + SLOT_GAP) + 8;
        panelX = gui.width - panelW - 4;
        // Start below top-right FPS counter so it NEVER overlaps!
        panelY = 24;
        panelH = Math.max(124, gui.height - 28);

        // Matte dark panel container
        drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xE615151B, 0xFF34343F);

        // Header: [<]  Page: 1/66  [>]
        int headH = 16;
        Gui.drawRect(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + headH, 0xFF1D1D24);
        Gui.drawRect(panelX + 1, panelY + headH, panelX + panelW - 1, panelY + headH + 1, 0xFF2F2F3A);

        gridStartX = panelX + 4;
        gridStartY = panelY + headH + 4;
        int footerY = panelY + panelH - 18;
        int gridAvailH = Math.max(SLOT_SIZE, footerY - gridStartY - 3);
        gridRows = Math.max(1, gridAvailH / (SLOT_SIZE + SLOT_GAP));

        int perPage = Math.max(1, gridCols * gridRows);
        int totalPages = Math.max(1, (cachedResults.size() + perPage - 1) / perPage);
        if (recipePage >= totalPages) recipePage = totalPages - 1;
        if (recipePage < 0) recipePage = 0;

        prevBtnX = panelX + 3;
        prevBtnY = panelY + 2;
        nextBtnX = panelX + panelW - 19;
        nextBtnY = panelY + 2;

        boolean hovPrev = inRect(mouseX, mouseY, prevBtnX, prevBtnY, 16, 12);
        boolean hovNext = inRect(mouseX, mouseY, nextBtnX, nextBtnY, 16, 12);
        drawBorderedRect(prevBtnX, prevBtnY, prevBtnX + 16, prevBtnY + 12, hovPrev ? 0xFF333340 : 0xFF23232C, 0xFF404050);
        drawBorderedRect(nextBtnX, nextBtnY, nextBtnX + 16, nextBtnY + 12, hovNext ? 0xFF333340 : 0xFF23232C, 0xFF404050);
        fr.drawStringWithShadow("<", prevBtnX + 5, prevBtnY + 2, 0xDDDDDD);
        fr.drawStringWithShadow(">", nextBtnX + 6, nextBtnY + 2, 0xDDDDDD);

        String pgTxt = "Page: " + (recipePage + 1) + "/" + totalPages;
        int pw = fr.getStringWidth(pgTxt);
        fr.drawStringWithShadow(EnumChatFormatting.GRAY + pgTxt, panelX + (panelW - pw) / 2, panelY + 4, 0xCCCCCC);

        // Item Grid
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
            boolean fav = config.isFavoriteItem(entry.id);

            drawBorderedRect(sx, sy, sx + SLOT_SIZE, sy + SLOT_SIZE,
                    hov ? 0xFF313444 : 0xFF1C1C23,
                    hov ? 0xFF55CCFF : (fav ? 0xFFAA8822 : 0xFF2B2B35));
            renderItemIcon(mc, entry.getIconStack(), sx + 1, sy + 1);

            // NEF/NEU Rarity Corner Dot (bottom-right)
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0F, 0.0F, 150.0F);
            Gui.drawRect(sx + SLOT_SIZE - 4, sy + SLOT_SIZE - 4, sx + SLOT_SIZE - 1, sy + SLOT_SIZE - 1, entry.rarityColor);
            if (fav) {
                Gui.drawRect(sx + 1, sy + 1, sx + 4, sy + 4, 0xFFFFD84D);
            }
            GlStateManager.popMatrix();

            if (hov) {
                hoveredGridEntry = entry;
                hoveredItemTip = new ArrayList<String>();
                hoveredItemTip.add(entry.displayName);
                hoveredItemTip.add(EnumChatFormatting.GRAY + entry.rarity + " " + entry.category);
                int usesCnt = recipeDb.getUsesFor(entry).size();
                if (!entry.recipes.isEmpty()) {
                    hoveredItemTip.add(EnumChatFormatting.AQUA + "L-Click / R: View Recipe (" + entry.recipes.size() + ")");
                }
                if (usesCnt > 0) {
                    hoveredItemTip.add(EnumChatFormatting.GREEN + "R-Click / U: View Uses (" + usesCnt + ")");
                }
                hoveredItemTip.add(EnumChatFormatting.YELLOW + "F: " + (fav ? "Unfavorite" : "Favorite"));
            }
        }

        // Bottom Filter Bar: [Any Rarity] [Any Type]
        int halfW = (panelW - 10) / 2;
        rarityBtnX = panelX + 4;
        rarityBtnY = footerY;
        rarityBtnW = halfW;
        typeBtnX = panelX + 6 + halfW;
        typeBtnY = footerY;
        typeBtnW = halfW;

        String rLabel = rarityFilterIdx == 0 ? "Any Rarity" : RecipeDatabase.RARITY_FILTERS[rarityFilterIdx];
        String tLabel = typeFilterIdx == 0 ? "Any Type" : RecipeDatabase.TYPE_FILTERS[typeFilterIdx];

        boolean hovR = inRect(mouseX, mouseY, rarityBtnX, rarityBtnY, rarityBtnW, 14);
        boolean hovT = inRect(mouseX, mouseY, typeBtnX, typeBtnY, typeBtnW, 14);
        drawBorderedRect(rarityBtnX, rarityBtnY, rarityBtnX + rarityBtnW, rarityBtnY + 14, hovR ? 0xFF323240 : 0xFF202028, 0xFF3F3F4E);
        drawBorderedRect(typeBtnX, typeBtnY, typeBtnX + typeBtnW, typeBtnY + 14, hovT ? 0xFF323240 : 0xFF202028, 0xFF3F3F4E);

        drawCenteredTrimmed(fr, rLabel, rarityBtnX + rarityBtnW / 2, rarityBtnY + 3, rarityBtnW - 4, rarityFilterIdx == 0 ? 0xBBBBBB : RecipeDatabase.getRarityColorInt(rLabel));
        drawCenteredTrimmed(fr, tLabel, typeBtnX + typeBtnW / 2, typeBtnY + 3, typeBtnW - 4, typeFilterIdx == 0 ? 0xBBBBBB : 0xFF55CCFF);

        return hoveredItemTip;
    }

    @SubscribeEvent
    public void onMouseInputPre(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!(event.gui instanceof GuiContainer)) return;
        GuiContainer gui = (GuiContainer) event.gui;
        boolean showBtns = supportsQuickButtons(gui);
        boolean showRecipes = supportsRecipePanel(gui);
        boolean showToolbar = supportsBottomToolbar(gui);
        if (!showBtns && !showRecipes && !showToolbar) return;

        Minecraft mc = Minecraft.getMinecraft();
        int mouseX = Mouse.getEventX() * gui.width / Math.max(1, mc.displayWidth);
        int mouseY = gui.height - Mouse.getEventY() * gui.height / Math.max(1, mc.displayHeight) - 1;

        // Scroll wheel inside recipe panel
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && showRecipes && panelVisibleThisFrame) {
            if (inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
                int perPage = Math.max(1, gridCols * gridRows);
                int totalPages = Math.max(1, (cachedResults.size() + perPage - 1) / perPage);
                if (wheel > 0 && recipePage > 0) recipePage--;
                else if (wheel < 0 && recipePage < totalPages - 1) recipePage++;
                event.setCanceled(true);
                return;
            }
        }

        if (!Mouse.getEventButtonState()) return;
        int button = Mouse.getEventButton();
        if (button != 0 && button != 1) return;

        // 1. Quick Buttons (Left-click)
        if (button == 0 && showBtns) {
            int[] bounds = getContainerBounds(gui);
            for (int i = 0; i < config.invButtons.size(); i++) {
                McQueenConfig.InvButton btn = config.invButtons.get(i);
                if (!btn.enabled) continue;
                int bx = bounds[0] + btn.relX;
                int by = bounds[1] + btn.relY;
                if (inRect(mouseX, mouseY, bx, by, BTN_SIZE, BTN_SIZE)) {
                    executeQuickCommand(mc, btn.command);
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // 2. Bottom Search Toolbar
        if (button == 0 && showToolbar && toolbarVisibleThisFrame) {
            if (inRect(mouseX, mouseY, clearBtnX, clearBtnY, 16, 16)) {
                if (searchField != null) searchField.setText("");
                lastQuery = "";
                refreshSearchResults();
                event.setCanceled(true);
                return;
            }
            if (inRect(mouseX, mouseY, hlBtnX, hlBtnY, 16, 16)) {
                searchHighlightActive = !searchHighlightActive;
                event.setCanceled(true);
                return;
            }
            if (showRecipes && inRect(mouseX, mouseY, togglePanelBtnX, togglePanelBtnY, 18, 16)) {
                config.recipePanelCollapsed = !config.recipePanelCollapsed;
                config.save();
                event.setCanceled(true);
                return;
            }
            if (searchField != null) {
                boolean overSearch = inRect(mouseX, mouseY, searchField.xPosition, searchField.yPosition, searchField.width, searchField.height);
                searchField.mouseClicked(mouseX, mouseY, 0);
                searchCurrentlyFocused = searchField.isFocused();
                if (overSearch) {
                    long now = System.currentTimeMillis();
                    if (now - lastSearchClickMs < 350L && config.searchHighlightEnabled) {
                        searchHighlightActive = !searchHighlightActive;
                        lastSearchClickMs = 0L;
                    } else {
                        lastSearchClickMs = now;
                    }
                    event.setCanceled(true);
                    return;
                }
            }
        } else if (button == 0 && showRecipes && config.recipePanelCollapsed && !showToolbar) {
            if (inRect(mouseX, mouseY, togglePanelBtnX, togglePanelBtnY, 13, 36)) {
                config.recipePanelCollapsed = false;
                config.save();
                event.setCanceled(true);
                return;
            }
        }

        // 3. Right-Side Recipe Panel Clicks
        if (showRecipes && panelVisibleThisFrame) {
            int perPage = Math.max(1, gridCols * gridRows);
            int totalPages = Math.max(1, (cachedResults.size() + perPage - 1) / perPage);

            if (button == 0) {
                if (inRect(mouseX, mouseY, prevBtnX, prevBtnY, 16, 12)) {
                    if (recipePage > 0) recipePage--;
                    event.setCanceled(true);
                    return;
                }
                if (inRect(mouseX, mouseY, nextBtnX, nextBtnY, 16, 12)) {
                    if (recipePage < totalPages - 1) recipePage++;
                    event.setCanceled(true);
                    return;
                }
                if (inRect(mouseX, mouseY, rarityBtnX, rarityBtnY, rarityBtnW, 14)) {
                    rarityFilterIdx = (rarityFilterIdx + 1) % RecipeDatabase.RARITY_FILTERS.length;
                    refreshSearchResults();
                    event.setCanceled(true);
                    return;
                }
                if (inRect(mouseX, mouseY, typeBtnX, typeBtnY, typeBtnW, 14)) {
                    typeFilterIdx = (typeFilterIdx + 1) % RecipeDatabase.TYPE_FILTERS.length;
                    refreshSearchResults();
                    event.setCanceled(true);
                    return;
                }
            }

            // Item Grid click (Left = Recipe, Right = Uses)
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
                    boolean openUses = (button == 1);
                    mc.displayGuiScreen(new RecipePopupGui(gui, config, recipeDb, entry, openUses));
                    event.setCanceled(true);
                    return;
                }
            }

            if (inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public void onKeyboardInputPre(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (!(event.gui instanceof GuiContainer)) return;
        if (!Keyboard.getEventKeyState()) return;

        int keyCode = Keyboard.getEventKey();
        char typed = Keyboard.getEventCharacter();

        // 1. Typing in Bottom Search Bar
        if (searchField != null && searchField.isFocused()) {
            searchCurrentlyFocused = true;
            if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RETURN) {
                searchField.setFocused(false);
                searchCurrentlyFocused = false;
                event.setCanceled(true);
                return;
            }
            if (searchField.textboxKeyTyped(typed, keyCode)) {
                lastQuery = searchField.getText();
                refreshSearchResults();
            }
            event.setCanceled(true);
            return;
        }

        // 2. Hover Hotkeys on Recipe Grid: R (Recipe), U (Uses), F (Favorite)
        if (hoveredGridEntry != null) {
            Minecraft mc = Minecraft.getMinecraft();
            if (keyCode == Keyboard.KEY_R) {
                mc.displayGuiScreen(new RecipePopupGui(event.gui, config, recipeDb, hoveredGridEntry, false));
                event.setCanceled(true);
            } else if (keyCode == Keyboard.KEY_U) {
                mc.displayGuiScreen(new RecipePopupGui(event.gui, config, recipeDb, hoveredGridEntry, true));
                event.setCanceled(true);
            } else if (keyCode == Keyboard.KEY_F) {
                boolean added = config.toggleFavoriteItem(hoveredGridEntry.id);
                refreshSearchResults();
                if (mc.thePlayer != null) {
                    mc.thePlayer.playSound("random.orb", 0.4F, added ? 1.4F : 0.8F);
                }
                event.setCanceled(true);
            }
        }
    }

    private void executeQuickCommand(Minecraft mc, String rawCmd) {
        if (mc.thePlayer == null || rawCmd == null || rawCmd.trim().isEmpty()) return;
        long now = System.currentTimeMillis();
        if (now - lastCmdMs < 300L) return;
        lastCmdMs = now;

        String cmd = rawCmd.trim();
        mc.thePlayer.playSound("gui.button.press", 0.5F, 1.0F);
        if (cmd.startsWith("/")) {
            int handled = ClientCommandHandler.instance.executeCommand(mc.thePlayer, cmd);
            if (handled != 0) return;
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

    private static void drawCenteredTrimmed(FontRenderer fr, String text, int cx, int y, int maxW, int color) {
        String t = text;
        while (t.length() > 2 && fr.getStringWidth(t) > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        fr.drawStringWithShadow(t, cx - fr.getStringWidth(t) / 2.0F, y, color);
    }

    public static void drawStyledButtonBox(int x, int y, int w, int h, int style, boolean hovered) {
        if (style == 1) { // Matte NEF
            int bg = hovered ? 0xEE2C2C36 : 0xDD1A1A20;
            int border = hovered ? 0xFF55CCFF : 0xFF3A3A46;
            drawBorderedRect(x, y, x + w, y + h, bg, border);
        } else if (style == 2) { // Gold Rim
            int bg = hovered ? 0xEE2B2418 : 0xDD171410;
            int border = hovered ? 0xFFFFD84D : 0xFFB88A28;
            drawBorderedRect(x, y, x + w, y + h, bg, border);
        } else { // NEU Dark
            int bg = hovered ? 0xEE2A2D3A : 0xDD181920;
            int border = hovered ? 0xFF55CCFF : 0xFF3E3E4C;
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

        drawBorderedRect(x, y, x + boxW, y + boxH, 0xF514141A, 0xFF454558);
        for (int i = 0; i < lines.size(); i++) {
            fr.drawStringWithShadow(lines.get(i), x + 5, y + 4 + i * 10, 0xFFFFFF);
        }

        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    public static int[] getContainerBounds(GuiContainer gui) {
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
