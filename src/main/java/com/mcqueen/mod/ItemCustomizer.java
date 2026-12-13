package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ItemCustomizer {

    private static final String ORIG_KEY_TAG = "mcqueen_orig_key";
    private static final ResourceLocation RES_VANILLA_GLINT = new ResourceLocation("textures/misc/enchanted_item_glint.png");
    private static ResourceLocation GRAYSCALE_GLINT_TEX = new ResourceLocation("mcqueensmod", "dynamic/custom_glint");
    private static boolean glintTexReady = false;

    private static McQueenConfig activeConfig = null;
    private static RecipeDatabase activeRecipeDb = null;

    // Thread-local currently rendering stack for MixinRenderItem
    private static final ThreadLocal<ItemStack> CURRENT_RENDER_STACK = new ThreadLocal<ItemStack>();
    private static Method renderModelMethod = null;
    private static boolean renderModelSearched = false;
    private static Field potionFlagField = null;
    private static boolean potionFieldSearched = false;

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
            -2        // Animated Chroma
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

    public ItemCustomizer(McQueenConfig config, RecipeDatabase recipeDb) {
        this.config = config;
        activeConfig = config;
        activeRecipeDb = recipeDb;
    }

    // =========================================================================
    // MIXIN HOOKS (Called by com.mcqueen.mod.mixin.*)
    // =========================================================================

    private static boolean isCustomizerActive() {
        return activeConfig != null && activeConfig.enabled && activeConfig.customizerEnabled && !activeConfig.customItems.isEmpty();
    }

    private static McQueenConfig.CustomItemData lookupData(ItemStack stack) {
        if (!isCustomizerActive() || stack == null) return null;
        String key = getItemKey(stack);
        return key == null ? null : activeConfig.customItems.get(key);
    }

    public static void handleHasEffect(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        try {
            McQueenConfig.CustomItemData data = lookupData(stack);
            if (data == null) return;
            if (data.glintMode == 1) {
                cir.setReturnValue(Boolean.TRUE);
            } else if (data.glintMode == 2) {
                cir.setReturnValue(Boolean.FALSE);
            }
        } catch (Throwable ignored) {}
    }

    public static void handleGetDisplayName(ItemStack stack, CallbackInfoReturnable<String> cir) {
        try {
            McQueenConfig.CustomItemData data = lookupData(stack);
            if (data != null && data.customName != null && !data.customName.trim().isEmpty()) {
                cir.setReturnValue(translateColors(data.customName));
            }
        } catch (Throwable ignored) {}
    }

    public static void handleArmorColor(ItemArmor armor, ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        try {
            if (armor == null || armor.getArmorMaterial() != ItemArmor.ArmorMaterial.LEATHER) return;
            McQueenConfig.CustomItemData data = lookupData(stack);
            if (data == null || data.armorDyeColor == -1) return;
            int rgb = (data.armorDyeColor == -2) ? getLiveChromaRgb() : (data.armorDyeColor & 0xFFFFFF);
            cir.setReturnValue(Integer.valueOf(rgb));
        } catch (Throwable ignored) {}
    }

    public static ItemStack replaceVisualStack(ItemStack original) {
        try {
            if (!isCustomizerActive() || original == null) return original;
            String key = getItemKey(original);
            if (key == null) return original;
            McQueenConfig.CustomItemData data = activeConfig.customItems.get(key);
            if (data == null || data.customIcon == null || data.customIcon.trim().isEmpty()) return original;

            ItemStack replacement = IconLibrary.resolveIcon(data.customIcon, activeRecipeDb);
            if (replacement == null) return original;

            ItemStack visual = replacement.copy();
            visual.stackSize = original.stackSize;
            NBTTagCompound tag = visual.hasTagCompound() ? (NBTTagCompound) visual.getTagCompound().copy() : new NBTTagCompound();
            tag.setString(ORIG_KEY_TAG, key);
            // Preserve original ench tag so default glint mode still works on replaced item
            if (original.hasTagCompound() && original.getTagCompound().hasKey("ench", 9) && !tag.hasKey("ench", 9)) {
                tag.setTag("ench", original.getTagCompound().getTagList("ench", 10).copy());
            }
            visual.setTagCompound(tag);
            return visual;
        } catch (Throwable ignored) {
            return original;
        }
    }

    public static void beginItemRender(ItemStack stack) {
        CURRENT_RENDER_STACK.set(stack);
    }

    public static void endItemRender() {
        CURRENT_RENDER_STACK.remove();
    }

    /**
     * True NEU-style silhouette glint rendering using GL_EQUAL depth masking
     * and grayscale dynamic glint texture — NEVER draws a full slot square!
     */
    public static boolean renderCustomGlint(RenderItem renderItem, IBakedModel model) {
        try {
            ItemStack stack = CURRENT_RENDER_STACK.get();
            if (stack == null || model == null) return false;
            McQueenConfig.CustomItemData data = lookupData(stack);
            if (data == null) return false;
            if (data.glintMode == 2) return true; // Cancel glint completely when Force OFF
            if (data.glintColorIdx <= 0) return false; // Let vanilla glint run for Default tint

            int rgb = getResolvedGlintRgb(data.glintColorIdx);
            if (rgb < 0) return false;

            Method rm = getRenderModelMethod();
            if (rm == null) return false;

            int argb = 0xCC000000 | (rgb & 0xFFFFFF);
            ResourceLocation glintTex = getGrayscaleGlintTexture();

            GlStateManager.depthMask(false);
            GlStateManager.depthFunc(GL11.GL_EQUAL);
            GlStateManager.disableLighting();
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            Minecraft.getMinecraft().getTextureManager().bindTexture(glintTex);
            GlStateManager.matrixMode(GL11.GL_TEXTURE);

            GlStateManager.pushMatrix();
            GlStateManager.scale(8.0F, 8.0F, 8.0F);
            float f = (float) (Minecraft.getSystemTime() % 3000L) / 3000.0F / 8.0F;
            GlStateManager.translate(f, 0.0F, 0.0F);
            GlStateManager.rotate(-50.0F, 0.0F, 0.0F, 1.0F);
            rm.invoke(renderItem, model, Integer.valueOf(argb));
            GlStateManager.popMatrix();

            GlStateManager.pushMatrix();
            GlStateManager.scale(8.0F, 8.0F, 8.0F);
            float f1 = (float) (Minecraft.getSystemTime() % 4873L) / 4873.0F / 8.0F;
            GlStateManager.translate(-f1, 0.0F, 0.0F);
            GlStateManager.rotate(10.0F, 0.0F, 0.0F, 1.0F);
            rm.invoke(renderItem, model, Integer.valueOf(argb));
            GlStateManager.popMatrix();

            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.enableLighting();
            GlStateManager.depthFunc(GL11.GL_LEQUAL);
            GlStateManager.depthMask(true);
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void handleHidePotionEffects(InventoryEffectRenderer gui) {
        try {
            if (activeConfig == null || !activeConfig.enabled || !activeConfig.hidePotionEffects || gui == null) return;
            Field flag = getPotionFlagField();
            if (flag != null) {
                flag.setBoolean(gui, false);
            }
            // Re-center inventory cleanly when potion cards are hidden
            InventoryOverlay.recenterGuiLeft(gui);
        } catch (Throwable ignored) {}
    }

    private static Method getRenderModelMethod() {
        if (!renderModelSearched) {
            renderModelSearched = true;
            try {
                Method[] methods = RenderItem.class.getDeclaredMethods();
                for (int i = 0; i < methods.length; i++) {
                    Method m = methods[i];
                    Class<?>[] params = m.getParameterTypes();
                    if (params.length == 2 && params[0] == IBakedModel.class && params[1] == int.class) {
                        m.setAccessible(true);
                        renderModelMethod = m;
                        break;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return renderModelMethod;
    }

    private static Field getPotionFlagField() {
        if (!potionFieldSearched) {
            potionFieldSearched = true;
            try {
                Field[] fields = InventoryEffectRenderer.class.getDeclaredFields();
                for (int i = 0; i < fields.length; i++) {
                    if (fields[i].getType() == boolean.class) {
                        fields[i].setAccessible(true);
                        potionFlagField = fields[i];
                        break;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return potionFlagField;
    }

    private static ResourceLocation getGrayscaleGlintTexture() {
        if (!glintTexReady) {
            glintTexReady = true;
            try {
                BufferedImage orig = ImageIO.read(
                        Minecraft.getMinecraft().getResourceManager().getResource(RES_VANILLA_GLINT).getInputStream()
                );
                BufferedImage gray = new BufferedImage(orig.getWidth(), orig.getHeight(), BufferedImage.TYPE_INT_ARGB);
                for (int x = 0; x < orig.getWidth(); x++) {
                    for (int y = 0; y < orig.getHeight(); y++) {
                        int argb = orig.getRGB(x, y);
                        int avg = ((((argb >> 16) & 0xFF) + ((argb >> 8) & 0xFF) + (argb & 0xFF)) / 3) & 0xFF;
                        int boosted = Math.min(255, (int) (avg * 1.45F));
                        gray.setRGB(x, y, (boosted << 24) | (boosted << 16) | (boosted << 8) | boosted);
                    }
                }
                Minecraft.getMinecraft().getTextureManager().loadTexture(GRAYSCALE_GLINT_TEX, new DynamicTexture(gray));
            } catch (Throwable ignored) {
                GRAYSCALE_GLINT_TEX = RES_VANILLA_GLINT;
            }
        }
        return GRAYSCALE_GLINT_TEX;
    }

    // =========================================================================
    // RECURSION-SAFE FAKEPIXEL ITEM KEY (NEVER CALLS stack.getDisplayName()!)
    // =========================================================================

    public static String getItemKey(ItemStack stack) {
        if (stack == null) return null;
        NBTTagCompound root = stack.getTagCompound();
        if (root != null) {
            if (root.hasKey(ORIG_KEY_TAG, 8)) {
                String origKey = root.getString(ORIG_KEY_TAG);
                if (origKey != null && !origKey.isEmpty()) return origKey;
            }
            if (root.hasKey("ExtraAttributes", 10)) {
                NBTTagCompound ea = root.getCompoundTag("ExtraAttributes");
                if (ea.hasKey("uuid", 8)) {
                    String uuid = ea.getString("uuid");
                    if (uuid != null && !uuid.trim().isEmpty()) return "uuid:" + uuid.trim();
                }
                if (ea.hasKey("id", 8)) {
                    String id = ea.getString("id");
                    if (id != null && !id.trim().isEmpty()) return "sbid:" + id.trim();
                }
            }
            if (root.hasKey("display", 10)) {
                NBTTagCompound disp = root.getCompoundTag("display");
                if (disp.hasKey("Name", 8)) {
                    String clean = CrystalState.stripClean(disp.getString("Name"));
                    if (!clean.isEmpty()) return "name:" + clean;
                }
            }
        }
        if (stack.getItem() != null) {
            return "item:" + stack.getItem().getUnlocalizedName() + ":" + stack.getMetadata();
        }
        return null;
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

    // =========================================================================
    // TOOLTIP HOOKS (Lore Subtitle + Custom Enchant Colors)
    // =========================================================================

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
                if (!m.matches()) { anyChanged = false; break; }
                String enchName = m.group(1).trim();
                String lvlStr = m.group(2).trim();
                int lvl = parseRomanOrInt(lvlStr);
                if (lvl <= 0) { anyChanged = false; break; }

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

    // =========================================================================
    // FULL NEU ITEM CUSTOMIZER GUI (/mq cust) — WITH CUSTOM ITEM IMAGE PICKER!
    // =========================================================================

    public static class CustomizerGui extends GuiScreen {

        private static final String[] COLOR_CODES = {
                "&c", "&6", "&e", "&a", "&b", "&9", "&d", "&5", "&f", "&7", "&l", "&o", "&r"
        };

        private final GuiScreen parentScreen;
        private final McQueenConfig config;
        private final RecipeDatabase recipeDb;
        private final ItemStack heldStack;
        private final String itemKey;
        private final boolean leatherArmor;

        private GuiTextField nameField;
        private GuiTextField noteField;

        private int glintMode = 0;
        private int glintColorIdx = 0;
        private int dyePresetIdx = 0;
        private String customIcon = "";

        // Sub-modal for picking Custom Item Image / Icon
        private boolean pickingIcon = false;
        private GuiTextField iconSearchField;
        private int iconPickerTab = 0;
        private int iconPickerPage = 0;
        private List<IconLibrary.IconEntry> pickerResults = new ArrayList<IconLibrary.IconEntry>();

        private int panelX, panelY, panelW, panelH;

        public CustomizerGui(GuiScreen parentScreen, McQueenConfig config, RecipeDatabase recipeDb, ItemStack heldStack) {
            this.parentScreen = parentScreen;
            this.config = config;
            this.recipeDb = recipeDb;
            this.heldStack = heldStack;
            this.itemKey = getItemKey(heldStack);
            this.leatherArmor = isLeatherArmor(heldStack);

            McQueenConfig.CustomItemData existing = (itemKey != null) ? config.customItems.get(itemKey) : null;
            if (existing != null) {
                this.glintMode = existing.glintMode;
                this.glintColorIdx = existing.glintColorIdx;
                this.dyePresetIdx = findDyePresetIndex(existing.armorDyeColor);
                this.customIcon = existing.customIcon == null ? "" : existing.customIcon;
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
            panelW = Math.min(334, this.width - 18);
            panelH = 236;
            panelX = (this.width - panelW) / 2;
            panelY = (this.height - panelH) / 2;

            McQueenConfig.CustomItemData existing = (itemKey != null) ? config.customItems.get(itemKey) : null;
            String initName = (nameField != null) ? nameField.getText()
                    : ((existing != null && existing.customName != null && !existing.customName.isEmpty())
                        ? existing.customName.replace('\u00a7', '&')
                        : (heldStack != null ? heldStack.getDisplayName().replace('\u00a7', '&') : ""));
            String initNote = (noteField != null) ? noteField.getText()
                    : ((existing != null && existing.note != null) ? existing.note.replace('\u00a7', '&') : "");

            nameField = new GuiTextField(9501, this.fontRendererObj, panelX + 12, panelY + 60, panelW - 24, 15);
            nameField.setMaxStringLength(80);
            nameField.setText(initName);
            nameField.setFocused(!pickingIcon);

            noteField = new GuiTextField(9502, this.fontRendererObj, panelX + 12, panelY + 109, panelW - 24, 15);
            noteField.setMaxStringLength(80);
            noteField.setText(initNote);

            if (pickingIcon) {
                int pw = Math.min(286, this.width - 20);
                int ph = Math.min(204, this.height - 20);
                int px = (this.width - pw) / 2;
                int py = (this.height - ph) / 2;
                String oldQ = (iconSearchField != null) ? iconSearchField.getText() : "";
                iconSearchField = new GuiTextField(9503, this.fontRendererObj, px + 8, py + 43, pw - 16, 14);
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
            drawRect(0, 0, this.width, this.height, 0x88000000);
            InventoryOverlay.drawBorderedRect(panelX, panelY, panelX + panelW, panelY + panelH, 0xF519191E, 0xFF3A3A44);
            drawRect(panelX + 1, panelY + 1, panelX + panelW - 1, panelY + 21, 0xFF212128);
            this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.AQUA + "NEU Item Customizer (True Mixins)", panelX + panelW / 2, panelY + 7, 0xFFFFFF);

            if (heldStack == null || itemKey == null) {
                this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.RED + "Hold any SkyBlock item first!", panelX + panelW / 2, panelY + 96, 0xFFFFFF);
                drawBtn(panelX + panelW / 2 - 42, panelY + 198, 84, 18, "Close", 0xFF2B2B36, mouseX, mouseY);
                return;
            }

            // Live Preview Strip (Temporarily previews saved appearance cleanly via Mixins!)
            InventoryOverlay.drawBorderedRect(panelX + 12, panelY + 26, panelX + panelW - 12, panelY + 50, 0xFF131318, 0xFF32323E);
            ItemStack previewStack = (!customIcon.isEmpty()) ? IconLibrary.resolveIcon(customIcon, recipeDb) : heldStack;
            renderGuiItemClean(previewStack, panelX + 16, panelY + 30);
            this.fontRendererObj.drawStringWithShadow(translateColors(nameField.getText()), panelX + 38, panelY + 34, 0xFFFFFF);

            // Name + Color Chips
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Custom Name (& colors):", panelX + 12, panelY + 51, 0xBBBBBB);
            nameField.drawTextBox();

            int cx = panelX + 12;
            int cy = panelY + 79;
            int chipW = 20;
            for (int i = 0; i < COLOR_CODES.length; i++) {
                String code = COLOR_CODES[i];
                int bx = cx + i * (chipW + 2);
                if (bx + chipW > panelX + panelW - 10) break;
                boolean hov = !pickingIcon && InventoryOverlay.inRect(mouseX, mouseY, bx, cy, chipW, 13);
                InventoryOverlay.drawBorderedRect(bx, cy, bx + chipW, cy + 13, hov ? 0xFF343444 : 0xFF22222B, 0xFF424252);
                this.drawCenteredString(this.fontRendererObj, translateColors(code) + code.substring(1), bx + chipW / 2, cy + 3, 0xFFFFFF);
            }

            // Lore Subtitle
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.GRAY + "Custom Lore Tag (optional):", panelX + 12, panelY + 99, 0xBBBBBB);
            noteField.drawTextBox();

            // Row 1: Glint ON/OFF + True Silhouette Glint Color/Chroma
            int row1Y = panelY + 130;
            int halfW = (panelW - 30) / 2;
            drawBtn(panelX + 12, row1Y, halfW, 17,
                    "Glint: " + EnumChatFormatting.AQUA + McQueenConfig.GLINT_MODE_NAMES[glintMode],
                    0xFF232836, mouseX, mouseY);
            drawBtn(panelX + 18 + halfW, row1Y, halfW, 17,
                    "Glint Color: " + EnumChatFormatting.GOLD + McQueenConfig.GLINT_COLOR_NAMES[glintColorIdx],
                    0xFF2E2538, mouseX, mouseY);

            // Row 2: Custom Item Image / Icon Swap!
            int row2Y = panelY + 152;
            String iconLbl = customIcon.isEmpty() ? "Default" : customIcon;
            if (iconLbl.length() > 16) iconLbl = iconLbl.substring(0, 14) + "..";
            int clearIconW = 54;
            int pickIconW = (panelW - 24) - clearIconW - 4;
            drawBtn(panelX + 12, row2Y, pickIconW, 17,
                    EnumChatFormatting.AQUA + "Change Item Image: " + EnumChatFormatting.WHITE + iconLbl,
                    0xFF1F3347, mouseX, mouseY);
            drawBtn(panelX + 16 + pickIconW, row2Y, clearIconW, 17, EnumChatFormatting.GRAY + "Default", 0xFF2B2B36, mouseX, mouseY);

            // Row 3: 3D + Inventory Leather Armor Dye
            int row3Y = panelY + 174;
            if (leatherArmor) {
                int dyeCol = DYE_PRESETS[dyePresetIdx];
                drawBtn(panelX + 12, row3Y, panelW - 24, 17,
                        "Leather Dye (3D+Inv): " + EnumChatFormatting.LIGHT_PURPLE + DYE_NAMES[dyePresetIdx],
                        0xFF23232D, mouseX, mouseY);
                if (dyeCol != -1) {
                    int swRgb = (dyeCol == -2) ? getLiveChromaRgb() : dyeCol;
                    drawRect(panelX + 18, row3Y + 4, panelX + 30, row3Y + 13, 0xFF000000 | swRgb);
                }
            } else {
                InventoryOverlay.drawBorderedRect(panelX + 12, row3Y, panelX + panelW - 12, row3Y + 17, 0xFF1A1A20, 0xFF2E2E38);
                this.drawCenteredString(this.fontRendererObj, EnumChatFormatting.DARK_GRAY + "Leather Dye unlocks when holding Leather Armor", panelX + panelW / 2, row3Y + 5, 0x777777);
            }

            // Bottom Save / Reset / Done
            int btnY = panelY + 202;
            int bw = (panelW - 36) / 3;
            drawBtn(panelX + 12, btnY, bw, 20, EnumChatFormatting.GREEN + "Save", 0xFF1F4D34, mouseX, mouseY);
            drawBtn(panelX + 18 + bw, btnY, bw, 20, EnumChatFormatting.RED + "Reset Item", 0xFF5A2525, mouseX, mouseY);
            drawBtn(panelX + 24 + bw * 2, btnY, bw, 20, "Done", 0xFF2B2B36, mouseX, mouseY);

            // Sub-Modal: Searchable Custom Item Image Picker (clears depth buffer so nothing pokes through!)
            if (pickingIcon) {
                drawIconPickerOverlay(mouseX, mouseY);
            }
        }

        private void drawIconPickerOverlay(int mouseX, int mouseY) {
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
            this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.AQUA + "Pick Custom Item Image (" + pickerResults.size() + ")", px + 8, py + 6, 0xFFFFFF);
            drawModalBtn(px + pw - 22, py + 3, 18, 14, "X", 0xFF5A2525, mouseX, mouseY);

            int tw = (pw - 24) / 3;
            drawModalBtn(px + 8, py + 24, tw, 15, (iconPickerTab == 0 ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + "SkyBlock", iconPickerTab == 0 ? 0xFF243447 : 0xFF1E1E26, mouseX, mouseY);
            drawModalBtn(px + 12 + tw, py + 24, tw, 15, (iconPickerTab == 1 ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + "Vanilla", iconPickerTab == 1 ? 0xFF243447 : 0xFF1E1E26, mouseX, mouseY);
            drawModalBtn(px + 16 + tw * 2, py + 24, tw, 15, (iconPickerTab == 2 ? EnumChatFormatting.AQUA : EnumChatFormatting.GRAY) + "Repo Items", iconPickerTab == 2 ? 0xFF243447 : 0xFF1E1E26, mouseX, mouseY);

            if (iconSearchField != null) {
                iconSearchField.xPosition = px + 8;
                iconSearchField.yPosition = py + 43;
                iconSearchField.width = pw - 16;
                iconSearchField.drawTextBox();
                if (!iconSearchField.isFocused() && iconSearchField.getText().isEmpty()) {
                    this.fontRendererObj.drawStringWithShadow(EnumChatFormatting.DARK_GRAY + "Search item/skull...", px + 12, py + 46, 0x666666);
                }
            }

            int gx = px + 8, gy = py + 62, cell = 22, gap = 3;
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
                int cx = gx + (local % cols) * (cell + gap);
                int cy = gy + (local / cols) * (cell + gap);
                IconLibrary.IconEntry ie = pickerResults.get(i);
                boolean hov = InventoryOverlay.inRect(mouseX, mouseY, cx, cy, cell, cell);
                InventoryOverlay.drawBorderedRect(cx, cy, cx + cell, cy + cell, hov ? 0xFF2C3B52 : 0xFF1E1E26, hov ? 0xFF55CCFF : 0xFF33333F);
                renderGuiItemClean(ie.getStack(recipeDb), cx + 3, cy + 3);
                if (hov) hoveredLabel = ie.label;
            }

            int fy = py + ph - 19;
            drawModalBtn(px + 8, fy, 26, 14, "<", 0xFF23232D, mouseX, mouseY);
            drawModalBtn(px + pw - 34, fy, 26, 14, ">", 0xFF23232D, mouseX, mouseY);
            String centerTxt = hoveredLabel != null ? (EnumChatFormatting.AQUA + hoveredLabel)
                    : (EnumChatFormatting.GRAY + "Page " + (iconPickerPage + 1) + "/" + totalPages);
            this.drawCenteredString(this.fontRendererObj, centerTxt, px + pw / 2, fy + 3, 0xFFFFFF);

            GlStateManager.popMatrix();
        }

        private void renderGuiItemClean(ItemStack stack, int x, int y) {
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

        private void drawBtn(int x, int y, int w, int h, String txt, int bg, int mx, int my) {
            boolean hov = !pickingIcon && InventoryOverlay.inRect(mx, my, x, y, w, h);
            InventoryOverlay.drawBorderedRect(x, y, x + w, y + h, hov ? (bg + 0x00101014) : bg, hov ? 0xFF55CCFF : 0xFF444454);
            this.drawCenteredString(this.fontRendererObj, txt, x + w / 2, y + (h - 8) / 2, 0xFFFFFF);
        }

        private void drawModalBtn(int x, int y, int w, int h, String txt, int bg, int mx, int my) {
            boolean hov = InventoryOverlay.inRect(mx, my, x, y, w, h);
            InventoryOverlay.drawBorderedRect(x, y, x + w, y + h, hov ? (bg + 0x00101014) : bg, hov ? 0xFF55CCFF : 0xFF444454);
            this.drawCenteredString(this.fontRendererObj, txt, x + w / 2, y + (h - 8) / 2, 0xFFFFFF);
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            if (pickingIcon) {
                handleIconPickerClick(mouseX, mouseY, mouseButton);
                return;
            }
            if (heldStack == null || itemKey == null) {
                if (InventoryOverlay.inRect(mouseX, mouseY, panelX + panelW / 2 - 42, panelY + 198, 84, 18)) {
                    this.mc.displayGuiScreen(parentScreen);
                }
                return;
            }

            if (nameField != null) nameField.mouseClicked(mouseX, mouseY, mouseButton);
            if (noteField != null) noteField.mouseClicked(mouseX, mouseY, mouseButton);
            if (mouseButton != 0) return;

            // Color chips
            int cx = panelX + 12, cy = panelY + 79, chipW = 20;
            for (int i = 0; i < COLOR_CODES.length; i++) {
                int bx = cx + i * (chipW + 2);
                if (bx + chipW > panelX + panelW - 10) break;
                if (InventoryOverlay.inRect(mouseX, mouseY, bx, cy, chipW, 13)) {
                    GuiTextField target = (noteField != null && noteField.isFocused()) ? noteField : nameField;
                    if (target != null) target.writeText(COLOR_CODES[i]);
                    return;
                }
            }

            int row1Y = panelY + 130;
            int halfW = (panelW - 30) / 2;
            if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 12, row1Y, halfW, 17)) {
                glintMode = (glintMode + 1) % McQueenConfig.GLINT_MODE_NAMES.length;
                return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 18 + halfW, row1Y, halfW, 17)) {
                glintColorIdx = (glintColorIdx + 1) % McQueenConfig.GLINT_COLOR_NAMES.length;
                return;
            }

            int row2Y = panelY + 152;
            int clearIconW = 54;
            int pickIconW = (panelW - 24) - clearIconW - 4;
            if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 12, row2Y, pickIconW, 17)) {
                pickingIcon = true;
                initGui();
                return;
            }
            if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 16 + pickIconW, row2Y, clearIconW, 17)) {
                customIcon = "";
                return;
            }

            int row3Y = panelY + 174;
            if (leatherArmor && InventoryOverlay.inRect(mouseX, mouseY, panelX + 12, row3Y, panelW - 24, 17)) {
                dyePresetIdx = (dyePresetIdx + 1) % DYE_PRESETS.length;
                return;
            }

            int btnY = panelY + 202;
            int bw = (panelW - 36) / 3;
            if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 12, btnY, bw, 20)) {
                config.customItems.put(itemKey, new McQueenConfig.CustomItemData(
                        nameField.getText().trim(), noteField.getText().trim(),
                        glintMode, glintColorIdx, leatherArmor ? DYE_PRESETS[dyePresetIdx] : -1, customIcon
                ));
                config.save();
                CompassTracker.sendChat(EnumChatFormatting.GREEN + "Saved true Mixin item customization!");
                this.mc.displayGuiScreen(parentScreen);
            } else if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 18 + bw, btnY, bw, 20)) {
                config.customItems.remove(itemKey);
                config.save();
                CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Reset item to server default.");
                this.mc.displayGuiScreen(parentScreen);
            } else if (InventoryOverlay.inRect(mouseX, mouseY, panelX + 24 + bw * 2, btnY, bw, 20)) {
                this.mc.displayGuiScreen(parentScreen);
            }
        }

        private void handleIconPickerClick(int mouseX, int mouseY, int mouseButton) {
            if (iconSearchField != null) iconSearchField.mouseClicked(mouseX, mouseY, mouseButton);
            if (mouseButton != 0) return;

            int pw = Math.min(286, this.width - 20);
            int ph = Math.min(204, this.height - 20);
            int px = (this.width - pw) / 2;
            int py = (this.height - ph) / 2;

            if (InventoryOverlay.inRect(mouseX, mouseY, px + pw - 22, py + 3, 18, 14)) {
                pickingIcon = false;
                return;
            }

            int tw = (pw - 24) / 3;
            if (InventoryOverlay.inRect(mouseX, mouseY, px + 8, py + 24, tw, 15)) { iconPickerTab = 0; refreshIconPicker(); return; }
            if (InventoryOverlay.inRect(mouseX, mouseY, px + 12 + tw, py + 24, tw, 15)) { iconPickerTab = 1; refreshIconPicker(); return; }
            if (InventoryOverlay.inRect(mouseX, mouseY, px + 16 + tw * 2, py + 24, tw, 15)) { iconPickerTab = 2; refreshIconPicker(); return; }

            int fy = py + ph - 19;
            if (InventoryOverlay.inRect(mouseX, mouseY, px + 8, fy, 26, 14)) { if (iconPickerPage > 0) iconPickerPage--; return; }
            if (InventoryOverlay.inRect(mouseX, mouseY, px + pw - 34, fy, 26, 14)) { iconPickerPage++; return; }

            int gx = px + 8, gy = py + 62, cell = 22, gap = 3;
            int cols = Math.max(1, (pw - 16) / (cell + gap));
            int rows = Math.max(1, (ph - 84) / (cell + gap));
            int perPage = cols * rows;
            int start = iconPickerPage * perPage;
            int end = Math.min(pickerResults.size(), start + perPage);

            for (int i = start; i < end; i++) {
                int local = i - start;
                int cx = gx + (local % cols) * (cell + gap);
                int cy = gy + (local / cols) * (cell + gap);
                if (InventoryOverlay.inRect(mouseX, mouseY, cx, cy, cell, cell)) {
                    customIcon = pickerResults.get(i).id;
                    pickingIcon = false;
                    return;
                }
            }
        }

        @Override
        public void handleMouseInput() throws IOException {
            super.handleMouseInput();
            int wheel = Mouse.getEventDWheel();
            if (wheel != 0 && pickingIcon) {
                if (wheel > 0 && iconPickerPage > 0) iconPickerPage--;
                else if (wheel < 0) iconPickerPage++;
            }
        }

        @Override
        protected void keyTyped(char typedChar, int keyCode) throws IOException {
            if (pickingIcon) {
                if (keyCode == Keyboard.KEY_ESCAPE) { pickingIcon = false; return; }
                if (iconSearchField != null && iconSearchField.textboxKeyTyped(typedChar, keyCode)) refreshIconPicker();
                return;
            }
            if (keyCode == Keyboard.KEY_ESCAPE) { this.mc.displayGuiScreen(parentScreen); return; }
            if (nameField != null && nameField.isFocused()) nameField.textboxKeyTyped(typedChar, keyCode);
            else if (noteField != null && noteField.isFocused()) noteField.textboxKeyTyped(typedChar, keyCode);
        }

        @Override
        public void updateScreen() {
            super.updateScreen();
            if (nameField != null) nameField.updateCursorCounter();
            if (noteField != null) noteField.updateCursorCounter();
            if (iconSearchField != null) iconSearchField.updateCursorCounter();
        }

        @Override
        public void onGuiClosed() { Keyboard.enableRepeatEvents(false); }

        @Override
        public boolean doesGuiPauseGame() { return false; }
    }
}
