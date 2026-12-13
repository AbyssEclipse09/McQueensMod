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
    // Cached NPC waypoint button bounds
    private int wpBtnX, wpBtnY, wpBtnW, wpBtnH;
    private RecipeDatabase.NpcOffer activeNpcOfferForBtn = null;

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
        this.showUsesTab = openUses;
        recalcRawMaterials();
    }

    private void recalcRawMaterials() {
        this.rawMaterials = db.computeBaseMaterials(current, recipeVariantIdx);
    }

    @Override
    public void initGui() {
        panelW = Math.min(368, this.width - 16);
        panelH = Math.min(226, this.height - 16);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, this.width, this.height, 0x88000000);

        // Authentic Textured NEU Recipe Frame from neu_recipe_gui.png (256x176 scaled cleanly!)
        InventoryOverlay.drawTexScaled(this.mc, InventoryOverlay.TEX_RECIPE,
                panelX, panelY, 0, 0, 256, 176, panelW, panelH, 256.0F, 256.0F);

        // Header Item Icon + Name
        renderItemCentered(current.getIconStack(), panelX + 7, panelY + 5, 20, "");
        String titleTrim = trimToWidth(current.displayName, panelW - 186);
        this.fontRendererObj.drawStringWithShadow(titleTrim, panelX + 31, panelY + 7, 0xFFFFFF);

        String meta = EnumChatFormatting.GRAY + current.rarity + " " + current.category;
        this.fontRendererObj.drawStringWithShadow(trimToWidth(meta, panelW - 186), panelX + 31, panelY + 17, 0xAAAAAA);

        // Top-right Action Buttons: [X] [★ Fav] [Pin HUD] [< Back]
        int topY = panelY + 6;
        int closeX = panelX + panelW - 22;
        boolean hovClose = inRect(mouseX, mouseY, closeX, topY, 16, 16);
        InventoryOverlay.drawBorderedRect(closeX, topY, closeX + 16, topY + 16, hovClose ? 0xFF8C2A2A : 0xFF282832, 0xFF454554);
        this.drawCenteredString(this.fontRendererObj, "X", closeX + 8, topY + 4, 0xFFFFFF);

        boolean isFav = config != null && config.isFavoriteItem(current.id);
        int favX = closeX - 20;
        boolean hovFav = inRect(mouseX, mouseY, favX, topY, 16, 16);
        InventoryOverlay.drawBorderedRect(favX, topY, favX + 16, topY + 16, hovFav ? 0xFF3A3A48 : 0xFF282832, isFav ? 0xFFFFC833 : 0xFF454554);
        InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_TOOLBAR, favX + 2, topY + 2, isFav ? 112 : 96, 44, 12, 12, 256.0F, 64.0F);

        boolean isPinned = config != null && config.isRecipePinned(current.id);
        int pinX = favX - 48;
        boolean hovPin = inRect(mouseX, mouseY, pinX, topY, 44, 16);
        InventoryOverlay.drawBorderedRect(pinX, topY, pinX + 44, topY + 16,
                isPinned ? 0xFF1F4E35 : (hovPin ? 0xFF323240 : 0xFF262630),
                isPinned ? 0xFF44EE88 : 0xFF454554);
        InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_TOOLBAR, pinX + 2, topY + 2, 128, 44, 12, 12, 256.0F, 64.0F);
        this.fontRendererObj.drawStringWithShadow(isPinned ? EnumChatFormatting.GREEN + "Pin" : EnumChatFormatting.GRAY + "Pin", pinX + 16, topY + 4, 0xFFFFFF);

        if (!history.isEmpty()) {
            int backX = pinX - 42;
            boolean hovBack = inRect(mouseX, mouseY, backX, topY, 38, 16);
            InventoryOverlay.drawBorderedRect(backX, topY, backX + 38, topY + 16, hovBack ? 0xFF343442 : 0xFF262630, 0xFF454554);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.AQUA + "< Back", backX + 19, topY + 4, 0xFFFFFF);
        }

        // Tabs Row: [Recipe (N)]  |  [Uses (M)]  + Variant Switcher (< 1/3 >)
        int tabY = panelY + 36;
        int recTabW = 86;
        int useTabW = 86;
        boolean hovRecTab = inRect(mouseX, mouseY, panelX + 12, tabY, recTabW, 16);
        boolean hovUseTab = inRect(mouseX, mouseY, panelX + 102, tabY, useTabW, 16);

        InventoryOverlay.drawBorderedRect(panelX + 12, tabY, panelX + 12 + recTabW, tabY + 16,
                !showUsesTab ? 0xFF263548 : (hovRecTab ? 0xFF25252E : 0xFF1D1D24),
                !showUsesTab ? 0xFF55CCFF : 0xFF363642);
        this.drawCenteredString(this.fontRendererObj,
                (!showUsesTab ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + "Recipe (" + current.recipes.size() + ")",
                panelX + 12 + recTabW / 2, tabY + 4, 0xFFFFFF);

        InventoryOverlay.drawBorderedRect(panelX + 102, tabY, panelX + 102 + useTabW, tabY + 16,
                showUsesTab ? 0xFF233B2C : (hovUseTab ? 0xFF25252E : 0xFF1D1D24),
                showUsesTab ? 0xFF55FF88 : 0xFF363642);
        this.drawCenteredString(this.fontRendererObj,
                (showUsesTab ? EnumChatFormatting.GREEN : EnumChatFormatting.GRAY) + "Uses (" + currentUses.size() + ")",
                panelX + 102 + useTabW / 2, tabY + 4, 0xFFFFFF);

        if (!showUsesTab && current.recipes.size() > 1) {
            int swX = panelX + panelW - 78;
            drawMiniBtn(swX, tabY, 16, 16, "<", mouseX, mouseY);
            drawMiniBtn(swX + 50, tabY, 16, 16, ">", mouseX, mouseY);
            String pg = (recipeVariantIdx + 1) + "/" + current.recipes.size();
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GRAY + pg, swX + 33, tabY + 4, 0xCCCCCC);
        }

        // Body Content
        slotHits.clear();
        activeNpcOfferForBtn = null;
        int bodyY = tabY + 24;

        if (showUsesTab) {
            drawUsesBody(panelX + 14, bodyY, panelW - 28, panelH - 78, mouseX, mouseY);
        } else {
            drawRecipeBody(panelX + 14, bodyY, mouseX, mouseY);
        }

        // Footer
        this.fontRendererObj.drawStringWithShadow(
                EnumChatFormatting.DARK_GRAY + "L-Click: Recipe  |  R-Click: Uses  |  Pin: Track on HUD  |  ESC: Return",
                panelX + 12, panelY + panelH - 13, 0x777777
        );

        // Hover Tooltip last
        for (int i = 0; i < slotHits.size(); i++) {
            SlotHit hit = slotHits.get(i);
            if (hit.contains(mouseX, mouseY)) {
                List<String> tip = new ArrayList<String>();
                tip.add(hit.displayName);
                if (hit.requiredCount > 0) {
                    tip.add(EnumChatFormatting.GRAY + "Required: " + EnumChatFormatting.YELLOW + "x" + RecipeDatabase.formatShortCount(hit.requiredCount));
                }
                if (hit.linked != null) {
                    if (!hit.linked.recipes.isEmpty()) tip.add(EnumChatFormatting.AQUA + "L-Click: View Recipe");
                    int u = db.getUsesFor(hit.linked).size();
                    if (u > 0) tip.add(EnumChatFormatting.GREEN + "R-Click: View Uses (" + u + ")");
                }
                drawHoveringText(tip, mouseX, mouseY);
                break;
            }
        }
    }

    private void drawRecipeBody(int leftX, int bodyY, int mouseX, int mouseY) {
        if (current.recipes.isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.YELLOW + "Item Lore & Info", leftX, bodyY + 2, 0xFFFFFF);
            int ly = bodyY + 16;
            int maxLines = Math.min(current.lore.size(), 9);
            for (int i = 0; i < maxLines; i++) {
                this.fontRendererObj.drawStringWithShadow(trimToWidth(current.lore.get(i), 156), leftX, ly, 0xCCCCCC);
                ly += 11;
            }
        } else {
            RecipeDatabase.RecipeVariant rv = current.recipes.get(Math.max(0, Math.min(recipeVariantIdx, current.recipes.size() - 1)));
            if (rv.type == RecipeDatabase.RecipeType.CRAFTING) {
                drawTexturedCraftingGrid(leftX, bodyY, rv, mouseX, mouseY);
            } else if (rv.type == RecipeDatabase.RecipeType.FORGE) {
                drawTexturedForgeGrid(leftX, bodyY, rv, mouseX, mouseY);
            } else if (rv.type == RecipeDatabase.RecipeType.NPC_SHOP) {
                drawTexturedNpcShop(leftX, bodyY, rv, mouseX, mouseY);
            } else if (rv.type == RecipeDatabase.RecipeType.MOB_DROP) {
                drawMobDropsSection(leftX, bodyY, rv);
            }
        }

        // Right Column: Item Details + Total Base Materials
        int rightX = panelX + (int) (panelW * 0.545F) + 4;
        int rightW = (panelX + panelW - 14) - rightX;

        int ty = bodyY + 2;
        if (!current.lore.isEmpty() && !current.recipes.isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "Item Info", rightX, ty, 0xFFFFFF);
            ty += 11;
            int maxLore = Math.min(current.lore.size(), 3);
            for (int i = 0; i < maxLore; i++) {
                this.fontRendererObj.drawStringWithShadow(trimToWidth(current.lore.get(i), rightW), rightX, ty, 0xCCCCCC);
                ty += 10;
            }
            ty += 4;
        }

        if (rawMaterials != null && !rawMaterials.isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GOLD + "Total Base Materials", rightX, ty, 0xFFFFFF);
            ty += 11;
            int maxY = panelY + panelH - 28;
            int shown = 0;
            for (Map.Entry<String, Integer> m : rawMaterials.entrySet()) {
                if (ty > maxY) {
                    this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "+ " + (rawMaterials.size() - shown) + " more...", rightX, ty - 2, 0x999999);
                    break;
                }
                String line = EnumChatFormatting.YELLOW + "" + m.getValue() + "x " + EnumChatFormatting.WHITE + m.getKey();
                this.fontRendererObj.drawStringWithShadow(trimToWidth(line, rightW), rightX, ty, 0xFFFFFF);
                ty += 10;
                shown++;
            }
        } else if (!currentUses.isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GREEN + "Used in " + currentUses.size() + " recipes!", rightX, ty, 0xFFFFFF);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Tap the 'Uses' tab above", rightX, ty + 12, 0xAAAAAA);
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "to browse all upgrades.", rightX, ty + 22, 0xAAAAAA);
        }
    }

    private void drawTexturedCraftingGrid(int sx, int sy, RecipeDatabase.RecipeVariant rv, int mouseX, int mouseY) {
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "3x3 Crafting Table", sx, sy, 0xFFFFFF);
        int gx = sx + 4;
        int gy = sy + 16;

        // Draw crisp textured 3x3 grid + arrow + output frame straight from neu_recipe_gui.png!
        InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_RECIPE, gx, gy, 0, 178, 128, 76, 256.0F, 256.0F);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int idx = row * 3 + col;
                int cx = gx + 4 + col * 22;
                int cy = gy + 6 + row * 22;
                drawSlotOverlay(cx, cy, 20, rv.grid[idx], mouseX, mouseY);
            }
        }

        int outX = gx + 100;
        int outY = gy + 28;
        renderItemCentered(current.getIconStack(), outX, outY, 20, rv.outputCount > 1 ? RecipeDatabase.formatShortCount(rv.outputCount) : "");
        slotHits.add(new SlotHit(outX, outY, 20, current.displayName, rv.outputCount, current));
    }

    private void drawTexturedForgeGrid(int sx, int sy, RecipeDatabase.RecipeVariant rv, int mouseX, int mouseY) {
        String adjTime = rv.getAdjustedForgeTime(config);
        String qfTag = (config != null && config.quickForgeLevel > 0 && rv.forgeDurationSeconds > 0)
                ? (EnumChatFormatting.GREEN + " (QF " + config.quickForgeLevel + ": " + adjTime + ")")
                : (adjTime.isEmpty() ? "" : (EnumChatFormatting.GRAY + " (" + adjTime + ")"));
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GOLD + "Dwarven Forge" + qfTag, sx, sy, 0xFFFFFF);

        int gridY = sy + 16;
        int cell = 22;
        int cols = 4;
        for (int i = 0; i < rv.forgeInputs.size(); i++) {
            int col = i % cols;
            int row = i / cols;
            int cx = sx + col * (cell + 4);
            int cy = gridY + row * (cell + 4);
            InventoryOverlay.drawTexScaled(this.mc, InventoryOverlay.TEX_RECIPE, cx, cy, 4, 184, 20, 20, cell, cell, 256.0F, 256.0F);
            drawSlotOverlay(cx, cy, cell, rv.forgeInputs.get(i), mouseX, mouseY);
        }

        int outY = gridY + Math.max(1, (rv.forgeInputs.size() + cols - 1) / cols) * (cell + 4) + 8;
        if (outY > panelY + panelH - 48) outY = panelY + panelH - 48;

        // Textured Golden Forge Arrow + Molten Output Frame
        InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_RECIPE, sx + 12, outY + 5, 164, 184, 22, 16, 256.0F, 256.0F);
        InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_RECIPE, sx + 42, outY, 134, 178, 26, 26, 256.0F, 256.0F);
        renderItemCentered(current.getIconStack(), sx + 45, outY + 3, 20, rv.outputCount > 1 ? RecipeDatabase.formatShortCount(rv.outputCount) : "");
        slotHits.add(new SlotHit(sx + 45, outY + 3, 20, current.displayName, rv.outputCount, current));
    }

    private void drawTexturedNpcShop(int sx, int sy, RecipeDatabase.RecipeVariant rv, int mouseX, int mouseY) {
        RecipeDatabase.NpcOffer offer = rv.npcOffer;
        if (offer == null) return;

        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GREEN + "NPC Shop: " + EnumChatFormatting.WHITE + offer.npcName, sx, sy, 0xFFFFFF);
        String loc = EnumChatFormatting.GRAY + offer.island
                + (offer.hasCoords ? (" (" + offer.x + ", " + offer.y + ", " + offer.z + ")") : "");
        this.fontRendererObj.drawStringWithShadow(trimToWidth(loc, 164), sx, sy + 11, 0xAAAAAA);

        // Cost slots
        int gy = sy + 26;
        int cell = 22;
        for (int i = 0; i < offer.costs.size() && i < 4; i++) {
            int cx = sx + i * (cell + 4);
            InventoryOverlay.drawTexScaled(this.mc, InventoryOverlay.TEX_RECIPE, cx, gy, 4, 184, 20, 20, cell, cell, 256.0F, 256.0F);
            drawSlotOverlay(cx, gy, cell, offer.costs.get(i), mouseX, mouseY);
        }

        // Textured Emerald Output Frame
        int outY = gy + 30;
        InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_RECIPE, sx + 12, outY + 5, 72, 208, 22, 16, 256.0F, 256.0F);
        InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_RECIPE, sx + 42, outY, 134, 208, 26, 26, 256.0F, 256.0F);
        renderItemCentered(current.getIconStack(), sx + 45, outY + 3, 20, offer.outputCount > 1 ? RecipeDatabase.formatShortCount(offer.outputCount) : "");
        slotHits.add(new SlotHit(sx + 45, outY + 3, 20, current.displayName, offer.outputCount, current));

        // 1-Tap Set NPC Waypoint Button (if NPC has X/Y/Z coords!)
        if (offer.hasCoords) {
            activeNpcOfferForBtn = offer;
            wpBtnX = sx;
            wpBtnY = outY + 32;
            wpBtnW = 128;
            wpBtnH = 17;
            boolean hov = inRect(mouseX, mouseY, wpBtnX, wpBtnY, wpBtnW, wpBtnH);
            InventoryOverlay.drawBorderedRect(wpBtnX, wpBtnY, wpBtnX + wpBtnW, wpBtnY + wpBtnH,
                    hov ? 0xFF285C42 : 0xFF1E4432, hov ? 0xFF55FF99 : 0xFF3A8A5E);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.GREEN + "Set Waypoint to NPC", wpBtnX + wpBtnW / 2, wpBtnY + 4, 0xFFFFFF);
        }
    }

    private void drawMobDropsSection(int sx, int sy, RecipeDatabase.RecipeVariant rv) {
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.RED + "Mob Drops (" + rv.mobDrops.size() + ")", sx, sy, 0xFFFFFF);

        // Textured Crimson Drop Icon Header
        InventoryOverlay.drawTex(this.mc, InventoryOverlay.TEX_RECIPE, sx, sy + 14, 164, 208, 26, 26, 256.0F, 256.0F);
        renderItemCentered(current.getIconStack(), sx + 3, sy + 17, 20, "");

        int ly = sy + 46;
        int max = Math.min(rv.mobDrops.size(), 5);
        for (int i = 0; i < max; i++) {
            RecipeDatabase.DropSource ds = rv.mobDrops.get(i);
            String lvl = ds.mobLevel > 0 ? (EnumChatFormatting.GRAY + "[Lv" + ds.mobLevel + "] ") : "";
            String chance = ds.chance.isEmpty() ? "" : (EnumChatFormatting.GOLD + " (" + ds.chance + ")");
            this.fontRendererObj.drawStringWithShadow(trimToWidth(lvl + EnumChatFormatting.WHITE + ds.mobName + chance, 160), sx, ly, 0xFFFFFF);
            ly += 10;
            if (!ds.extraNote.isEmpty()) {
                this.fontRendererObj.drawStringWithShadow(trimToWidth(EnumChatFormatting.GRAY + "  " + ds.extraNote, 160), sx, ly, 0xAAAAAA);
                ly += 10;
            }
        }
    }

    private void drawSlotOverlay(int x, int y, int size, RecipeDatabase.IngredientSlot ing, int mouseX, int mouseY) {
        if (ing == null) return;
        RecipeDatabase.RecipeEntry linked = db.findByIngredient(ing);
        boolean hov = inRect(mouseX, mouseY, x, y, size, size);
        if (hov) {
            drawRect(x + 1, y + 1, x + size - 1, y + size - 1, 0x4455CCFF);
        } else if (linked != null && !linked.recipes.isEmpty()) {
            drawRect(x + size - 3, y + 1, x + size - 1, y + 3, 0xFF55FF88);
        }
        ItemStack icon = ing.getIconStack(db);
        String qty = ing.count > 1 ? RecipeDatabase.formatShortCount(ing.count) : "";
        renderItemCentered(icon, x, y, size, qty);
        String name = (linked != null) ? linked.displayName : ing.displayName;
        slotHits.add(new SlotHit(x, y, size, name, ing.count, linked));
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
            drawRect(cx + cell - 4, cy + cell - 4, cx + cell - 1, cy + cell - 1, item.rarityColor);
            slotHits.add(new SlotHit(cx, cy, cell, item.displayName, 0, item));
        }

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
        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.enableGUIStandardItemLighting();
        this.itemRender.renderItemAndEffectIntoGUI(stack, ix, iy);
        this.itemRender.renderItemOverlayIntoGUI(this.fontRendererObj, stack, ix, iy, countText);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.disableLighting();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0 && mouseButton != 1) return;

        int topY = panelY + 6;
        int closeX = panelX + panelW - 22;
        if (mouseButton == 0 && inRect(mouseX, mouseY, closeX, topY, 16, 16)) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }

        int favX = closeX - 20;
        if (mouseButton == 0 && config != null && inRect(mouseX, mouseY, favX, topY, 16, 16)) {
            config.toggleFavoriteItem(current.id);
            return;
        }

        int pinX = favX - 48;
        if (mouseButton == 0 && config != null && inRect(mouseX, mouseY, pinX, topY, 44, 16)) {
            if (config.isRecipePinned(current.id)) {
                config.clearPinnedRecipe();
                CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Unpinned recipe from HUD.");
            } else {
                config.setPinnedRecipe(current.id, recipeVariantIdx);
                CompassTracker.sendChat(EnumChatFormatting.GREEN + "Pinned " + current.displayName + EnumChatFormatting.GREEN + " to HUD!");
            }
            return;
        }

        if (mouseButton == 0 && !history.isEmpty() && inRect(mouseX, mouseY, pinX - 42, topY, 38, 16)) {
            goBack();
            return;
        }

        if (!inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }

        // NPC Waypoint 1-Tap Button
        if (mouseButton == 0 && activeNpcOfferForBtn != null && inRect(mouseX, mouseY, wpBtnX, wpBtnY, wpBtnW, wpBtnH)) {
            McQueensMod.setNpcWaypoint(
                    activeNpcOfferForBtn.npcName,
                    activeNpcOfferForBtn.island,
                    activeNpcOfferForBtn.x,
                    activeNpcOfferForBtn.y,
                    activeNpcOfferForBtn.z
            );
            this.mc.displayGuiScreen(null);
            return;
        }

        // Mode Tabs
        int tabY = panelY + 36;
        if (mouseButton == 0 && inRect(mouseX, mouseY, panelX + 12, tabY, 86, 16)) {
            showUsesTab = false;
            return;
        }
        if (mouseButton == 0 && inRect(mouseX, mouseY, panelX + 102, tabY, 86, 16)) {
            showUsesTab = true;
            return;
        }

        // Multi-recipe switcher
        if (mouseButton == 0 && !showUsesTab && current.recipes.size() > 1) {
            int swX = panelX + panelW - 78;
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
            int sx = panelX + 14;
            int w = panelW - 28;
            if (inRect(mouseX, mouseY, sx, footY, 20, 14) && usesPage > 0) { usesPage--; return; }
            if (inRect(mouseX, mouseY, sx + w - 20, footY, 20, 14)) { usesPage++; return; }
        }

        // Click any ingredient / output / uses slot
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
        if (keyCode == Keyboard.KEY_ESCAPE) { this.mc.displayGuiScreen(parentScreen); return; }
        if (keyCode == Keyboard.KEY_BACK && !history.isEmpty()) { goBack(); return; }
        if (keyCode == Keyboard.KEY_R) showUsesTab = false;
        else if (keyCode == Keyboard.KEY_U) showUsesTab = true;
        else if (keyCode == Keyboard.KEY_F && config != null) config.toggleFavoriteItem(current.id);
    }

    private void goBack() {
        HistoryEntry prev = history.remove(history.size() - 1);
        this.current = prev.entry;
        this.currentUses = db.getUsesFor(prev.entry);
        this.showUsesTab = prev.usesTab;
        if (prev.usesTab) { this.usesPage = prev.page; this.recipeVariantIdx = 0; }
        else { this.recipeVariantIdx = prev.page; this.usesPage = 0; }
        recalcRawMaterials();
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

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
