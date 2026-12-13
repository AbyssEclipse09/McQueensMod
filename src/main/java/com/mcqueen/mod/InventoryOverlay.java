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
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class InventoryOverlay {

    // Real PNG Texture Atlases inside src/main/resources/assets/mcqueensmod/textures/gui/
    public static final ResourceLocation TEX_BUTTONS = new ResourceLocation("mcqueensmod", "textures/gui/neu_buttons.png");
    public static final ResourceLocation TEX_TOOLBAR = new ResourceLocation("mcqueensmod", "textures/gui/neu_toolbar.png");
    public static final ResourceLocation TEX_RECIPE  = new ResourceLocation("mcqueensmod", "textures/gui/neu_recipe_gui.png");
    public static final ResourceLocation TEX_PANEL   = new ResourceLocation("mcqueensmod", "textures/gui/neu_panel.png");

    private static final int BTN_SIZE = 20;
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_GAP = 1;

    // Built-in NEU Bottom Toolbar QuickCommands (placed cleanly on the left side of the bottom bar)
    private static final String[][] TOOLBAR_QUICK_CMDS = {
            {"McQueen Settings", "/mq", "skull:settings"},
            {"Bazaar", "/bz", "skull:bazaar"},
            {"Auction House", "/ah", "skull:auction"},
            {"Pets", "/pets", "skull:pets"},
            {"Wardrobe", "/wardrobe", "minecraft:diamond_chestplate"},
            {"Craft", "/craft", "minecraft:crafting_table"}
    };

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

    private boolean searchHighlightActive = false;
    private long lastSearchClickMs = 0L;

    private RecipeDatabase.RecipeEntry hoveredGridEntry = null;

    // Layout bounds
    private boolean panelVisibleThisFrame = false;
    private boolean toolbarVisibleThisFrame = false;
    private int panelX, panelY, panelW, panelH;
    private int gridStartX, gridStartY, gridCols, gridRows;
    private int prevBtnX, prevBtnY, nextBtnX, nextBtnY;
    private int ruModeBtnX, ruModeBtnY;
    private int rarityBtnX, rarityBtnY, rarityBtnW;
    private int typeBtnX, typeBtnY, typeBtnW;

    // Bottom toolbar bounds
    private int tbQuickStartX, tbBarY;
    private int clearBtnX, clearBtnY;
    private int hlBtnX, hlBtnY;
    private int lockModeBtnX, lockModeBtnY;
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

    /**
     * Detects full-screen custom Storage overlays (such as NotEnoughFakepixel Storage GUI)
     * so our bottom toolbar and slot-lock frames never draw on top of custom storage grids.
     */
    public static boolean isCustomStorageOverlay(GuiContainer gui) {
        if (gui == null || (gui instanceof GuiInventory)) return false;
        String cls = gui.getClass().getName().toLowerCase(Locale.US);
        if (cls.contains("storage")) return true;
        if (gui instanceof GuiChest && gui.inventorySlots instanceof ContainerChest) {
            try {
                String title = CrystalState.stripClean(
                        ((ContainerChest) gui.inventorySlots).getLowerChestInventory().getDisplayName().getUnformattedText()
                );
                if (title.equals("storage") || title.startsWith("ender chest (") || title.contains("backpack (slot")) {
                    int[] b = getContainerBounds(gui);
                    // Only treat as custom full-screen overlay when a mod has hijacked standard chest layout
                    if (b[2] > 210 || b[3] > 230 || (b[1] + b[3] > gui.height - 20)) {
                        return true;
                    }
                    // Also check if NotEnoughFakepixel is loaded and screen is Storage/Ender Chest/Backpack
                    if (net.minecraftforge.fml.common.Loader.isModLoaded("notenoughfakepixel")) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private boolean supportsQuickButtons(GuiContainer gui) {
        if (!config.enabled || !config.invButtonsEnabled) return false;
        if (gui instanceof GuiInventory) return true;
        if (isCustomStorageOverlay(gui)) return false;
        return config.invButtonsInChests && (gui instanceof GuiChest);
    }

    private boolean supportsRecipePanel(GuiContainer gui) {
        if (!config.enabled || !config.recipePanelEnabled) return false;
        if (gui instanceof GuiInventory) return true;
        if (isCustomStorageOverlay(gui)) return false;
        return config.recipePanelInChests && (gui instanceof GuiChest);
    }

    private boolean supportsBottomToolbar(GuiContainer gui) {
        if (!config.enabled || !config.toolbarEnabled) return false;
        if (isCustomStorageOverlay(gui)) return false;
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
            searchField = new GuiTextField(7701, mc.fontRendererObj, 0, 0, 128, 14);
            searchField.setMaxStringLength(36);
            searchField.setEnableBackgroundDrawing(false);
            searchField.setText(lastQuery);
        }
        if (searchField != null) searchField.setFocused(false);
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

        // 1. NEU Double-Click Search Highlighting across Inventory/Chest slots
        if (config.searchHighlightEnabled && searchHighlightActive && !lastQuery.trim().isEmpty()) {
            drawSlotSearchHighlight(gui, guiLeft, guiTop);
        }

        // 2. Textured Movable NEU Inventory Quick Buttons
        if (showBtns) {
            for (int i = 0; i < config.invButtons.size(); i++) {
                McQueenConfig.InvButton btn = config.invButtons.get(i);
                if (!btn.enabled) continue;

                int bx = guiLeft + btn.relX;
                int by = guiTop + btn.relY;
                boolean hovered = inRect(event.mouseX, event.mouseY, bx, by, BTN_SIZE, BTN_SIZE);

                drawStyledButtonBox(mc, bx, by, BTN_SIZE, BTN_SIZE, config.invButtonStyle, hovered);
                ItemStack icon = IconLibrary.resolveIcon(btn.iconItem, recipeDb);
                renderItemIcon(mc, icon, bx + 2, by + 2);

                if (hovered) {
                    hoverTooltip = new ArrayList<String>();
                    hoverTooltip.add(EnumChatFormatting.AQUA + btn.label);
                    hoverTooltip.add(EnumChatFormatting.GRAY + btn.command);
                }
            }
        }

        // 3. Textured NEU Bottom Toolbar (QuickCommands + Search + Highlight + 1-Tap Lock Mode + Panel Toggle!)
        toolbarVisibleThisFrame = false;
        if (showToolbar) {
            List<String> tbTip = drawBottomToolbar(mc, fr, gui, guiTop + ySize, showRecipes, event.mouseX, event.mouseY);
            if (tbTip != null) hoverTooltip = tbTip;
        }

        // 4. Right-Side Full SkyBlock Item Browser (with Hover-Free R/U Mode Switch!)
        panelVisibleThisFrame = false;
        if (showRecipes && !config.recipePanelCollapsed) {
            List<String> recipeTip = drawRecipePanel(mc, fr, gui, guiLeft + xSize, event.mouseX, event.mouseY);
            if (recipeTip != null) hoverTooltip = recipeTip;
        } else if (showRecipes && config.recipePanelCollapsed && !showToolbar) {
            togglePanelBtnX = gui.width - 15;
            togglePanelBtnY = Math.max(26, gui.height / 2 - 20);
            boolean hov = inRect(event.mouseX, event.mouseY, togglePanelBtnX, togglePanelBtnY, 13, 36);
            drawBorderedRect(togglePanelBtnX, togglePanelBtnY, togglePanelBtnX + 13, togglePanelBtnY + 36, hov ? 0xEE2B2B36 : 0xDD191920, 0xFF424250);
            drawTex(mc, TEX_TOOLBAR, togglePanelBtnX + 1, togglePanelBtnY + 12, 80, 44, 12, 12, 256.0F, 64.0F);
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
                if (CrystalState.stripClean(s.getStack().getDisplayName()).contains(q)) match = true;
            }
            if (match) drawBorderedRect(sx - 1, sy - 1, sx + 17, sy + 17, 0x22FFD84D, 0xEEFFD84D);
            else Gui.drawRect(sx, sy, sx + 16, sy + 16, 0xAA000000);
        }

        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private List<String> drawBottomToolbar(Minecraft mc, FontRenderer fr, GuiContainer gui, int invBottom, boolean hasRecipePanel, int mouseX, int mouseY) {
        toolbarVisibleThisFrame = true;
        int searchW = 136;
        boolean showQuick = config.toolbarQuickCommands && gui.width >= 380;
        int quickBlockW = showQuick ? (TOOLBAR_QUICK_CMDS.length * 22 + 4) : 0;
        int rightBtnsW = 22 + 22 + (hasRecipePanel ? 22 : 0);
        int totalW = quickBlockW + 22 + searchW + 3 + rightBtnsW;

        int startX = Math.max(4, (gui.width - totalW) / 2);
        tbBarY = Math.min(gui.height - 23, Math.max(invBottom + 8, gui.height - 46));
        int cursorX = startX;

        List<String> tip = null;

        // 1. Inline NEU QuickCommands
        tbQuickStartX = cursorX;
        if (showQuick) {
            for (int i = 0; i < TOOLBAR_QUICK_CMDS.length; i++) {
                int bx = cursorX + i * 22;
                boolean hov = inRect(mouseX, mouseY, bx, tbBarY, 20, 20);
                drawTex(mc, TEX_TOOLBAR, bx, tbBarY, hov ? 186 : 164, 0, 20, 20, 256.0F, 64.0F);
                renderItemIcon(mc, IconLibrary.resolveIcon(TOOLBAR_QUICK_CMDS[i][2], recipeDb), bx + 2, tbBarY + 2);
                if (hov) {
                    tip = new ArrayList<String>();
                    tip.add(EnumChatFormatting.AQUA + TOOLBAR_QUICK_CMDS[i][0]);
                    tip.add(EnumChatFormatting.GRAY + TOOLBAR_QUICK_CMDS[i][1]);
                }
            }
            cursorX += quickBlockW;
        }

        // 2. [X] Clear Search button
        clearBtnX = cursorX;
        clearBtnY = tbBarY;
        boolean hovClear = inRect(mouseX, mouseY, clearBtnX, clearBtnY, 20, 20);
        drawTex(mc, TEX_TOOLBAR, clearBtnX, clearBtnY, hovClear ? 230 : 164, 0, 20, 20, 256.0F, 64.0F);
        drawTex(mc, TEX_TOOLBAR, clearBtnX + 4, clearBtnY + 4, 16, 44, 12, 12, 256.0F, 64.0F);
        if (hovClear) {
            tip = new ArrayList<String>();
            tip.add(EnumChatFormatting.GRAY + "Clear Search");
        }
        cursorX += 22;

        // 3. Textured NEU Search Pill (Normal or Yellow Highlight Glow!)
        drawTexScaled(mc, TEX_TOOLBAR, cursorX, tbBarY, 0, searchHighlightActive ? 22 : 0, 160, 20, searchW, 20, 256.0F, 64.0F);
        if (searchField == null) {
            searchField = new GuiTextField(7701, fr, cursorX + 6, tbBarY + 6, searchW - 12, 12);
            searchField.setMaxStringLength(36);
            searchField.setEnableBackgroundDrawing(false);
            searchField.setText(lastQuery);
        }
        searchField.xPosition = cursorX + 6;
        searchField.yPosition = tbBarY + 6;
        searchField.width = searchW - 12;
        searchField.height = 12;
        searchField.drawTextBox();
        if (!searchField.isFocused() && searchField.getText().isEmpty()) {
            fr.drawStringWithShadow(EnumChatFormatting.DARK_GRAY + "Search... (2x = glow)", cursorX + 6, tbBarY + 6, 0x777777);
        }
        cursorX += searchW + 3;

        // 4. Magnifier Search Highlight Toggle
        hlBtnX = cursorX;
        hlBtnY = tbBarY;
        boolean hovHl = inRect(mouseX, mouseY, hlBtnX, hlBtnY, 20, 20);
        int hlU = searchHighlightActive ? 208 : (hovHl ? 186 : 164);
        drawTex(mc, TEX_TOOLBAR, hlBtnX, hlBtnY, hlU, 0, 20, 20, 256.0F, 64.0F);
        drawTex(mc, TEX_TOOLBAR, hlBtnX + 4, hlBtnY + 4, 0, 44, 12, 12, 256.0F, 64.0F);
        if (hovHl) {
            tip = new ArrayList<String>();
            tip.add(EnumChatFormatting.YELLOW + "Search Highlight: " + (searchHighlightActive ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF"));
            tip.add(EnumChatFormatting.GRAY + "Dims non-matching inventory & chest slots");
        }
        cursorX += 22;

        // 5. 1-Tap Mobile Slot Lock Mode Padlock Toggle!
        lockModeBtnX = cursorX;
        lockModeBtnY = tbBarY;
        boolean lockOn = SlotLockManager.isLockModeActive();
        boolean hovLock = inRect(mouseX, mouseY, lockModeBtnX, lockModeBtnY, 20, 20);
        int lockU = lockOn ? 230 : (hovLock ? 186 : 164);
        drawTex(mc, TEX_TOOLBAR, lockModeBtnX, lockModeBtnY, lockU, 0, 20, 20, 256.0F, 64.0F);
        drawTex(mc, TEX_TOOLBAR, lockModeBtnX + 4, lockModeBtnY + 4, lockOn ? 48 : 32, 44, 12, 12, 256.0F, 64.0F);
        if (hovLock) {
            tip = new ArrayList<String>();
            tip.add(EnumChatFormatting.GOLD + "1-Tap Slot Lock Mode: " + (lockOn ? EnumChatFormatting.RED + "ON" : EnumChatFormatting.GRAY + "OFF"));
            tip.add(EnumChatFormatting.GRAY + "Turn ON, then tap any slot to lock/unlock");
        }
        cursorX += 22;

        // 6. 1-Tap Show/Hide Right Recipe Panel Toggle
        if (hasRecipePanel) {
            togglePanelBtnX = cursorX;
            togglePanelBtnY = tbBarY;
            boolean open = !config.recipePanelCollapsed;
            boolean hovTog = inRect(mouseX, mouseY, togglePanelBtnX, togglePanelBtnY, 20, 20);
            drawTex(mc, TEX_TOOLBAR, togglePanelBtnX, togglePanelBtnY, hovTog ? 186 : 164, 0, 20, 20, 256.0F, 64.0F);
            drawTex(mc, TEX_TOOLBAR, togglePanelBtnX + 4, togglePanelBtnY + 4, open ? 64 : 80, 44, 12, 12, 256.0F, 64.0F);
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
        while (cols > 4 && (cols * (SLOT_SIZE + SLOT_GAP) + 10) > availRight) cols--;

        gridCols = cols;
        panelW = cols * (SLOT_SIZE + SLOT_GAP) + 8;
        panelX = gui.width - panelW - 4;
        panelY = 24; // Cleanly below top-right FPS button
        panelH = Math.max(124, gui.height - 28);

        drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xE816161C, 0xFF383844);

        // Header: [<]  1/66  [R/U]  [>]
        int headH = 16;
        Gui.drawRect(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + headH, 0xFF1F1F27);
        Gui.drawRect(panelX + 1, panelY + headH, panelX + panelW - 1, panelY + headH + 1, 0xFF32323E);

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
        nextBtnX = panelX + panelW - 18;
        nextBtnY = panelY + 2;

        // Hover-Free Mobile R / U Tap Mode Switch right on the header!
        ruModeBtnX = nextBtnX - 24;
        ruModeBtnY = panelY + 2;

        boolean hovPrev = inRect(mouseX, mouseY, prevBtnX, prevBtnY, 15, 12);
        boolean hovNext = inRect(mouseX, mouseY, nextBtnX, nextBtnY, 15, 12);
        boolean hovRU = inRect(mouseX, mouseY, ruModeBtnX, ruModeBtnY, 21, 12);

        drawBorderedRect(prevBtnX, prevBtnY, prevBtnX + 15, prevBtnY + 12, hovPrev ? 0xFF333340 : 0xFF23232C, 0xFF404050);
        drawBorderedRect(nextBtnX, nextBtnY, nextBtnX + 15, nextBtnY + 12, hovNext ? 0xFF333340 : 0xFF23232C, 0xFF404050);
        fr.drawStringWithShadow("<", prevBtnX + 5, prevBtnY + 2, 0xDDDDDD);
        fr.drawStringWithShadow(">", nextBtnX + 5, nextBtnY + 2, 0xDDDDDD);

        // R/U Mode Pill
        boolean usesMode = config.recipeUsesTapMode;
        drawBorderedRect(ruModeBtnX, ruModeBtnY, ruModeBtnX + 21, ruModeBtnY + 12,
                usesMode ? 0xFF1F4D34 : 0xFF23384D,
                hovRU ? 0xFFFFFFFF : (usesMode ? 0xFF55FF88 : 0xFF55CCFF));
        String ruTxt = usesMode ? (EnumChatFormatting.GREEN + "U") : (EnumChatFormatting.AQUA + "R");
        fr.drawStringWithShadow(ruTxt, ruModeBtnX + 8, ruModeBtnY + 2, 0xFFFFFF);

        String pgTxt = (recipePage + 1) + "/" + totalPages;
        int centerAreaLeft = prevBtnX + 16;
        int centerAreaRight = ruModeBtnX - 2;
        int pw = fr.getStringWidth(pgTxt);
        fr.drawStringWithShadow(EnumChatFormatting.GRAY + pgTxt, centerAreaLeft + (centerAreaRight - centerAreaLeft - pw) / 2, panelY + 4, 0xCCCCCC);

        List<String> hoveredItemTip = null;
        if (hovRU) {
            hoveredItemTip = new ArrayList<String>();
            hoveredItemTip.add(EnumChatFormatting.AQUA + "Tap Mode: " + (usesMode ? EnumChatFormatting.GREEN + "Uses (U)" : EnumChatFormatting.AQUA + "Recipe (R)"));
            hoveredItemTip.add(EnumChatFormatting.GRAY + "Tap to switch single-click between Recipe & Uses");
        }

        // Item Grid (Lazy NBT icons resolved ONLY for items on this page!)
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

            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0F, 0.0F, 150.0F);
            Gui.drawRect(sx + SLOT_SIZE - 4, sy + SLOT_SIZE - 4, sx + SLOT_SIZE - 1, sy + SLOT_SIZE - 1, entry.rarityColor);
            if (fav) Gui.drawRect(sx + 1, sy + 1, sx + 4, sy + 4, 0xFFFFD84D);
            GlStateManager.popMatrix();

            if (hov) {
                hoveredGridEntry = entry;
                hoveredItemTip = new ArrayList<String>();
                hoveredItemTip.add(entry.displayName);
                hoveredItemTip.add(EnumChatFormatting.GRAY + entry.rarity + " " + entry.category);
                int usesCnt = recipeDb.getUsesFor(entry).size();
                if (!entry.recipes.isEmpty()) {
                    hoveredItemTip.add(EnumChatFormatting.AQUA + "Recipes/Sources: " + entry.recipes.size());
                }
                if (usesCnt > 0) {
                    hoveredItemTip.add(EnumChatFormatting.GREEN + "Uses: " + usesCnt);
                }
                hoveredItemTip.add(EnumChatFormatting.YELLOW + "Tap: Open " + (usesMode ? "Uses" : "Recipe") + "  |  F: Fav");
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

        // 1. Movable Quick Buttons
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

        // 2. Bottom NEU Toolbar
        if (button == 0 && showToolbar && toolbarVisibleThisFrame) {
            boolean showQuick = config.toolbarQuickCommands && gui.width >= 380;
            if (showQuick) {
                for (int i = 0; i < TOOLBAR_QUICK_CMDS.length; i++) {
                    int bx = tbQuickStartX + i * 22;
                    if (inRect(mouseX, mouseY, bx, tbBarY, 20, 20)) {
                        executeQuickCommand(mc, TOOLBAR_QUICK_CMDS[i][1]);
                        event.setCanceled(true);
                        return;
                    }
                }
            }

            if (inRect(mouseX, mouseY, clearBtnX, clearBtnY, 20, 20)) {
                if (searchField != null) searchField.setText("");
                lastQuery = "";
                refreshSearchResults();
                event.setCanceled(true);
                return;
            }
            if (inRect(mouseX, mouseY, hlBtnX, hlBtnY, 20, 20)) {
                searchHighlightActive = !searchHighlightActive;
                event.setCanceled(true);
                return;
            }
            if (inRect(mouseX, mouseY, lockModeBtnX, lockModeBtnY, 20, 20)) {
                SlotLockManager.toggleLockMode();
                event.setCanceled(true);
                return;
            }
            if (showRecipes && inRect(mouseX, mouseY, togglePanelBtnX, togglePanelBtnY, 20, 20)) {
                config.recipePanelCollapsed = !config.recipePanelCollapsed;
                config.save();
                event.setCanceled(true);
                return;
            }
            if (searchField != null) {
                boolean overSearch = inRect(mouseX, mouseY, searchField.xPosition - 6, tbBarY, searchField.width + 12, 20);
                searchField.mouseClicked(mouseX, mouseY, 0);
                if (overSearch) searchField.setFocused(true);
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
                if (inRect(mouseX, mouseY, prevBtnX, prevBtnY, 15, 12)) {
                    if (recipePage > 0) recipePage--;
                    event.setCanceled(true);
                    return;
                }
                if (inRect(mouseX, mouseY, nextBtnX, nextBtnY, 15, 12)) {
                    if (recipePage < totalPages - 1) recipePage++;
                    event.setCanceled(true);
                    return;
                }
                if (inRect(mouseX, mouseY, ruModeBtnX, ruModeBtnY, 21, 12)) {
                    config.recipeUsesTapMode = !config.recipeUsesTapMode;
                    config.save();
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
                    boolean openUses = (button == 1) || (button == 0 && config.recipeUsesTapMode);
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
                if (mc.thePlayer != null) mc.thePlayer.playSound("random.orb", 0.4F, added ? 1.4F : 0.8F);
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

    // --- Shared Real PNG Texture Drawing Helpers ---

    public static void drawTex(Minecraft mc, ResourceLocation loc, int x, int y, int u, int v, int w, int h, float texW, float texH) {
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(loc);
        Gui.drawModalRectWithCustomSizedTexture(x, y, u, v, w, h, texW, texH);
    }

    public static void drawTexScaled(Minecraft mc, ResourceLocation loc, int x, int y, int u, int v, int uW, int vH, int drawW, int drawH, float texW, float texH) {
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(loc);
        Gui.drawScaledCustomSizeModalRect(x, y, (float) u, (float) v, uW, vH, drawW, drawH, texW, texH);
    }

    public static void drawStyledButtonBox(Minecraft mc, int x, int y, int w, int h, int style, boolean hovered) {
        int sIdx = Math.max(0, Math.min(style, 4));
        int u = sIdx * 22;
        int v = hovered ? 22 : 0;
        drawTexScaled(mc, TEX_BUTTONS, x, y, u, v, 20, 20, w, h, 128.0F, 64.0F);
    }

    private static void renderItemIcon(Minecraft mc, ItemStack stack, int x, int y) {
        if (stack == null) return;
        RenderItem ri = mc.getRenderItem();
        if (ri == null) return;
        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.enableGUIStandardItemLighting();
        ri.zLevel = 120.0F;
        ri.renderItemAndEffectIntoGUI(stack, x, y);
        ri.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.disableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    public static void recenterGuiLeft(GuiContainer gui) {
        initReflection();
        try {
            if (fGuiLeft != null && fXSize != null) {
                int xSize = fXSize.getInt(gui);
                fGuiLeft.setInt(gui, (gui.width - xSize) / 2);
            }
        } catch (Throwable ignored) {}
    }

    private static void drawCenteredTrimmed(FontRenderer fr, String text, int cx, int y, int maxW, int color) {
        String t = text;
        while (t.length() > 2 && fr.getStringWidth(t) > maxW) t = t.substring(0, t.length() - 1);
        fr.drawStringWithShadow(t, cx - fr.getStringWidth(t) / 2.0F, y, color);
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
                return new int[]{fGuiLeft.getInt(gui), fGuiTop.getInt(gui), fXSize.getInt(gui), fYSize.getInt(gui)};
            }
        } catch (Exception ignored) {}
        return new int[]{(gui.width - 176) / 2, (gui.height - 166) / 2, 176, 166};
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
            } catch (Exception ignored) {}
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
