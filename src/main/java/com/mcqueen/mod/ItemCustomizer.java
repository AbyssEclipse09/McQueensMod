package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.input.Keyboard;

import java.awt.Color;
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

    private static final int[] GLINT_RGB = {
            0x000000, // 0 = Default
            0x33DDFF, // 1 = Aqua
            0xFFCC33, // 2 = Gold
            0xFF3B3B, // 3 = Red
            0x33FF77, // 4 = Green
            0xFF66DD, // 5 = Pink
            0xAA55FF, // 6 = Purple
            0xFFFFFF  // 7 = White (8 = Chroma)
    };

    private static final int[] DYE_PRESETS = {
            -1,       // Default
            0xE62E2E, // Crimson Red
            0xFF9922, // Amber Gold
            0x33DD77, // Emerald
            0x22CCFF, // Diamond Aqua
            0x9944FF, // Void Purple
            0xFF66CC, // Fairy Pink
            0x141418, // Pitch Black
            0xF2F5FA, // Pure White
            -2        // Animated Chroma!
    };

    private static final String[] DYE_NAMES = {
            "Default", "Crimson", "Gold", "Emerald", "Aqua", "Void", "Fairy", "Black", "White", "Chroma"
    };

    static {
        String[] ults = {
                "ultimate wise", "soul eater", "legion", "chimera", "swarm", "wisdom",
                "last stand", "bank", "combo", "rend", "fatal tempo", "inferno",
                "duplex", "one for all", "flowstate", "refrigerate", "flash",
                "bobbin' time", "habanero tactics", "no pain no gain", "ultimate jerry", "the one"
        };
        for (String u : ults) ULTIMATE_ENCHANTS.add(u);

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

    public static boolean isLeatherArmor(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof ItemArmor)) return false;
        return ((ItemArmor) stack.getItem()).getArmorMaterial() == ItemArmor.ArmorMaterial.LEATHER;
    }

    public static int getLiveChromaRgb() {
        float hue = (System.currentTimeMillis() % 3500L) / 3500.0F;
        return Color.HSBtoRGB(hue, 0.85F, 1.0F) & 0xFFFFFF;
    }

    public static int getResolvedGlintRgb(int colorIdx) {
        if (colorIdx == 8) return getLiveChromaRgb();
        if (colorIdx >= 1 && colorIdx < GLINT_RGB.length) return GLINT_RGB[colorIdx];
        return -1;
    }

    // Creates a SAFE temporary visual clone (never modifies server-synced ItemStack!)
    public static ItemStack buildVisualClone(ItemStack original, McQueenConfig.CustomItemData data) {
        if (original == null || data == null) return original;
        ItemStack clone = original.copy();
        NBTTagCompound tag = clone.hasTagCompound() ? (NBTTagCompound) clone.getTagCompound().copy() : new NBTTagCompound();

        // 1. Glint Force ON / Force OFF
        if (data.glintMode == 2) {
            tag.removeTag("ench");
            tag.removeTag("StoredEnchantments");
        } else if (data.glintMode == 1) {
            if (!tag.hasKey("ench", 9)) {
                NBTTagList fakeEnch = new NBTTagList();
                fakeEnch.appendTag(new NBTTagCompound());
                tag.setTag("ench", fakeEnch);
            }
        }

        // 2. Client-Side Leather Armor Dye (Static RGB or Animated Chroma!)
        if (isLeatherArmor(clone) && data.armorDyeColor != -1) {
            int rgb = (data.armorDyeColor == -2) ? getLiveChromaRgb() : (data.armorDyeColor & 0xFFFFFF);
            NBTTagCompound disp = tag.hasKey("display", 10) ? tag.getCompoundTag("display") : new NBTTagCompound();
            disp.setInteger("color", rgb);
            tag.setTag("display", disp);
        }

        clone.setTagCompound(tag);
        return clone;
    }

    public static void renderCustomSlotVisual(Minecraft mc, ItemStack original, McQueenConfig.CustomItemData data, int x, int y, boolean drawSlotBg) {
        if (original == null || data == null) return;
        boolean needsVisual = (data.glintMode != 0) || (data.glintColorIdx != 0)
                || (isLeatherArmor(original) && data.armorDyeColor != -1);
        if (!needsVisual) return;

        ItemStack clone = buildVisualClone(original, data);
        RenderItem ri = mc.getRenderItem();
        if (ri == null) return;

        GlStateManager.pushMatrix();
        if (drawSlotBg) {
            // Cover vanilla rendered icon cleanly before drawing customized visual
            GlStateManager.disableLighting();
            GlStateManager.disableDepth();
            Gui.drawRect(x, y, x + 16, y + 16, 0xFF8B8B8B);
            GlStateManager.enableDepth();
        }

        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.enableDepth();
        ri.zLevel = 160.0F;
        ri.renderItemAndEffectIntoGUI(clone, x, y);
        ri.renderItemOverlayIntoGUI(mc.fontRendererObj, clone, x, y, null);
        ri.zLevel = 0.0F;
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();

        // Custom Glint Color / Chroma Shimmer Tint
        int glintRgb = getResolvedGlintRgb(data.glintColorIdx);
        if (glintRgb >= 0 && data.glintMode != 2) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0F, 0.0F, 210.0F);
            GlStateManager.disableDepth();
            float pulse = 0.22F + 0.14F * (float) Math.sin((System.currentTimeMillis() % 2000L) / 2000.0 * Math.PI * 2.0);
            int alpha = Math.max(20, Math.min(115, (int) (pulse * 255.0F)));
            int argb = (alpha << 24) | (glintRgb & 0xFFFFFF);
            Gui.drawRect(x, y, x + 16, y + 16, argb);
            GlStateManager.enableDepth();
            GlStateManager.popMatrix();
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    @SubscribeEvent
    public void onDrawGuiSlots(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!config.enabled || !config.customizerEnabled || config.customItems.isEmpty()) return;
        if (!(event.gui instanceof GuiContainer)) return;
        GuiContainer gui = (GuiContainer) event.gui;
        if (gui.inventorySlots == null) return;

        Minecraft mc = Minecraft.getMinecraft();
        int[] bounds = InventoryOverlay.getContainerBounds(gui);
        int guiLeft = bounds[0];
        int guiTop = bounds[1];

        List<Slot> slots = gui.inventorySlots.inventorySlots;
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            if (s == null || !s.getHasStack() || s.getStack() == null) continue;
            String key = getItemKey(s.getStack());
            if (key == null) continue;
            McQueenConfig.CustomItemData data = config.customItems.get(key);
            if (data == null) continue;
            renderCustomSlotVisual(mc, s.getStack(), data, guiLeft + s.xDisplayPosition, guiTop + s.yDisplayPosition, true);
        }
    }

    @SubscribeEvent
    public void onItemTooltip(ItemTooltipEvent event) {
        if (!config.enabled || event.itemStack == null || event.toolTip == null || event.toolTip.isEmpty()) return;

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
            String stripped = line.replaceAll("§.", "").trim();
            if (stripped.isEmpty() || stripped.contains(":") || stripped.length() > 85) continue;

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

            if (anyChanged) lines.set(i, rebuilt.toString());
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
                        if (level >= minLvl) return translateColors(parts[2].trim());
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        return null;
    }

    private static int parseRomanOrInt(String s) {
        if (s == null || s.isEmpty()) return 0;
        try { return Integer.parseInt(s); } catch (NumberFormatException ignored) {}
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

    // --- Full NEU-Style /mq customize GUI (Name, Lore, Glint ON/OFF, Glint Color/Chroma, Leather Dye) ---

    public static class CustomizerGui extends GuiScreen {

        private static final String[] COLOR_CODES = {
                "&c", "&6", "&e", "&a", "&b", "&9", "&d", "&5", "&f", "&7", "&l", "&o", "&r"
        };

        private final GuiScreen parentScreen;
        private final McQueenConfig config;
        private final ItemStack heldStack;
        private final String itemKey;
        private final boolean leatherArmor;

        private GuiTextField nameField;
        private GuiTextField noteField;

        private int glintMode = 0;
        private int glintColorIdx = 0;
        private int dyePresetIdx = 0;

        private int panelX, panelY, panelW, panelH;

        public CustomizerGui(GuiScreen parentScreen, McQueenConfig config, ItemStack heldStack) {
            this.parentScreen = parentScreen;
            this.config = config;
            this.heldStack = heldStack;
            this.itemKey = getItemKey(heldStack);
            this.leatherArmor = isLeatherArmor(heldStack);

            McQueenConfig.CustomItemData existing = (itemKey != null) ? config.customItems.get(itemKey) : null;
            if (existing != null) {
                this.glintMode = existing.glintMode;
                this.glintColorIdx = existing.glintColorIdx;
                this.dyePresetIdx = findDyePresetIndex(existing.armorDyeColor);
            }
        }

        private static int findDyePresetIndex(int dyeColor) {
            for (int i = 0; i < DYE_PRESETS.length; i++) {
                if (DYE_PRESETS[i] == dyeColor) return i;
            }
            return 0;
        }

        @Override
        public void initGui() {
            Keyboard.enableRepeatEvents(true);
            panelW = Math.min(326, this.width - 18);
            panelH = 224;
            panelX = (this.width - panelW) / 2;
            panelY = (this.height - panelH) / 2;

            McQueenConfig.CustomItemData existing = (itemKey != null) ? config.customItems.get(itemKey) : null;
            String initName = (existing != null && existing.customName != null && !existing.customName.isEmpty())
                    ? existing.customName.replace('\u00a7', '&')
                    : (heldStack != null ? heldStack.getDisplayName().replace('\u00a7', '&') : "");
            String initNote = (existing != null && existing.note != null) ? existing.note.replace('\u00a7', '&') : "";

            nameField = new GuiTextField(9501, this.fontRendererObj, panelX + 12, panelY + 62, panelW - 24, 15);
            nameField.setMaxStringLength(80);
            nameField.setText(initName);
            nameField.setFocused(true);

            noteField = new GuiTextField(9502, this.fontRendererObj, panelX + 12, panelY + 114, panelW - 24, 15);
            noteField.setMaxStringLength(80);
            noteField.setText(initNote);
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, this.width, this.height, 0x88000000);
            InventoryOverlay.drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xF519191E, 0xFF3A3A44);
            drawRect(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 22, 0xFF212128);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.AQUA + "NEU Item Customizer (Full Visuals)", panelX + panelW / 2, panelY + 7, 0xFFFFFF);

            if (heldStack == null || itemKey == null) {
                this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.RED + "Hold any SkyBlock item first!", panelX + panelW / 2, panelY + 90, 0xFFFFFF);
                drawBtn(panelX + panelW / 2 - 42, panelY + 186, 84, 18, "Close", 0xFF2B2B36, mouseX, mouseY);
                return;
            }

            // Live Visual Preview Box (Shows live Glint ON/OFF, Glint Color/Chroma, Leather Dye, & Custom Name!)
            InventoryOverlay.drawBorderedRect(panelX + 12, panelY + 27, panelX + panelW - 12, panelY + 51, 0xFF131318, 0xFF32323E);
            McQueenConfig.CustomItemData livePreview = new McQueenConfig.CustomItemData(
                    nameField.getText(), noteField.getText(), glintMode, glintColorIdx, DYE_PRESETS[dyePresetIdx]
            );
            ItemStack previewStack = buildVisualClone(heldStack, livePreview);
            RenderHelper.enableGUIStandardItemLighting();
            this.itemRender.renderItemAndEffectIntoGUI(previewStack, panelX + 16, panelY + 31);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableLighting();

            int gRgb = getResolvedGlintRgb(glintColorIdx);
            if (gRgb >= 0 && glintMode != 2) {
                drawRect(panelX + 16, panelY + 31, panelX + 32, panelY + 47, (0x55 << 24) | gRgb);
            }

            this.fontRendererObj.drawStringWithShadow(translateColors(nameField.getText()), panelX + 38, panelY + 35, 0xFFFFFF);

            // Name & Color Chips
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Custom Name (& colors):", panelX + 12, panelY + 53, 0xBBBBBB);
            nameField.drawTextBox();

            int cx = panelX + 12;
            int cy = panelY + 81;
            int chipW = 20;
            for (int i = 0; i < COLOR_CODES.length; i++) {
                String code = COLOR_CODES[i];
                int bx = cx + i * (chipW + 2);
                if (bx + chipW > panelX + panelW - 10) break;
                boolean hov = InventoryOverlay.inRect(mouseX, mouseY, bx, cy, chipW, 13);
                InventoryOverlay.drawBorderedRect(bx, cy, bx + chipW, cy + 13, hov ? 0xFF343444 : 0xFF22222B, 0xFF424252);
                this.drawCenteredString(this.fontRendererObj, translateColors(code) + code.substring(1), bx + chipW / 2, cy + 3, 0xFFFFFF);
            }

            // Lore Subtitle
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Custom Lore Tag (optional):", panelX + 12, panelY + 104, 0xBBBBBB);
            noteField.drawTextBox();

            // Row 1: Enchantment Glint Mode + Glint Color / Chroma
            int row1Y = panelY + 137;
            int halfW = (panelW - 30) / 2;
            drawBtn(panelX + 12, row1Y, halfW, 18,
                    "Glint: " + EnumChatFormatting.AQUA + McQueenConfig.GLINT_MODE_NAMES[glintMode],
                    0xFF232836, mouseX, mouseY);
            drawBtn(panelX + 18 + halfW, row1Y, halfW, 18,
                    "Glint Tint: " + EnumChatFormatting.GOLD + McQueenConfig.GLINT_COLOR_NAMES[glintColorIdx],
                    0xFF2E2538, mouseX, mouseY);

            // Row 2: Client-Side Leather Armor Dye (or info if non-leather)
            int row2Y = panelY + 160;
            if (leatherArmor) {
                int dyeCol = DYE_PRESETS[dyePresetIdx];
                String dyeLabel = "Leather Dye: " + EnumChatFormatting.LIGHT_PURPLE + DYE_NAMES[dyePresetIdx];
                drawBtn(panelX + 12, row2Y, panelW - 24, 18, dyeLabel, 0xFF23232D, mouseX, mouseY);
                if (dyeCol != -1) {
                    int swRgb = (dyeCol == -2) ? getLiveChromaRgb() : dyeCol;
                    drawRect(panelX + 18, row2Y + 4, panelX + 30, row2Y + 14, 0xFF000000 | swRgb);
                }
            } else {
                InventoryOverlay.drawBorderedRect(panelX + 12, row2Y, panelX + panelW - 12, row2Y + 18, 0xFF1A1A20, 0xFF2E2E38);
                this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.DARK_GRAY + "Leather Armor Dye available when holding Leather Armor", panelX + panelW / 2, row2Y + 5, 0x777777);
            }

            // Bottom Action Buttons
            int btnY = panelY + 190;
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
                if (InventoryOverlay.inRect(mouseX, mouseY, panelX + panelW / 2 - 42, panelY + 186, 84, 18)) {
                    this.mc.displayGuiScreen(parentScreen);
                }
                return;
            }

            if (nameField != null) nameField.mouseClicked(mouseX, mouseY, mouseButton);
            if (noteField != null) noteField.mouseClicked(mouseX, mouseY, mouseButton);
            if (mouseButton != 0) return;

            // Color chips
            int cx = panelX + 12;
            int cy = panelY + 81;
            int chipW = 20;
            for (int i = 0; i < COLOR_CODES.length; i++) {
                int bx = cx + i * (chipW + 2);
                if (bx + chipW > panelX + panelW - 10) break;
                if (InventoryOverlay.inRect(mouseX, mouseY, bx, cy, chipW, 13)) {
                    GuiTextField target = (noteField != null && noteField.isFocused()) ? noteField : nameField;
                    if (target != null) target.writeText(COLOR_CODES[i]);
                    return;
                }
            }

            // Glint Mode & Tint
            int row1Y = panelY + 137;
            int halfW = (panelW - 30) / 2;
            if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 12, row1Y, halfW, 18)) {
                glintMode = (glintMode + 1) % McQueenConfig.GLINT_MODE_NAMES.length;
                return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 18 + halfW, row1Y, halfW, 18)) {
                glintColorIdx = (glintColorIdx + 1) % McQueenConfig.GLINT_COLOR_NAMES.length;
                return;
            }

            // Leather Armor Dye
            int row2Y = panelY + 160;
            if (leatherArmor && InventoryOverlay.inRect(mouseX, mouseY, panelX + 12, row2Y, panelW - 24, 18)) {
                dyePresetIdx = (dyePresetIdx + 1) % DYE_PRESETS.length;
                return;
            }

            // Bottom Save / Reset / Done
            int btnY = panelY + 190;
            int bw = (panelW - 36) / 3;
            if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 12, btnY, bw, 20)) {
                config.customItems.put(itemKey, new McQueenConfig.CustomItemData(
                        nameField.getText().trim(), noteField.getText().trim(),
                        glintMode, glintColorIdx, leatherArmor ? DYE_PRESETS[dyePresetIdx] : -1
                ));
                config.save();
                CompassTracker.sendChat(EnumChatFormatting.GREEN + "Saved full item customization!");
                this.mc.displayGuiScreen(parentScreen);
            } else if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 18 + bw, btnY, bw, 20)) {
                config.customItems.remove(itemKey);
                config.save();
                CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Reset item to default.");
                this.mc.displayGuiScreen(parentScreen);
            } else if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 24 + bw * 2, btnY, bw, 20)) {
                this.mc.displayGuiScreen(parentScreen);
            }
        }

        @Override
        protected void keyTyped(char typedChar, int keyCode) throws IOException {
            if (keyCode == Keyboard.KEY_ESCAPE) { this.mc.displayGuiScreen(parentScreen); return; }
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
        public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

        @Override
        public boolean doesGuiPauseGame() { return false; }
    }
}
