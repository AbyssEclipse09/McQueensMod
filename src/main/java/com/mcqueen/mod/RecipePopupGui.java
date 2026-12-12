package com.mcqueen.mod;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class RecipePopupGui extends GuiScreen {

    private static class ClickSlot {
        final int x, y, size;
        final RecipeDatabase.IngredientSlot ingredient;
        final RecipeDatabase.RecipeEntry linked;

        ClickSlot(int x, int y, int size, RecipeDatabase.IngredientSlot ingredient, RecipeDatabase.RecipeEntry linked) {
            this.x = x;
            this.y = y;
            this.size = size;
            this.ingredient = ingredient;
            this.linked = linked;
        }

        boolean contains(int mx, int my) {
            return mx >= x && mx < x + size && my >= y && my < y + size;
        }
    }

    private final GuiScreen parentScreen;
    private final RecipeDatabase db;
    private final List<RecipeDatabase.RecipeEntry> history = new ArrayList<RecipeDatabase.RecipeEntry>();
    private final List<ClickSlot> clickSlots = new ArrayList<ClickSlot>();

    private RecipeDatabase.RecipeEntry current;
    private Map<String, Integer> rawMaterials;

    // Layout bounds
    private int panelX, panelY, panelW, panelH;

    public RecipePopupGui(GuiScreen parentScreen, RecipeDatabase db, RecipeDatabase.RecipeEntry entry) {
        this.parentScreen = parentScreen;
        this.db = db;
        setCurrentEntry(entry, false);
    }

    private void setCurrentEntry(RecipeDatabase.RecipeEntry entry, boolean pushHistory) {
        if (pushHistory && this.current != null) {
            history.add(this.current);
        }
        this.current = entry;
        this.rawMaterials = db.computeBaseMaterials(entry);
    }

    @Override
    public void initGui() {
        panelW = Math.min(340, this.width - 24);
        panelH = Math.min(214, this.height - 24);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        // Subtle dark backdrop
        drawRect(0, 0, this.width, this.height, 0x88000000);

        // NEU-style dark panel with accent border
        drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xF011141E, 0xFF34415A);
        // Header strip
        drawRect(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 26, 0xFF181E2E);
        drawRect(panelX + 1, panelY + 26, panelX + panelW - 1, panelY + 27, 0xFF2B88C6);

        // Title icon + display name
        RenderHelper.enableGUIStandardItemLighting();
        this.itemRender.renderItemAndEffectIntoGUI(current.getIconStack(), panelX + 7, panelY + 5);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();

        this.fontRendererObj.drawStringWithShadow(current.displayName, panelX + 28, panelY + 6, 0xFFFFFF);

        String subHeader = EnumChatFormatting.GRAY + current.category + " | "
                + (current.type == RecipeDatabase.RecipeType.FORGE
                ? (EnumChatFormatting.GOLD + "Dwarven Forge" + (current.forgeTime.isEmpty() ? "" : " (" + current.forgeTime + ")"))
                : (current.type == RecipeDatabase.RecipeType.CRAFTING ? (EnumChatFormatting.AQUA + "Crafting Table") : (EnumChatFormatting.YELLOW + "Item Info")));
        this.fontRendererObj.drawStringWithShadow(subHeader, panelX + 28, panelY + 16, 0xAAAAAA);

        // Top-right Close [X] and [< Back] buttons
        int closeX = panelX + panelW - 22;
        int closeY = panelY + 5;
        boolean hoverClose = inRect(mouseX, mouseY, closeX, closeY, 16, 16);
        drawBorderedRect(closeX, closeY, closeX + 16, closeY + 16, hoverClose ? 0xFF992626 : 0xFF252D40, 0xFF44526E);
        this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.WHITE + "X", closeX + 8, closeY + 4, 0xFFFFFF);

        if (!history.isEmpty()) {
            int backX = closeX - 44;
            boolean hoverBack = inRect(mouseX, mouseY, backX, closeY, 40, 16);
            drawBorderedRect(backX, closeY, backX + 40, closeY + 16, hoverBack ? 0xFF2A486B : 0xFF252D40, 0xFF44526E);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.AQUA + "< Back", backX + 20, closeY + 4, 0xFFFFFF);
        }

        // Build and draw recipe slots on the left side
        clickSlots.clear();
        int leftX = panelX + 12;
        int bodyY = panelY + 36;

        if (current.type == RecipeDatabase.RecipeType.CRAFTING) {
            drawCraftingSection(leftX, bodyY, mouseX, mouseY);
        } else if (current.type == RecipeDatabase.RecipeType.FORGE) {
            drawForgeSection(leftX, bodyY, mouseX, mouseY);
        } else {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.YELLOW + "Source / Notes:", leftX, bodyY + 4, 0xFFFFFF);
            int ly = bodyY + 18;
            for (String line : current.lore) {
                this.fontRendererObj.drawStringWithShadow(trimToWidth(line, 150), leftX, ly, 0xDDDDDD);
                ly += 11;
            }
        }

        // Right side: Info + Raw Material Breakdown
        int rightX = panelX + 168;
        int rightW = panelW - 178;
        drawBorderedRect(rightX, bodyY, rightX + rightW, panelY + panelH - 12, 0xAA161B28, 0xFF2A3449);

        int ty = bodyY + 6;
        if (!current.lore.isEmpty() && current.type != RecipeDatabase.RecipeType.INFO) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "Details", rightX + 6, ty, 0xFFFFFF);
            ty += 11;
            int maxLore = Math.min(current.lore.size(), 3);
            for (int i = 0; i < maxLore; i++) {
                this.fontRendererObj.drawStringWithShadow(trimToWidth(current.lore.get(i), rightW - 12), rightX + 6, ty, 0xCCCCCC);
                ty += 10;
            }
            ty += 4;
        }

        if (!rawMaterials.isEmpty()) {
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GOLD + "Total Base Materials", rightX + 6, ty, 0xFFFFFF);
            ty += 11;
            int maxY = panelY + panelH - 22;
            int shown = 0;
            for (Map.Entry<String, Integer> entry : rawMaterials.entrySet()) {
                if (ty > maxY) {
                    int remaining = rawMaterials.size() - shown;
                    this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "+ " + remaining + " more...", rightX + 6, ty - 2, 0xAAAAAA);
                    break;
                }
                String line = EnumChatFormatting.YELLOW + "" + entry.getValue() + "x " + EnumChatFormatting.WHITE + entry.getKey();
                this.fontRendererObj.drawStringWithShadow(trimToWidth(line, rightW - 12), rightX + 6, ty, 0xFFFFFF);
                ty += 10;
                shown++;
            }
        }

        // Footer hint
        this.fontRendererObj.drawStringWithShadow(
                EnumChatFormatting.DARK_GRAY + "Click any ingredient to view its recipe  |  ESC to return",
                panelX + 10, panelY + panelH - 11, 0x888888
        );

        // Draw hovered ingredient tooltip last (on top)
        for (ClickSlot cs : clickSlots) {
            if (cs.contains(mouseX, mouseY)) {
                List<String> tip = new ArrayList<String>();
                tip.add(cs.ingredient.displayName);
                tip.add(EnumChatFormatting.GRAY + "Required: " + EnumChatFormatting.YELLOW + "x" + cs.ingredient.count);
                if (cs.linked != null) {
                    tip.add(EnumChatFormatting.GREEN + "Click to open recipe");
                }
                drawHoveringText(tip, mouseX, mouseY);
                break;
            }
        }
    }

    private void drawCraftingSection(int sx, int sy, int mouseX, int mouseY) {
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "3x3 Crafting Grid", sx, sy, 0xCCCCCC);
        int gridY = sy + 14;
        int cell = 24;

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int idx = row * 3 + col;
                int cx = sx + col * (cell + 2);
                int cy = gridY + row * (cell + 2);
                RecipeDatabase.IngredientSlot ing = current.grid[idx];
                drawRecipeSlot(cx, cy, cell, ing, mouseX, mouseY);
            }
        }

        // Arrow + Output slot
        int arrowX = sx + 3 * (cell + 2) + 8;
        int outY = gridY + cell + 2;
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "->", arrowX, outY + 8, 0xFFFFFF);

        int outX = arrowX + 18;
        drawBorderedRect(outX, outY, outX + cell, outY + cell, 0xFF1F2A3E, 0xFF4AA8FF);
        renderItemCentered(current.getIconStack(), outX, outY, cell, "");
    }

    private void drawForgeSection(int sx, int sy, int mouseX, int mouseY) {
        String title = EnumChatFormatting.GOLD + "Forge Ingredients"
                + (current.forgeTime.isEmpty() ? "" : (EnumChatFormatting.GRAY + " (" + current.forgeTime + ")"));
        this.fontRendererObj.drawStringWithShadow(title, sx, sy, 0xFFFFFF);

        int gridY = sy + 14;
        int cell = 26;
        int cols = 4;

        for (int i = 0; i < current.forgeInputs.size(); i++) {
            int col = i % cols;
            int row = i / cols;
            int cx = sx + col * (cell + 4);
            int cy = gridY + row * (cell + 4);
            drawRecipeSlot(cx, cy, cell, current.forgeInputs.get(i), mouseX, mouseY);
        }

        int outY = gridY + ((current.forgeInputs.size() + cols - 1) / cols) * (cell + 4) + 10;
        if (outY > panelY + panelH - 46) outY = panelY + panelH - 46;
        this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GOLD + "Output:", sx, outY + 8, 0xFFFFFF);
        drawBorderedRect(sx + 44, outY, sx + 44 + cell, outY + cell, 0xFF282216, 0xFFFFB733);
        renderItemCentered(current.getIconStack(), sx + 44, outY, cell, "");
    }

    private void drawRecipeSlot(int x, int y, int size, RecipeDatabase.IngredientSlot ing, int mouseX, int mouseY) {
        RecipeDatabase.RecipeEntry linked = (ing != null) ? db.findByIngredient(ing) : null;
        boolean hovered = inRect(mouseX, mouseY, x, y, size, size);
        int bg = hovered ? 0xFF2B3852 : 0xFF1A2030;
        int border = (linked != null) ? (hovered ? 0xFF55FF88 : 0xFF2E6B47) : 0xFF313B52;
        drawBorderedRect(x, y, x + size, y + size, bg, border);

        if (ing != null) {
            ItemStack icon = (linked != null) ? linked.getIconStack() : ing.getIconStack();
            String qty = ing.count > 1 ? String.valueOf(ing.count) : "";
            renderItemCentered(icon, x, y, size, qty);
            clickSlots.add(new ClickSlot(x, y, size, ing, linked));
        }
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
        if (mouseButton != 0) return;

        // Close [X]
        int closeX = panelX + panelW - 22;
        int closeY = panelY + 5;
        if (inRect(mouseX, mouseY, closeX, closeY, 16, 16)) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }

        // [< Back]
        if (!history.isEmpty() && inRect(mouseX, mouseY, closeX - 44, closeY, 40, 16)) {
            RecipeDatabase.RecipeEntry prev = history.remove(history.size() - 1);
            setCurrentEntry(prev, false);
            return;
        }

        // Click outside panel -> return to inventory
        if (!inRect(mouseX, mouseY, panelX, panelY, panelW, panelH)) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }

        // Click on craftable ingredient -> drill down into its recipe
        for (ClickSlot cs : clickSlots) {
            if (cs.contains(mouseX, mouseY) && cs.linked != null) {
                setCurrentEntry(cs.linked, true);
                return;
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(parentScreen);
            return;
        }
        if (keyCode == Keyboard.KEY_BACK && !history.isEmpty()) {
            RecipeDatabase.RecipeEntry prev = history.remove(history.size() - 1);
            setCurrentEntry(prev, false);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private String trimToWidth(String text, int maxW) {
        if (text == null) return "";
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

    private static void drawBorderedRect(int x1, int y1, int x2, int y2, int bg, int border) {
        drawRect(x1, y1, x2, y2, bg);
        drawRect(x1, y1, x2, y1 + 1, border);
        drawRect(x1, y2 - 1, x2, y2, border);
        drawRect(x1, y1, x1 + 1, y2, border);
        drawRect(x2 - 1, y1, x2, y2, border);
    }
}