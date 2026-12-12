package com.mcqueen.mod;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class RecipePopupGui extends GuiScreen {

    private static class HistoryEntry {
        final RecipeDatabase.RecipeEntry entry;
        final boolean usesTab;
        final int page;

        HistoryEntry(RecipeDatabase.RecipeEntry entry, boolean usesTab, int page) {
            this.entry = entry;
            this.usesTab = usesTab;
            this.page = page;
        }
    }

    private static class SlotHit {
        final int x, y, size;
        final String displayName;
        final int requiredCount;
        final RecipeDatabase.RecipeEntry linked;

        SlotHit(int x, int y, int size, String displayName, int requiredCount, RecipeDatabase.RecipeEntry linked) {
            this.x = x;
            this.y = y;
            this.size = size;
            this.displayName = displayName;
            this.requiredCount = requiredCount;
            this.linked = linked;
        }

        boolean contains(int mx, int my) {
            return mx >= x && mx < x + size && my >= y && my < y + size;
        }
    }

    private final GuiScreen parentScreen;
    private final McQueenConfig config;
    private final RecipeDatabase db;

    private final List<HistoryEntry> history = new ArrayList<HistoryEntry>();
    private final List<SlotHit> slotHits = new ArrayList<SlotHit>();

    private RecipeDatabase.RecipeEntry current;
    private boolean showUsesTab;
    private int recipeVariantIdx = 0;
    private int usesPage = 0;

    private List<RecipeDatabase.RecipeEntry> currentUses = new ArrayList<RecipeDatabase.RecipeEntry>();
    private Map<String, Integer> rawMaterials;

    private int panelX, panelY, panelW, panelH;

    public RecipePopupGui(GuiScreen parentScreen, McQueenConfig config, RecipeDatabase db, RecipeDatabase.RecipeEntry entry, boolean openUses) {
        this.parentScreen = parentScreen;
        this.config = config;
        this.db = db;
        openEntry(entry, openUses, false);
    }

    private void openEntry(RecipeDatabase.RecipeEntry entry, boolean openUses, boolean pushHistory) {
        if (entry == null) return;
        if (pushHistory && this.current != null) {
            history.add(new HistoryEntry(this.current, this.showUsesTab, this.showUsesTab ? this.usesPage : this.recipeVariantIdx));
        }
        this.current = entry;
        this.currentUses = db.getUsesFor(entry);
        this.recipeVariantIdx = 0;
        this.usesPage = 0;

        if (openUses) {
            this.showUsesTab = true;
        } else {
            this.showUsesTab = entry.recipes.isEmpty() && !this.currentUses.isEmpty() && openUses;
        }
        recalcRawMaterials();
    }

    private void recalcRawMaterials() {
        this.rawMaterials = db.computeBaseMaterials(current, recipeVariantIdx);
    }

    @Override
    public void initGui() {
        panelW = Math.min(360, this.width - 18);
        panelH = Math.min(222, this.height - 18);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, this.width, this.height, 0x88000000);

        // NEF/NEU Matte Charcoal Frame
        InventoryOverlay.drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xF519191E, 0xFF3A3A44);
        drawRect(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 28, 0xFF202027);
        drawRect(panelX + 1, panelY + 28, panelX + panelW - 1, panelY + 29, 0xFF34343F);

        // Title icon & display name
        renderItemCentered(current.getIconStack(), panelX + 6, panelY + 4, 20, "");
        String titleTrim = trimToWidth(current.displayName, panelW - 150);
        this.fontRendererObj.drawStringWithShadow(titleTrim, panelX + 30, panelY + 6, 0xFFFFFF);

        String meta = EnumChatFormatting.GRAY + current.rarity + " " + current.category
                + EnumChatFormatting.DARK_GRAY + " [" + current.id + "]";
        this.fontRendererObj.drawStringWithShadow(trimToWidth(meta, panelW - 150), panelX + 30, panelY + 16, 0xAAAAAA);

        // Top-right buttons: [X], [★], [< Back]
        int closeX = panelX + panelW - 21;
        int topBtnY = panelY + 6;
        boolean hovClose = inRect(mouseX, mouseY, closeX, topBtnY, 16, 16);
        InventoryOverlay.drawBorderedRect(closeX, topBtnY, closeX + 16, topBtnY + 16, hovClose ? 0xFF8C2A2A : 0xFF282832, 0xFF454554);
        this.drawCenteredString(this.fontRendererObj, "X", closeX + 8, topBtnY + 4, 0xFFFFFF);

        boolean isFav = config != null && config.isFavoriteItem(current.id);
        int favX = closeX - 20;
        boolean hovFav = inRect(mouseX, mouseY, favX, topBtnY, 16, 16);
        InventoryOverlay.drawBorderedRect(favX, topBtnY, favX + 16, topBtnY + 16, hovFav ? 0xFF3A3A48 : 0xFF282832, isFav ? 0xFFFFC833 : 0xFF454554);
        this.drawCenteredString(this.fontRendererObj, (isFav ? EnumChatFormatting.GOLD : EnumChatFormatting.GRAY) + "*", favX + 8, topBtnY + 4, 0xFFFFFF);

        if (!history.isEmpty()) {
            int backX = favX - 44;
            boolean hovBack = inRect(mouseX, mouseY, backX, topBtnY, 40, 16);
            InventoryOverlay.drawBorderedRect(backX, topBtnY, backX + 40, topBtnY + 16, hovBack ? 0xFF343442 : 0xFF282832, 0xFF454554);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.AQUA + "< Back", backX + 20, topBtnY + 4, 0xFFFFFF);
        }

        // Mode Tabs: [Recipe (N)]  |  [Uses (M)]
        int tabY = panelY + 34;
        int recTabW = 86;
        int useTabW = 86;
        boolean hovRecTab = inRect(mouseX, mouseY, panelX + 10, tabY, recTabW, 16);
        boolean hovUseTab = inRect(mouseX, mouseY, panelX + 100, tabY, useTabW, 16);

        InventoryOverlay.drawBorderedRect(panelX + 10, tabY, panelX + 10 + recTabW, tabY + 16,
                !showUsesTab ? 0xFF273447 : (hovRecTab ? 0xFF25252E : 0xFF1D1D24),
                !showUsesTab ? 0xFF55CCFF : 0xFF363642);
        this.drawCenteredString(this.fontRendererObj,
                (!showUsesTab ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + "Recipe (" + current.recipes.size() + ")",
                panelX + 10 + recTabW / 2, tabY + 4, 0xFFFFFF);

        InventoryOverlay.drawBorderedRect(panelX + 100, tabY, panelX + 100 + useTabW, tabY + 16,
                showUsesTab ? 0xFF2B3B2E : (hovUseTab ? 0xFF25252E : 0xFF1D1D24),
                showUsesTab ? 0xFF55FF88 : 0xFF363642);
        this.drawCenteredString(this.fontRendererObj,
                (showUsesTab ? EnumChatFormatting.GREEN : EnumChatFormatting.GRAY) + "Uses (" + currentUses.size() + ")",
                panelX + 100 + useTabW / 2, tabY + 4, 0xFFFFFF);

        // Multi-recipe switcher on right of tabs if > 1 recipe
        if (!showUsesTab && current.recipes.size() > 1) {
            int swX = panelX + panelW - 76;
            drawMiniBtn(swX, tabY, 16, 16, "<", mouseX, mouseY);
            drawMiniBtn(swX + 50, tabY, 16, 16, ">", mouseX, mouseY);
            String pg = (recipeVariantIdx + 1) + "/" + current.recipes.size();
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + pg, swX + 33, tabY + 4, 0xCCCCCC);
        }

        // Body
        slotHits.clear();
        int bodyY = tabY + 22;

        if (showUsesTab) {
            drawUsesBody(panelX + 10, bodyY, panelW - 20, panelH - 72, mouseX, mouseY);
        } else {
            drawRecipeBody(panelX + 10, bodyY, mouseX, mouseY);
        }

        // Footer hint
        this.fontRendererObj.drawStringWithShadow(
                EnumChatFormatting.DARK_GRAY + "L-Click: Recipe  |  R-Click: Uses  |  F: Favorite  |  ESC: Close",
                panelX + 10, panelY + panelH - 12, 0x777777
        );

        // Hover Tooltip last
        for (int i = 0; i < slotHits.size(); i++) {
            SlotHit hit = slotHits.get(i);
            if (hit.contains(mouseX, mouseY)) {
                List<String> tip = new ArrayList<String>();
                tip.add(hit.displayName);
                if (hit.requiredCount > 0) {
                    tip.add(EnumChatFormatting.GRAY + "Amount: " + EnumChatFormatting.YELLOW + "x" + hit.requiredCount);
                }
                if (hit.linked != null) {
                    if (!hit.linked.recipes.isEmpty()) {
                        tip.add(EnumChatFormatting.AQUA + "Left-Click: View Recipe");
                    }
                    if (!db.getUsesFor(hit.linked).isEmpty()) {
                        tip.add(EnumChatFormatting.GREEN + "Right-Click: View Uses (" + db.getUsesFor(hit.linked).size() + ")");
                    }
                }
                drawHoveringText(tip, mouseX, mouseY);
                break;
            }
        }
    }

    private void drawRecipeBody(int leftX, int bodyY, int mouseX, int mouseY) {
        if (current.recipes.isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.YELLOW + "No Crafting / Forge Recipe", leftX, bodyY + 4, 0xFFFFFF);
            int ly = bodyY + 18;
            int maxLines = Math.min(current.lore.size(), 9);
            for (int i = 0; i < maxLines; i++) {
                this.fontRendererObj.drawStringWithShadow(trimToWidth(current.lore.get(i), 152), leftX, ly, 0xCCCCCC);
                ly += 11;
            }
        } else {
            RecipeDatabase.RecipeVariant rv = current.recipes.get(Math.max(0, Math.min(recipeVariantIdx, current.recipes.size() - 1)));
            if (rv.type == RecipeDatabase.RecipeType.CRAFTING) {
                drawCraftingGrid(leftX, bodyY, rv, mouseX, mouseY);
            } else {
                drawForgeGrid(leftX, bodyY, rv, mouseX, mouseY);
            }
        }

        // Right card: Item Lore + Total Base Materials
        int rightX = panelX + 174;
        int rightW = panelW - 184;
        InventoryOverlay.drawBorderedRect(rightX, bodyY, rightX + rightW, panelY + panelH - 18, 0xFF141418, 0xFF2D2D36);

        int ty = bodyY + 6;
        if (!current.lore.isEmpty() && !current.recipes.isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "Item Info", rightX + 6, ty, 0xFFFFFF);
            ty += 11;
            int maxLore = Math.min(current.lore.size(), 3);
            for (int i = 0; i < maxLore; i++) {
                this.fontRendererObj.drawStringWithShadow(trimToWidth(current.lore.get(i), rightW - 12), rightX + 6, ty, 0xCCCCCC);
                ty += 10;
            }
            ty += 4;
        }

        if (rawMaterials != null && !rawMaterials.isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GOLD + "Total Base Materials", rightX + 6, ty, 0xFFFFFF);
            ty += 11;
            int maxY = panelY + panelH - 28;
            int shown = 0;
            for (Map.Entry<String, Integer> m : rawMaterials.entrySet()) {
                if (ty > maxY) {
                    int rem = rawMaterials.size() - shown;
                    this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "+ " + rem + " more...", rightX + 6, ty - 2, 0x999999);
                    break;
                }
                String line = EnumChatFormatting.YELLOW + "" + m.getValue() + "x " + EnumChatFormatting.WHITE + m.getKey();
                this.fontRendererObj.drawStringWithShadow(trimToWidth(line, rightW - 12), rightX + 6, ty, 0xFFFFFF);
                ty += 10;
                shown++;
            }
        } else if (current.recipes.isEmpty() && !currentUses.isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GREEN + "Used in " + currentUses.size() + " recipes!", rightX + 6, ty, 0xFFFFFF);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Click the 'Uses' tab above", rightX + 6, ty + 12, 0xAAAAAA);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "to see everything crafted", rightX + 6, ty + 22, 0xAAAAAA);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "from this item.", rightX + 6, ty + 32, 0xAAAAAA);
        }
    }

    private void drawCraftingGrid(int sx, int sy, RecipeDatabase.RecipeVariant rv, int mouseX, int mouseY) {
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "3x3 Crafting Table", sx, sy, 0xCCCCCC);
        int gridY = sy + 14;
        int cell = 24;

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int idx = row * 3 + col;
                int cx = sx + col * (cell + 2);
                int cy = gridY + row * (cell + 2);
                drawIngredientSlot(cx, cy, cell, rv.grid[idx], mouseX, mouseY);
            }
        }

        int arrowX = sx + 3 * (cell + 2) + 8;
        int outY = gridY + cell + 2;
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "->", arrowX, outY + 8, 0xFFFFFF);

        int outX = arrowX + 18;
        boolean hovOut = inRect(mouseX, mouseY, outX, outY, cell, cell);
        InventoryOverlay.drawBorderedRect(outX, outY, outX + cell, outY + cell, hovOut ? 0xFF2C3B52 : 0xFF202530, 0xFF55CCFF);
        renderItemCentered(current.getIconStack(), outX, outY, cell, rv.outputCount > 1 ? String.valueOf(rv.outputCount) : "");
        slotHits.add(new SlotHit(outX, outY, cell, current.displayName, rv.outputCount, current));
    }

    private void drawForgeGrid(int sx, int sy, RecipeDatabase.RecipeVariant rv, int mouseX, int mouseY) {
        String title = EnumChatFormatting.GOLD + "Dwarven Forge"
                + (rv.forgeTime.isEmpty() ? "" : (EnumChatFormatting.GRAY + " (" + rv.forgeTime + ")"));
        this.fontRendererObj.drawStringWithShadow(title, sx, sy, 0xFFFFFF);

        int gridY = sy + 14;
        int cell = 26;
        int cols = 4;

        for (int i = 0; i < rv.forgeInputs.size(); i++) {
            int col = i % cols;
            int row = i / cols;
            int cx = sx + col * (cell + 4);
            int cy = gridY + row * (cell + 4);
            drawIngredientSlot(cx, cy, cell, rv.forgeInputs.get(i), mouseX, mouseY);
        }

        int outY = gridY + Math.max(1, (rv.forgeInputs.size() + cols - 1) / cols) * (cell + 4) + 8;
        if (outY > panelY + panelH - 48) outY = panelY + panelH - 48;
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GOLD + "Output:", sx, outY + 8, 0xFFFFFF);
        int outX = sx + 44;
        boolean hovOut = inRect(mouseX, mouseY, outX, outY, cell, cell);
        InventoryOverlay.drawBorderedRect(outX, outY, outX + cell, outY + cell, hovOut ? 0xFF3A311E : 0xFF262116, 0xFFFFB733);
        renderItemCentered(current.getIconStack(), outX, outY, cell, rv.outputCount > 1 ? String.valueOf(rv.outputCount) : "");
        slotHits.add(new SlotHit(outX, outY, cell, current.displayName, rv.outputCount, current));
    }

    private void drawIngredientSlot(int x, int y, int size, RecipeDatabase.IngredientSlot ing, int mouseX, int mouseY) {
        RecipeDatabase.RecipeEntry linked = (ing != null) ? db.findByIngredient(ing) : null;
        boolean hov = inRect(mouseX, mouseY, x, y, size, size);
        int bg = hov ? 0xFF2E3240 : 0xFF1F1F26;
        int border = (linked != null && !linked.recipes.isEmpty())
                ? (hov ? 0xFF55FF88 : 0xFF326646)
                : 0xFF343440;
        InventoryOverlay.drawBorderedRect(x, y, x + size, y + size, bg, border);

        if (ing != null) {
            ItemStack icon = ing.getIconStack(db);
            String qty = ing.count > 1 ? String.valueOf(ing.count) : "";
            renderItemCentered(icon, x, y, size, qty);
            String name = (linked != null) ? linked.displayName : ing.displayName;
            slotHits.add(new SlotHit(x, y, size, name, ing.count, linked));
        }
    }

    private void drawUsesBody(int sx, int sy, int w, int h, int mouseX, int mouseY) {
        if (currentUses.isEmpty()) {
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + "No known recipes use this item.", sx + w / 2, sy + 44, 0xAAAAAA);
            return;
        }

        int cell = 24;
        int gap = 4;
        int cols = Math.max(1, (w - 4) / (cell + gap));
        int rows = Math.max(1, (h - 24) / (cell + gap));
        int perPage = cols * rows;
        int totalPages = Math.max(1, (currentUses.size() + perPage - 1) / perPage);
        if (usesPage >= totalPages) usesPage = totalPages - 1;
        if (usesPage < 0) usesPage = 0;

        int start = usesPage * perPage;
        int end = Math.min(currentUses.size(), start + perPage);

        for (int i = start; i < end; i++) {
            int local = i - start;
            int col = local % cols;
            int row = local / cols;
            int cx = sx + col * (cell + gap);
            int cy = sy + row * (cell + gap);

            RecipeDatabase.RecipeEntry item = currentUses.get(i);
            boolean hov = inRect(mouseX, mouseY, cx, cy, cell, cell);
            InventoryOverlay.drawBorderedRect(cx, cy, cx + cell, cy + cell, hov ? 0xFF2E3648 : 0xFF1D1D24, hov ? 0xFF55CCFF : 0xFF343440);
            renderItemCentered(item.getIconStack(), cx, cy, cell, "");
            // Small rarity dot
            drawRect(cx + cell - 4, cy + cell - 4, cx + cell - 1, cy + cell - 1, item.rarityColor);
            slotHits.add(new SlotHit(cx, cy, cell, item.displayName, 0, item));
        }

        // Uses pagination bar
        if (totalPages > 1) {
            int footY = panelY + panelH - 32;
            drawMiniBtn(sx, footY, 20, 14, "<", mouseX, mouseY);
            drawMiniBtn(sx + w - 20, footY, 20, 14, ">", mouseX, mouseY);
            this.drawCenteredString(this.fontRendererObj,
                    EnumChatFormatting.GRAY + "Page " + (usesPage + 1) + "/" + totalPages,
                    sx + w / 2, footY + 3, 0xCCCCCC);
        }
    }

    private void drawMiniBtn(int x, int y, int w, int h, String txt, int mouseX, int mouseY) {
        boolean hov = inRect(mouseX, mouseY, x, y, w, h);
        InventoryOverlay.drawBorderedRect(x, y, x + w, y + h, hov ? 0xFF353544 : 0xFF23232C, 0xFF424252);
        this.drawCenteredString(this.fontRendererObj, txt, x + w / 2, y + (h - 8) / 2, 0xFFFFFF);
    }

    private void renderItemCentered(ItemStack stack, int boxX, int boxY, int boxSize, String countText) {
        if (stack == null) return;
        int ix = boxX + (boxSize - 16) / 2;
        int iy = boxY + (boxSize - 16) / 2;
        RenderHelper.enableGUIStandardItemLighting();
        this.itemRender.renderItemAndEffectIntoGUI(stack, ix, iy);
        this.itemRender.renderItemOverlayIntoGUI(this.fontRendererObj, stack, ix, iy, countText);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0 && mouseButton != 1) return;

        int closeX = panelX + panelW - 21;
        int topBtnY = panelY + 6;
        if (mouseButton == 0 && inRect(mouseX, mouseY, closeX, topBtnY, 16, 16)) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }

        int favX = closeX - 20;
        if (mouseButton == 0 && config != null && inRect(mouseX, mouseY, favX, topBtnY, 16, 16)) {
            config.toggleFavoriteItem(current.id);
            return;
        }

        if (mouseButton == 0 && !history.isEmpty() && inRect(mouseX, mouseY, favX - 44, topBtnY, 40, 16)) {
            goBack();
            return;
        }

        if (!inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }

        // Tabs
        int tabY = panelY + 34;
        if (mouseButton == 0 && inRect(mouseX, mouseY, panelX + 10, tabY, 86, 16)) {
            showUsesTab = false;
            return;
        }
        if (mouseButton == 0 && inRect(mouseX, mouseY, panelX + 100, tabY, 86, 16)) {
            showUsesTab = true;
            return;
        }

        // Multi-recipe switcher
        if (mouseButton == 0 && !showUsesTab && current.recipes.size() > 1) {
            int swX = panelX + panelW - 76;
            if (inRect(mouseX, mouseY, swX, tabY, 16, 16)) {
                recipeVariantIdx = (recipeVariantIdx - 1 + current.recipes.size()) % current.recipes.size();
                recalcRawMaterials();
                return;
            }
            if (inRect(mouseX, mouseY, swX + 50, tabY, 16, 16)) {
                recipeVariantIdx = (recipeVariantIdx + 1) % current.recipes.size();
                recalcRawMaterials();
                return;
            }
        }

        // Uses pagination
        if (mouseButton == 0 && showUsesTab) {
            int footY = panelY + panelH - 32;
            int sx = panelX + 10;
            int w = panelW - 20;
            if (inRect(mouseX, mouseY, sx, footY, 20, 14) && usesPage > 0) {
                usesPage--;
                return;
            }
            if (inRect(mouseX, mouseY, sx + w - 20, footY, 20, 14)) {
                usesPage++;
                return;
            }
        }

        // Click on any ingredient / output / uses slot
        for (int i = 0; i < slotHits.size(); i++) {
            SlotHit hit = slotHits.get(i);
            if (hit.contains(mouseX, mouseY) && hit.linked != null) {
                if (mouseButton == 0) {
                    if (hit.linked == current && !showUsesTab) return;
                    openEntry(hit.linked, false, true);
                } else {
                    if (hit.linked == current && showUsesTab) return;
                    openEntry(hit.linked, true, true);
                }
                return;
            }
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        if (showUsesTab) {
            if (wheel > 0 && usesPage > 0) usesPage--;
            else if (wheel < 0) usesPage++;
        } else if (current.recipes.size() > 1) {
            if (wheel > 0) recipeVariantIdx = (recipeVariantIdx - 1 + current.recipes.size()) % current.recipes.size();
            else recipeVariantIdx = (recipeVariantIdx + 1) % current.recipes.size();
            recalcRawMaterials();
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }
        if (keyCode == Keyboard.KEY_BACK && !history.isEmpty()) {
            goBack();
            return;
        }
        if (keyCode == Keyboard.KEY_R) {
            showUsesTab = false;
        } else if (keyCode == Keyboard.KEY_U) {
            showUsesTab = true;
        } else if (keyCode == Keyboard.KEY_F && config != null) {
            config.toggleFavoriteItem(current.id);
        }
    }

    private void goBack() {
        HistoryEntry prev = history.remove(history.size() - 1);
        this.current = prev.entry;
        this.currentUses = db.getUsesFor(prev.entry);
        this.showUsesTab = prev.usesTab;
        if (prev.usesTab) {
            this.usesPage = prev.page;
            this.recipeVariantIdx = 0;
        } else {
            this.recipeVariantIdx = prev.page;
            this.usesPage = 0;
        }
        recalcRawMaterials();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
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

    private static boolean inRect(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
