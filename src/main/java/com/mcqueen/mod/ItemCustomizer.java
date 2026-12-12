package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ItemCustomizer {

    private static final Pattern ENCHANT_TOKEN = Pattern.compile("^([A-Za-z'\\- ]+?)\\s+([IVX]+|\\d+)$");

    private static final Set<String> ULTIMATE_ENCHANTS = new HashSet<String>();
    private static final Map<String, Integer> MAX_ENCHANT_LEVELS = new HashMap<String, Integer>();

    static {
        String[] ults = {
                "ultimate wise", "soul eater", "legion", "chimera", "swarm", "wisdom",
                "last stand", "bank", "combo", "rend", "fatal tempo", "inferno",
                "duplex", "one for all", "flowstate", "refrigerate", "flash",
                "bobbin' time", "habanero tactics", "no pain no gain", "ultimate jerry", "the one"
        };
        for (String u : ults) ULTIMATE_ENCHANTS.add(u);

        // Key SkyBlock maxed enchantment tiers
        MAX_ENCHANT_LEVELS.put("pristine", 5);
        MAX_ENCHANT_LEVELS.put("fortune", 4);
        MAX_ENCHANT_LEVELS.put("efficiency", 10);
        MAX_ENCHANT_LEVELS.put("compact", 10);
        MAX_ENCHANT_LEVELS.put("cultivating", 10);
        MAX_ENCHANT_LEVELS.put("expertise", 10);
        MAX_ENCHANT_LEVELS.put("champion", 10);
        MAX_ENCHANT_LEVELS.put("hecatomb", 10);
        MAX_ENCHANT_LEVELS.put("sharpness", 7);
        MAX_ENCHANT_LEVELS.put("smite", 7);
        MAX_ENCHANT_LEVELS.put("bane of arthropods", 7);
        MAX_ENCHANT_LEVELS.put("critical", 7);
        MAX_ENCHANT_LEVELS.put("giant killer", 7);
        MAX_ENCHANT_LEVELS.put("titan killer", 7);
        MAX_ENCHANT_LEVELS.put("power", 7);
        MAX_ENCHANT_LEVELS.put("overload", 5);
        MAX_ENCHANT_LEVELS.put("looting", 5);
        MAX_ENCHANT_LEVELS.put("luck", 7);
        MAX_ENCHANT_LEVELS.put("scavenger", 5);
        MAX_ENCHANT_LEVELS.put("growth", 7);
        MAX_ENCHANT_LEVELS.put("protection", 7);
        MAX_ENCHANT_LEVELS.put("rejuvenate", 5);
        MAX_ENCHANT_LEVELS.put("respite", 5);
        MAX_ENCHANT_LEVELS.put("first strike", 5);
        MAX_ENCHANT_LEVELS.put("triple-strike", 5);
        MAX_ENCHANT_LEVELS.put("syphon", 5);
        MAX_ENCHANT_LEVELS.put("vampirism", 6);
        MAX_ENCHANT_LEVELS.put("execute", 6);
        MAX_ENCHANT_LEVELS.put("prosecute", 6);
        MAX_ENCHANT_LEVELS.put("ender slayer", 7);
        MAX_ENCHANT_LEVELS.put("dragon hunter", 5);
        MAX_ENCHANT_LEVELS.put("vicious", 5);
        MAX_ENCHANT_LEVELS.put("smoldering", 5);
        MAX_ENCHANT_LEVELS.put("mana vampire", 10);
        MAX_ENCHANT_LEVELS.put("ferocious mana", 10);
        MAX_ENCHANT_LEVELS.put("strong mana", 10);
    }

    private final McQueenConfig config;

    public ItemCustomizer(McQueenConfig config) {
        this.config = config;
    }

    public static String getItemKey(ItemStack stack) {
        if (stack == null) return null;
        if (stack.hasTagCompound()) {
            NBTTagCompound root = stack.getTagCompound();
            if (root != null && root.hasKey("ExtraAttributes", 10)) {
                NBTTagCompound ea = root.getCompoundTag("ExtraAttributes");
                if (ea.hasKey("uuid", 8)) {
                    String uuid = ea.getString("uuid");
                    if (uuid != null && !uuid.trim().isEmpty()) {
                        return "uuid:" + uuid.trim();
                    }
                }
            }
        }
        String clean = CrystalState.stripClean(stack.getDisplayName());
        if (clean == null || clean.isEmpty()) return null;
        return "name:" + clean;
    }

    @SubscribeEvent
    public void onItemTooltip(ItemTooltipEvent event) {
        if (!config.enabled || event.itemStack == null || event.toolTip == null || event.toolTip.isEmpty()) return;

        // 1. Item Customizer (client-side custom name + subtitle note)
        if (config.customizerEnabled) {
            String key = getItemKey(event.itemStack);
            if (key != null) {
                McQueenConfig.CustomItemData data = config.customItems.get(key);
                if (data != null) {
                    if (data.customName != null && !data.customName.trim().isEmpty()) {
                        event.toolTip.set(0, translateColors(data.customName));
                    }
                    if (data.note != null && !data.note.trim().isEmpty()) {
                        event.toolTip.add(1, translateColors(data.note));
                    }
                }
            }
        }

        // 2. Custom Enchant Colors
        if (config.enchantColorsEnabled && event.toolTip.size() > 1) {
            recolorEnchantTooltip(event.toolTip);
        }
    }

    private void recolorEnchantTooltip(List<String> lines) {
        String ultColor = config.getUltimateColorCode();
        String maxColor = config.getMaxedColorCode();

        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line == null || line.trim().isEmpty()) continue;
            // Skip stat lines & rarity/description lines quickly
            String stripped = line.replaceAll("§.", "").trim();
            if (stripped.isEmpty() || stripped.contains(":") || stripped.length() > 85) continue;

            // SkyBlock enchant lines contain comma-separated "Enchant Name Roman" or single enchant
            String[] segments = stripped.split(",");
            boolean anyChanged = false;
            StringBuilder rebuilt = new StringBuilder();

            for (int s = 0; s < segments.length; s++) {
                String seg = segments[s].trim();
                Matcher m = ENCHANT_TOKEN.matcher(seg);
                if (!m.matches()) {
                    anyChanged = false;
                    break;
                }
                String enchName = m.group(1).trim();
                String lvlStr = m.group(2).trim();
                int lvl = parseRomanOrInt(lvlStr);
                if (lvl <= 0) {
                    anyChanged = false;
                    break;
                }

                String lowName = enchName.toLowerCase(Locale.US);
                String chosenColor = null;

                // Priority 1: User custom rules (format: "name:minLevel:colorCode")
                String customCol = matchCustomRule(lowName, lvl);
                if (customCol != null) {
                    chosenColor = customCol;
                    anyChanged = true;
                } else if (config.highlightUltimateEnchants && ULTIMATE_ENCHANTS.contains(lowName)) {
                    chosenColor = ultColor;
                    anyChanged = true;
                } else if (config.highlightMaxedEnchants) {
                    Integer maxReq = MAX_ENCHANT_LEVELS.get(lowName);
                    if ((maxReq != null && lvl >= maxReq) || (maxReq == null && lvl >= 6)) {
                        chosenColor = maxColor;
                        anyChanged = true;
                    }
                }

                if (s > 0) rebuilt.append("§9, ");
                if (chosenColor != null) {
                    rebuilt.append(chosenColor).append(enchName).append(" ").append(lvlStr).append("§r");
                } else {
                    rebuilt.append("§9").append(enchName).append(" ").append(lvlStr);
                }
            }

            if (anyChanged) {
                lines.set(i, rebuilt.toString());
            }
        }
    }

    private String matchCustomRule(String lowName, int level) {
        for (int i = 0; i < config.customEnchantRules.size(); i++) {
            String rule = config.customEnchantRules.get(i);
            if (rule == null) continue;
            String[] parts = rule.split(":");
            if (parts.length >= 3) {
                String rName = parts[0].trim().toLowerCase(Locale.US);
                if (!rName.isEmpty() && lowName.equals(rName)) {
                    try {
                        int minLvl = Integer.parseInt(parts[1].trim());
                        if (level >= minLvl) {
                            return translateColors(parts[2].trim());
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static int parseRomanOrInt(String s) {
        if (s == null || s.isEmpty()) return 0;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ignored) {
        }
        String r = s.toUpperCase(Locale.US);
        if (r.equals("I")) return 1;
        if (r.equals("II")) return 2;
        if (r.equals("III")) return 3;
        if (r.equals("IV")) return 4;
        if (r.equals("V")) return 5;
        if (r.equals("VI")) return 6;
        if (r.equals("VII")) return 7;
        if (r.equals("VIII")) return 8;
        if (r.equals("IX")) return 9;
        if (r.equals("X")) return 10;
        return 0;
    }

    public static String translateColors(String text) {
        if (text == null) return "";
        return text.replace('&', '\u00a7');
    }

    // --- Live Preview GUI for /mq customize ---

    public static class CustomizerGui extends GuiScreen {

        private static final String[] COLOR_CODES = {
                "&c", "&6", "&e", "&a", "&b", "&9", "&d", "&5", "&f", "&7", "&l", "&o", "&r"
        };

        private final GuiScreen parentScreen;
        private final McQueenConfig config;
        private final ItemStack heldStack;
        private final String itemKey;

        private GuiTextField nameField;
        private GuiTextField noteField;

        private int panelX, panelY, panelW, panelH;

        public CustomizerGui(GuiScreen parentScreen, McQueenConfig config, ItemStack heldStack) {
            this.parentScreen = parentScreen;
            this.config = config;
            this.heldStack = heldStack;
            this.itemKey = getItemKey(heldStack);
        }

        @Override
        public void initGui() {
            Keyboard.enableRepeatEvents(true);
            panelW = Math.min(310, this.width - 20);
            panelH = 192;
            panelX = (this.width - panelW) / 2;
            panelY = (this.height - panelH) / 2;

            McQueenConfig.CustomItemData existing = (itemKey != null) ? config.customItems.get(itemKey) : null;
            String initName = (existing != null && existing.customName != null && !existing.customName.isEmpty())
                    ? existing.customName.replace('\u00a7', '&')
                    : (heldStack != null ? heldStack.getDisplayName().replace('\u00a7', '&') : "");
            String initNote = (existing != null && existing.note != null) ? existing.note.replace('\u00a7', '&') : "";

            nameField = new GuiTextField(9501, this.fontRendererObj, panelX + 12, panelY + 62, panelW - 24, 16);
            nameField.setMaxStringLength(80);
            nameField.setText(initName);
            nameField.setFocused(true);

            noteField = new GuiTextField(9502, this.fontRendererObj, panelX + 12, panelY + 120, panelW - 24, 16);
            noteField.setMaxStringLength(80);
            noteField.setText(initNote);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, this.width, this.height, 0x88000000);
            InventoryOverlay.drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xF519191E, 0xFF3A3A44);
            drawRect(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 22, 0xFF202027);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.AQUA + "Item Customizer (Client-Side)", panelX + panelW / 2, panelY + 7, 0xFFFFFF);

            if (heldStack == null || itemKey == null) {
                this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.RED + "Hold any SkyBlock item first!", panelX + panelW / 2, panelY + 78, 0xFFFFFF);
                drawBtn(panelX + panelW / 2 - 40, panelY + 150, 80, 18, "Close", 0xFF2B2B36, mouseX, mouseY);
                return;
            }

            // Live Preview Box
            InventoryOverlay.drawBorderedRect(panelX + 12, panelY + 28, panelX + panelW - 12, panelY + 52, 0xFF131318, 0xFF2F2F3A);
            RenderHelper.enableGUIStandardItemLighting();
            this.itemRender.renderItemAndEffectIntoGUI(heldStack, panelX + 16, panelY + 32);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableLighting();

            String previewName = translateColors(nameField.getText());
            this.fontRendererObj.drawStringWithShadow(previewName, panelX + 38, panelY + 36, 0xFFFFFF);

            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Custom Name (use & for colors):", panelX + 12, panelY + 53, 0xBBBBBB);
            nameField.drawTextBox();

            // Quick Color Code Chips
            int cx = panelX + 12;
            int cy = panelY + 84;
            int chipW = 20;
            for (int i = 0; i < COLOR_CODES.length; i++) {
                String code = COLOR_CODES[i];
                int bx = cx + i * (chipW + 2);
                if (bx + chipW > panelX + panelW - 10) break;
                boolean hov = InventoryOverlay.inRect(mouseX, mouseY, bx, cy, chipW, 14);
                InventoryOverlay.drawBorderedRect(bx, cy, bx + chipW, cy + 14, hov ? 0xFF343444 : 0xFF22222B, 0xFF424252);
                String lbl = translateColors(code) + code.substring(1);
                this.drawCenteredString(this.fontRendererObj, lbl, bx + chipW / 2, cy + 3, 0xFFFFFF);
            }

            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Optional Custom Lore Tag (line 2):", panelX + 12, panelY + 109, 0xBBBBBB);
            noteField.drawTextBox();

            // Bottom Action Buttons
            int btnY = panelY + 158;
            int bw = (panelW - 36) / 3;
            drawBtn(panelX + 12, btnY, bw, 20, EnumChatFormatting.GREEN + "Save", 0xFF1F4D34, mouseX, mouseY);
            drawBtn(panelX + 18 + bw, btnY, bw, 20, EnumChatFormatting.RED + "Reset Item", 0xFF5A2525, mouseX, mouseY);
            drawBtn(panelX + 24 + bw * 2, btnY, bw, 20, "Done", 0xFF2B2B36, mouseX, mouseY);
        }

        private void drawBtn(int x, int y, int w, int h, String txt, int bg, int mx, int my) {
            boolean hov = InventoryOverlay.inRect(mx, my, x, y, w, h);
            InventoryOverlay.drawBorderedRect(x, y, x + w, y + h, hov ? (bg + 0x00101014) : bg, hov ? 0xFF55CCFF : 0xFF444454);
            this.drawCenteredString(this.fontRendererObj, txt, x + w / 2, y + (h - 8) / 2, 0xFFFFFF);
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            if (heldStack == null || itemKey == null) {
                if (InventoryOverlay.inRect(mouseX, mouseY, panelX + panelW / 2 - 40, panelY + 150, 80, 18)) {
                    this.mc.displayGuiScreen(parentScreen);
                }
                return;
            }

            if (nameField != null) nameField.mouseClicked(mouseX, mouseY, mouseButton);
            if (noteField != null) noteField.mouseClicked(mouseX, mouseY, mouseButton);

            if (mouseButton != 0) return;

            // Color chips
            int cx = panelX + 12;
            int cy = panelY + 84;
            int chipW = 20;
            for (int i = 0; i < COLOR_CODES.length; i++) {
                int bx = cx + i * (chipW + 2);
                if (bx + chipW > panelX + panelW - 10) break;
                if (InventoryOverlay.inRect(mouseX, mouseY, bx, cy, chipW, 14)) {
                    GuiTextField target = (noteField != null && noteField.isFocused()) ? noteField : nameField;
                    if (target != null) {
                        target.writeText(COLOR_CODES[i]);
                    }
                    return;
                }
            }

            // Bottom Buttons
            int btnY = panelY + 158;
            int bw = (panelW - 36) / 3;
            if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 12, btnY, bw, 20)) {
                config.customItems.put(itemKey, new McQueenConfig.CustomItemData(nameField.getText().trim(), noteField.getText().trim()));
                config.save();
                CompassTracker.sendChat(EnumChatFormatting.GREEN + "Saved custom item appearance!");
                this.mc.displayGuiScreen(parentScreen);
            } else if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 18 + bw, btnY, bw, 20)) {
                config.customItems.remove(itemKey);
                config.save();
                CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Reset item to default appearance.");
                this.mc.displayGuiScreen(parentScreen);
            } else if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 24 + bw * 2, btnY, bw, 20)) {
                this.mc.displayGuiScreen(parentScreen);
            }
        }

        @Override
        protected void keyTyped(char typedChar, int keyCode) throws IOException {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                this.mc.displayGuiScreen(parentScreen);
                return;
            }
            if (nameField != null && nameField.isFocused()) nameField.textboxKeyTyped(typedChar, keyCode);
            else if (noteField != null && noteField.isFocused()) noteField.textboxKeyTyped(typedChar, keyCode);
        }

        @Override
        public void updateScreen() {
            super.updateScreen();
            if (nameField != null) nameField.updateCursorCounter();
            if (noteField != null) noteField.updateCursorCounter();
        }

        @Override
        public void onGuiClosed() {
            Keyboard.enableRepeatEvents(false);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
