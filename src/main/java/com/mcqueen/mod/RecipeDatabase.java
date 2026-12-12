package com.mcqueen.mod;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class RecipeDatabase {

    public enum RecipeType {
        CRAFTING,
        FORGE,
        INFO
    }

    public static class IngredientSlot {
        public final String itemId;
        public final String displayName;
        public final int count;
        public final String iconId;
        public final int iconMeta;
        private ItemStack cachedStack;

        public IngredientSlot(String itemId, String displayName, int count, String iconId, int iconMeta) {
            this.itemId = itemId == null ? "" : itemId;
            this.displayName = displayName == null ? "" : displayName;
            this.count = Math.max(1, count);
            this.iconId = iconId == null ? "minecraft:paper" : iconId;
            this.iconMeta = iconMeta;
        }

        public ItemStack getIconStack() {
            if (cachedStack == null) {
                cachedStack = resolveItemStack(iconId, iconMeta);
            }
            return cachedStack;
        }
    }

    public static class RecipeEntry {
        public final String id;
        public final String displayName;
        public final String cleanName;
        public final String category;
        public final String iconId;
        public final int iconMeta;
        public final RecipeType type;
        public final String forgeTime;
        public final IngredientSlot[] grid = new IngredientSlot[9];
        public final List<IngredientSlot> forgeInputs = new ArrayList<IngredientSlot>();
        public final List<String> lore = new ArrayList<String>();
        private ItemStack cachedStack;

        public RecipeEntry(String id, String displayName, String category, String iconId, int iconMeta, RecipeType type, String forgeTime) {
            this.id = id;
            this.displayName = displayName;
            this.cleanName = CrystalState.stripClean(displayName);
            this.category = category;
            this.iconId = iconId;
            this.iconMeta = iconMeta;
            this.type = type;
            this.forgeTime = forgeTime == null ? "" : forgeTime;
        }

        public ItemStack getIconStack() {
            if (cachedStack == null) {
                cachedStack = resolveItemStack(iconId, iconMeta);
            }
            return cachedStack;
        }
    }

    private final List<RecipeEntry> allEntries = new ArrayList<RecipeEntry>();
    private final Map<String, RecipeEntry> byId = new HashMap<String, RecipeEntry>();
    private final File customFolder;
    private int customCount = 0;

    public RecipeDatabase() {
        File cfgDir = new File(Minecraft.getMinecraft().mcDataDir, "config");
        this.customFolder = new File(cfgDir, "mcqueen_recipes");
        if (!this.customFolder.exists()) {
            this.customFolder.mkdirs();
        }
        reloadAll();
    }

    public void reloadAll() {
        allEntries.clear();
        byId.clear();
        customCount = 0;
        loadBuiltInRecipes();
        loadCustomJsonFolder();
        Collections.sort(allEntries, new Comparator<RecipeEntry>() {
            @Override
            public int compare(RecipeEntry a, RecipeEntry b) {
                return a.cleanName.compareTo(b.cleanName);
            }
        });
    }

    public int getTotalCount() {
        return allEntries.size();
    }

    public int getCustomCount() {
        return customCount;
    }

    public String getCustomFolderPath() {
        return "config/mcqueen_recipes/";
    }

    public List<RecipeEntry> search(String query) {
        if (query == null || query.trim().isEmpty()) {
            return allEntries;
        }
        String q = query.trim().toLowerCase(Locale.US);
        String[] tokens = q.split("\\s+");
        List<RecipeEntry> matches = new ArrayList<RecipeEntry>();
        for (int i = 0; i < allEntries.size(); i++) {
            RecipeEntry e = allEntries.get(i);
            boolean ok = true;
            for (String tok : tokens) {
                if (!e.cleanName.contains(tok) && !e.category.toLowerCase(Locale.US).contains(tok) && !e.id.toLowerCase(Locale.US).contains(tok)) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                matches.add(e);
            }
        }
        return matches;
    }

    public RecipeEntry findById(String id) {
        if (id == null || id.isEmpty()) return null;
        return byId.get(id.toUpperCase(Locale.US));
    }

    public RecipeEntry findByIngredient(IngredientSlot slot) {
        if (slot == null) return null;
        if (!slot.itemId.isEmpty()) {
            RecipeEntry exact = findById(slot.itemId);
            if (exact != null) return exact;
        }
        String clean = CrystalState.stripClean(slot.displayName);
        if (clean.isEmpty()) return null;
        for (int i = 0; i < allEntries.size(); i++) {
            RecipeEntry e = allEntries.get(i);
            if (e.cleanName.equals(clean)) {
                return e;
            }
        }
        return null;
    }

    public Map<String, Integer> computeBaseMaterials(RecipeEntry entry) {
        Map<String, Integer> totals = new LinkedHashMap<String, Integer>();
        if (entry == null) return totals;
        accumulateMaterials(entry, 1, 0, totals);
        return totals;
    }

    private void accumulateMaterials(RecipeEntry entry, int mult, int depth, Map<String, Integer> totals) {
        List<IngredientSlot> inputs = new ArrayList<IngredientSlot>();
        if (entry.type == RecipeType.FORGE) {
            inputs.addAll(entry.forgeInputs);
        } else if (entry.type == RecipeType.CRAFTING) {
            for (int i = 0; i < 9; i++) {
                if (entry.grid[i] != null) inputs.add(entry.grid[i]);
            }
        }

        for (IngredientSlot slot : inputs) {
            int needed = slot.count * mult;
            RecipeEntry sub = (depth < 4) ? findByIngredient(slot) : null;
            if (sub != null && sub != entry && sub.type != RecipeType.INFO) {
                accumulateMaterials(sub, needed, depth + 1, totals);
            } else {
                String label = CrystalState.stripClean(slot.displayName);
                if (label.isEmpty()) label = slot.itemId;
                // Preserve clean readable casing from displayName
                String pretty = slot.displayName.replaceAll("§.", "").trim();
                if (pretty.isEmpty()) pretty = label;
                Integer cur = totals.get(pretty);
                totals.put(pretty, (cur == null ? 0 : cur) + needed);
            }
        }
    }

    private void register(RecipeEntry entry) {
        String key = entry.id.toUpperCase(Locale.US);
        if (byId.containsKey(key)) {
            RecipeEntry old = byId.get(key);
            allEntries.remove(old);
        }
        byId.put(key, entry);
        allEntries.add(entry);
    }

    private static IngredientSlot ing(String id, String name, int count, String icon, int meta) {
        return new IngredientSlot(id, name, count, icon, meta);
    }

    private static IngredientSlot ing(String id, String name, int count, String icon) {
        return new IngredientSlot(id, name, count, icon, 0);
    }

    private RecipeEntry forge(String id, String name, String cat, String icon, int meta, String time, String[] loreLines, IngredientSlot... inputs) {
        RecipeEntry e = new RecipeEntry(id, name, cat, icon, meta, RecipeType.FORGE, time);
        for (IngredientSlot s : inputs) {
            if (s != null) e.forgeInputs.add(s);
        }
        if (loreLines != null) {
            for (String l : loreLines) e.lore.add(l);
        }
        register(e);
        return e;
    }

    private RecipeEntry craft(String id, String name, String cat, String icon, int meta, String[] loreLines, IngredientSlot[] gridSlots) {
        RecipeEntry e = new RecipeEntry(id, name, cat, icon, meta, RecipeType.CRAFTING, "");
        for (int i = 0; i < 9 && i < gridSlots.length; i++) {
            e.grid[i] = gridSlots[i];
        }
        if (loreLines != null) {
            for (String l : loreLines) e.lore.add(l);
        }
        register(e);
        return e;
    }

    private RecipeEntry info(String id, String name, String cat, String icon, int meta, String... loreLines) {
        RecipeEntry e = new RecipeEntry(id, name, cat, icon, meta, RecipeType.INFO, "");
        if (loreLines != null) {
            for (String l : loreLines) e.lore.add(l);
        }
        register(e);
        return e;
    }

    private void loadBuiltInRecipes() {
        // --- FORGE MATERIALS (Dwarven Mines / Crystal Hollows) ---
        forge("REFINED_DIAMOND", "§5Refined Diamond", "Forge", "minecraft:diamond", 0, "8h",
                new String[]{"§7HOTM Tier 2", "§7Core Forge material for drills & armor"},
                ing("ENCHANTED_DIAMOND_BLOCK", "§9Enchanted Diamond Block", 2, "minecraft:diamond_block"));

        forge("REFINED_MITHRIL", "§5Refined Mithril", "Forge", "minecraft:prismarine_crystals", 0, "6h",
                new String[]{"§7HOTM Tier 2", "§7Core Forge material for Mithril & Divan gear"},
                ing("ENCHANTED_MITHRIL", "§aEnchanted Mithril", 160, "minecraft:prismarine_crystals"));

        forge("REFINED_TITANIUM", "§5Refined Titanium", "Forge", "minecraft:iron_ingot", 0, "12h",
                new String[]{"§7HOTM Tier 2", "§7Used in Titanium Drills & Plates"},
                ing("ENCHANTED_TITANIUM", "§9Enchanted Titanium", 16, "minecraft:iron_ingot"));

        forge("GOLDEN_PLATE", "§9Golden Plate", "Forge", "minecraft:light_weighted_pressure_plate", 0, "6h",
                new String[]{"§7HOTM Tier 3"},
                ing("ENCHANTED_GOLD_BLOCK", "§9Enchanted Gold Block", 2, "minecraft:gold_block"),
                ing("GLACITE_JEWEL", "§9Glacite Jewel", 5, "minecraft:prismarine_shard"),
                ing("REFINED_DIAMOND", "§5Refined Diamond", 1, "minecraft:diamond"));

        forge("MITHRIL_PLATE", "§5Mithril Plate", "Forge", "minecraft:heavy_weighted_pressure_plate", 0, "18h",
                new String[]{"§7HOTM Tier 3"},
                ing("REFINED_MITHRIL", "§5Refined Mithril", 5, "minecraft:prismarine_crystals"),
                ing("GOLDEN_PLATE", "§9Golden Plate", 1, "minecraft:light_weighted_pressure_plate"),
                ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 1, "minecraft:iron_block"),
                ing("REFINED_TITANIUM", "§5Refined Titanium", 1, "minecraft:iron_ingot"));

        forge("DRILL_ENGINE", "§9Drill Motor", "Forge", "minecraft:piston", 0, "1d 6h",
                new String[]{"§7HOTM Tier 3"},
                ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 1, "minecraft:iron_block"),
                ing("ENCHANTED_REDSTONE_BLOCK", "§9Enchanted Redstone Block", 3, "minecraft:redstone_block"),
                ing("GOLDEN_PLATE", "§9Golden Plate", 1, "minecraft:light_weighted_pressure_plate"),
                ing("TREASURITE", "§5Treasurite", 10, "minecraft:dye", 12));

        forge("FUEL_TANK", "§9Fuel Tank", "Forge", "minecraft:bucket", 0, "10h",
                new String[]{"§7HOTM Tier 3"},
                ing("ENCHANTED_COAL_BLOCK", "§9Enchanted Coal Block", 2, "minecraft:coal_block"));

        forge("GEMSTONE_MIXTURE", "§9Gemstone Mixture", "Forge", "minecraft:stained_glass_pane", 2, "4h",
                new String[]{"§7HOTM Tier 4", "§7Used in Divan Armor & Gemstone Drills"},
                ing("FINE_JADE_GEM", "§9Fine Jade Gemstone", 4, "minecraft:stained_glass", 5),
                ing("FINE_AMBER_GEM", "§9Fine Amber Gemstone", 4, "minecraft:stained_glass", 1),
                ing("FINE_AMETHYST_GEM", "§9Fine Amethyst Gemstone", 4, "minecraft:stained_glass", 10),
                ing("FINE_SAPPHIRE_GEM", "§9Fine Sapphire Gemstone", 4, "minecraft:stained_glass", 3),
                ing("SLUDGE_JUICE", "§aSludge Juice", 320, "minecraft:slime_ball"));

        // --- GEMSTONES ---
        IngredientSlot fRuby = ing("FINE_RUBY_GEM", "§9Fine Ruby Gemstone", 16, "minecraft:stained_glass", 14);
        craft("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", "Mining", "minecraft:stained_glass", 14,
                new String[]{"§780x Fine Ruby Gemstone", "§7Grants Health"},
                new IngredientSlot[]{null, fRuby, null, fRuby, fRuby, fRuby, null, fRuby, null});

        IngredientSlot fJade = ing("FINE_JADE_GEM", "§9Fine Jade Gemstone", 16, "minecraft:stained_glass", 5);
        craft("FLAWLESS_JADE_GEM", "§5Flawless Jade Gemstone", "Mining", "minecraft:stained_glass", 5,
                new String[]{"§780x Fine Jade Gemstone", "§7Grants Mining Fortune"},
                new IngredientSlot[]{null, fJade, null, fJade, fJade, fJade, null, fJade, null});

        IngredientSlot fAmber = ing("FINE_AMBER_GEM", "§9Fine Amber Gemstone", 16, "minecraft:stained_glass", 1);
        craft("FLAWLESS_AMBER_GEM", "§5Flawless Amber Gemstone", "Mining", "minecraft:stained_glass", 1,
                new String[]{"§780x Fine Amber Gemstone", "§7Grants Mining Speed"},
                new IngredientSlot[]{null, fAmber, null, fAmber, fAmber, fAmber, null, fAmber, null});

        IngredientSlot fTopaz = ing("FINE_TOPAZ_GEM", "§9Fine Topaz Gemstone", 16, "minecraft:stained_glass", 4);
        craft("FLAWLESS_TOPAZ_GEM", "§5Flawless Topaz Gemstone", "Mining", "minecraft:stained_glass", 4,
                new String[]{"§780x Fine Topaz Gemstone", "§7Grants Pristine"},
                new IngredientSlot[]{null, fTopaz, null, fTopaz, fTopaz, fTopaz, null, fTopaz, null});

        IngredientSlot fSapp = ing("FINE_SAPPHIRE_GEM", "§9Fine Sapphire Gemstone", 16, "minecraft:stained_glass", 3);
        craft("FLAWLESS_SAPPHIRE_GEM", "§5Flawless Sapphire Gemstone", "Mining", "minecraft:stained_glass", 3,
                new String[]{"§780x Fine Sapphire Gemstone", "§7Grants Intelligence"},
                new IngredientSlot[]{null, fSapp, null, fSapp, fSapp, fSapp, null, fSapp, null});

        IngredientSlot fJasper = ing("FINE_JASPER_GEM", "§9Fine Jasper Gemstone", 16, "minecraft:stained_glass", 2);
        craft("FLAWLESS_JASPER_GEM", "§5Flawless Jasper Gemstone", "Mining", "minecraft:stained_glass", 2,
                new String[]{"§780x Fine Jasper Gemstone", "§7Grants Strength"},
                new IngredientSlot[]{null, fJasper, null, fJasper, fJasper, fJasper, null, fJasper, null});

        forge("PERFECT_TOPAZ_GEM", "§6Perfect Topaz Gemstone", "Forge", "minecraft:stained_glass", 4, "20h",
                new String[]{"§7HOTM Tier 2", "§7Max Pristine gemstone"},
                ing("FLAWLESS_TOPAZ_GEM", "§5Flawless Topaz Gemstone", 5, "minecraft:stained_glass", 4),
                ing("TOPAZ_CRYSTAL", "§5Topaz Crystal", 1, "minecraft:nether_star"));

        forge("PERFECT_JADE_GEM", "§6Perfect Jade Gemstone", "Forge", "minecraft:stained_glass", 5, "20h",
                new String[]{"§7HOTM Tier 2", "§7Max Mining Fortune gemstone"},
                ing("FLAWLESS_JADE_GEM", "§5Flawless Jade Gemstone", 5, "minecraft:stained_glass", 5),
                ing("JADE_CRYSTAL", "§5Jade Crystal", 1, "minecraft:nether_star"));

        forge("PERFECT_AMBER_GEM", "§6Perfect Amber Gemstone", "Forge", "minecraft:stained_glass", 1, "20h",
                new String[]{"§7HOTM Tier 2", "§7Max Mining Speed gemstone"},
                ing("FLAWLESS_AMBER_GEM", "§5Flawless Amber Gemstone", 5, "minecraft:stained_glass", 1),
                ing("AMBER_CRYSTAL", "§5Amber Crystal", 1, "minecraft:nether_star"));

        // --- MINING ARMOR (Divan, Sorrow, Yog) ---
        forge("DIVAN_HELMET", "§6Helmet of Divan", "Mining", "minecraft:golden_helmet", 0, "23h",
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots (Jade, Amber, Topaz)"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 5, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        forge("DIVAN_CHESTPLATE", "§6Chestplate of Divan", "Mining", "minecraft:golden_chestplate", 0, "23h",
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots (Jade, Amber, Topaz)"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 8, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        forge("DIVAN_LEGGINGS", "§6Leggings of Divan", "Mining", "minecraft:golden_leggings", 0, "23h",
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots (Jade, Amber, Topaz)"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 7, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        forge("DIVAN_BOOTS", "§6Boots of Divan", "Mining", "minecraft:golden_boots", 0, "23h",
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots (Jade, Amber, Topaz)"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 4, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        IngredientSlot sorrow = ing("SORROW", "§9Sorrow", 3, "minecraft:ghast_tear");
        craft("SORROW_HELMET", "§6Sorrow Helmet", "Mining", "minecraft:chainmail_helmet", 0,
                new String[]{"§715x Sorrow (from Ghosts)", "§7Topaz + Universal Gemstone Slots"},
                new IngredientSlot[]{sorrow, sorrow, sorrow, sorrow, null, sorrow, null, null, null});
        craft("SORROW_CHESTPLATE", "§6Sorrow Chestplate", "Mining", "minecraft:chainmail_chestplate", 0,
                new String[]{"§724x Sorrow (from Ghosts)", "§7Topaz + Universal Gemstone Slots"},
                new IngredientSlot[]{sorrow, null, sorrow, sorrow, sorrow, sorrow, sorrow, sorrow, sorrow});
        craft("SORROW_LEGGINGS", "§6Sorrow Leggings", "Mining", "minecraft:chainmail_leggings", 0,
                new String[]{"§721x Sorrow (from Ghosts)", "§7Topaz + Universal Gemstone Slots"},
                new IngredientSlot[]{sorrow, sorrow, sorrow, sorrow, null, sorrow, sorrow, null, sorrow});
        craft("SORROW_BOOTS", "§6Sorrow Boots", "Mining", "minecraft:chainmail_boots", 0,
                new String[]{"§712x Sorrow (from Ghosts)", "§7Topaz + Universal Gemstone Slots"},
                new IngredientSlot[]{null, null, null, sorrow, null, sorrow, sorrow, null, sorrow});

        IngredientSlot hardStone = ing("ENCHANTED_HARD_STONE", "§aEnchanted Hard Stone", 10, "minecraft:stone");
        IngredientSlot yoggie = ing("YOGGIE", "§aYoggie", 10, "minecraft:magma_cream");
        craft("YOG_CHESTPLATE", "§5Yog Chestplate", "Mining", "minecraft:leather_chestplate", 0,
                new String[]{"§7Hard Stone Collection V", "§7Full Set Bonus: Magma Fields Heat Immunity"},
                new IngredientSlot[]{yoggie, null, yoggie, hardStone, yoggie, hardStone, yoggie, hardStone, yoggie});

        // --- DRILLS & GAUNTLET ---
        forge("GEMSTONE_GAUNTLET", "§6Gemstone Gauntlet", "Mining", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 6", "§7Breaking Power 8 + 5 Gemstone Slots"},
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 8, "minecraft:stained_glass", 14),
                ing("ENCHANTED_GOLD_BLOCK", "§9Enchanted Gold Block", 16, "minecraft:gold_block"));

        forge("RUBY_DRILL_TX15", "§9Ruby Drill TX-15", "Mining", "minecraft:prismarine_shard", 0, "1h",
                new String[]{"§7HOTM Tier 3", "§7Breaking Power 7"},
                ing("FUEL_TANK", "§9Fuel Tank", 1, "minecraft:bucket"),
                ing("DRILL_ENGINE", "§9Drill Motor", 1, "minecraft:piston"),
                ing("FINE_RUBY_GEM", "§9Fine Ruby Gemstone", 6, "minecraft:stained_glass", 14));

        forge("GEMSTONE_DRILL_LT522", "§9Gemstone Drill LT-522", "Mining", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 4", "§7Breaking Power 8"},
                ing("RUBY_DRILL_TX15", "§9Ruby Drill TX-15", 1, "minecraft:prismarine_shard"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 3, "minecraft:stained_glass_pane", 2));

        forge("TOPAZ_DRILL_KGR12", "§5Topaz Drill KGR-12", "Mining", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 5", "§7Breaking Power 9"},
                ing("GEMSTONE_DRILL_LT522", "§9Gemstone Drill LT-522", 1, "minecraft:prismarine_shard"),
                ing("FLAWLESS_TOPAZ_GEM", "§5Flawless Topaz Gemstone", 1, "minecraft:stained_glass", 4),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 3, "minecraft:stained_glass_pane", 2),
                ing("MAGMA_CORE", "§9Magma Core", 8, "minecraft:magma_cream"));

        forge("JASPER_DRILL_X", "§5Jasper Drill X", "Mining", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 6", "§7Breaking Power 9 + Extra Gemstone Fortune"},
                ing("TOPAZ_DRILL_KGR12", "§5Topaz Drill KGR-12", 1, "minecraft:prismarine_shard"),
                ing("FLAWLESS_JASPER_GEM", "§5Flawless Jasper Gemstone", 1, "minecraft:stained_glass", 2),
                ing("TREASURITE", "§5Treasurite", 100, "minecraft:dye", 12),
                ing("MAGMA_CORE", "§9Magma Core", 16, "minecraft:magma_cream"));

        forge("TITANIUM_DRILL_355", "§5Titanium Drill DR-X355", "Mining", "minecraft:prismarine_shard", 0, "2d 16h",
                new String[]{"§7HOTM Tier 5", "§7Breaking Power 7"},
                ing("DRILL_ENGINE", "§9Drill Motor", 1, "minecraft:piston"),
                ing("FUEL_TANK", "§9Fuel Tank", 1, "minecraft:bucket"),
                ing("GOLDEN_PLATE", "§9Golden Plate", 6, "minecraft:light_weighted_pressure_plate"),
                ing("REFINED_TITANIUM", "§5Refined Titanium", 10, "minecraft:iron_ingot"),
                ing("REFINED_MITHRIL", "§5Refined Mithril", 10, "minecraft:prismarine_crystals"));

        forge("TITANIUM_DRILL_655", "§6Titanium Drill DR-X655", "Mining", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 7", "§7Breaking Power 9 (Best non-Divan Drill)"},
                ing("TITANIUM_DRILL_555", "§5Titanium Drill DR-X555", 1, "minecraft:prismarine_shard"),
                ing("CORLEONITE", "§9Corleonite", 30, "minecraft:nether_star"),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14),
                ing("REFINED_DIAMOND", "§5Refined Diamond", 5, "minecraft:diamond"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 16, "minecraft:stained_glass_pane", 2),
                ing("REFINED_TITANIUM", "§5Refined Titanium", 32, "minecraft:iron_ingot"),
                ing("MITHRIL_PLATE", "§5Mithril Plate", 2, "minecraft:heavy_weighted_pressure_plate"));

        forge("ARTIFACT_OF_POWER", "§5Artifact of Power", "Mining", "minecraft:emerald", 0, "30s",
                new String[]{"§7HOTM Tier 7", "§7Accessory with Gemstone Slots"},
                ing("RING_OF_POWER", "§9Ring of Power", 1, "minecraft:emerald"),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14),
                ing("FLAWLESS_JADE_GEM", "§5Flawless Jade Gemstone", 1, "minecraft:stained_glass", 5),
                ing("FLAWLESS_AMBER_GEM", "§5Flawless Amber Gemstone", 1, "minecraft:stained_glass", 1),
                ing("FLAWLESS_TOPAZ_GEM", "§5Flawless Topaz Gemstone", 1, "minecraft:stained_glass", 4),
                ing("FLAWLESS_SAPPHIRE_GEM", "§5Flawless Sapphire Gemstone", 1, "minecraft:stained_glass", 3));

        // --- SLAYER GEAR (Zombie, Enderman, Wolf) ---
        IngredientSlot visc = ing("REVENANT_VISCERA", "§9Revenant Viscera", 64, "minecraft:cooked_porkchop");
        IngredientSlot shardShred = ing("SHARD_OF_THE_SHREDDED", "§6Shard of the Shredded", 1, "minecraft:diamond");
        craft("AXE_OF_THE_SHREDDED", "§6Axe of the Shredded", "Slayer", "minecraft:diamond_axe", 0,
                new String[]{"§7Zombie Slayer 8", "§7Right-Click: Throw Axe"},
                new IngredientSlot[]{
                        shardShred, shardShred, visc,
                        shardShred, ing("REAPER_FALCHION", "§5Reaper Falchion", 1, "minecraft:diamond_sword"), visc,
                        shardShred, visc, null
                });

        craft("WARDEN_HELMET", "§6Warden Helmet", "Slayer", "minecraft:diamond_helmet", 0,
                new String[]{"§7Zombie Slayer 8", "§7Halves Speed for +20% base weapon damage per 25 Speed"},
                new IngredientSlot[]{
                        ing("REVIVED_HEART", "§5Revived Heart", 1, "minecraft:skull"),
                        ing("WARDEN_HEART", "§6Warden Heart", 1, "minecraft:skull"),
                        ing("REVIVED_HEART", "§5Revived Heart", 1, "minecraft:skull"),
                        ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 2, "minecraft:iron_block"),
                        null,
                        ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 2, "minecraft:iron_block"),
                        null, null, null
                });

        IngredientSlot healTissue = ing("ZOMBIE_HEART", "§9Enchanted Golden Carrot", 24, "minecraft:golden_carrot");
        craft("FLORID_ZOMBIE_SWORD", "§6Florid Zombie Sword", "Slayer", "minecraft:golden_sword", 0,
                new String[]{"§7Zombie Slayer", "§7Instant self + nearby healing (5 charges)"},
                new IngredientSlot[]{
                        null, healTissue, null,
                        null, ing("ORNATE_ZOMBIE_SWORD", "§5Ornate Zombie Sword", 1, "minecraft:golden_sword"), null,
                        null, ing("HEALING_TISSUE", "§9Healing Tissue", 24, "minecraft:paper"), null
                });

        IngredientSlot nullOvoid = ing("NULL_OVOID", "§9Null Ovoid", 16, "minecraft:ender_eye");
        IngredientSlot brai = ing("BRAIDED_GRIFFIN_FEATHER", "§9Braided Griffin Feather", 1, "minecraft:feather");
        craft("ATOMSPLIT_KATANA", "§6Atomsplit Katana", "Slayer", "minecraft:diamond_sword", 0,
                new String[]{"§7Enderman Slayer 6", "§7+300% Damage to Endermen & +400 Ferocity ability"},
                new IngredientSlot[]{
                        null, ing("NULL_BLADE", "§5Null Blade", 2, "minecraft:diamond_sword"), null,
                        null, ing("VORPAL_KATANA", "§5Vorpal Katana", 1, "minecraft:diamond_sword"), null,
                        null, ing("REFINED_MITHRIL", "§5Refined Mithril", 8, "minecraft:prismarine_crystals"), null
                });

        craft("FINAL_DESTINATION_CHESTPLATE", "§5Final Destination Chestplate", "Slayer", "minecraft:leather_chestplate", 0,
                new String[]{"§7Enderman Slayer 4", "§7Stacks Defense against Endermen with kills"},
                new IngredientSlot[]{
                        nullOvoid, null, nullOvoid,
                        nullOvoid, ing("NULL_ATOM", "§9Null Atom", 2, "minecraft:wooden_button"), nullOvoid,
                        nullOvoid, ing("ENCHANTED_OBSIDIAN", "§aEnchanted Obsidian", 32, "minecraft:obsidian"), nullOvoid
                });

        IngredientSlot qtz = ing("ENCHANTED_QUARTZ_BLOCK", "§9Enchanted Quartz Block", 32, "minecraft:quartz_block");
        IngredientSlot ovoid32 = ing("NULL_OVOID", "§9Null Ovoid", 32, "minecraft:ender_eye");
        craft("JUJU_SHORTBOW", "§5Juju Shortbow", "Slayer", "minecraft:bow", 0,
                new String[]{"§7Enderman Slayer 5", "§7Instant shoot + hits 3 mobs on impact"},
                new IngredientSlot[]{
                        null, ovoid32, ing("ENCHANTED_STRING", "§aEnchanted String", 64, "minecraft:string"),
                        qtz, null, ing("ENCHANTED_STRING", "§aEnchanted String", 64, "minecraft:string"),
                        null, ovoid32, ing("ENCHANTED_STRING", "§aEnchanted String", 64, "minecraft:string")
                });

        craft("TERMINATOR", "§6Terminator", "Slayer", "minecraft:bow", 0,
                new String[]{"§7Enderman Slayer 7", "§7Shoots 3 arrows instantly (divides Crit Chance by 4)"},
                new IngredientSlot[]{
                        null, ing("JUDGEMENT_CORE", "§6Judgement Core", 1, "minecraft:skull"), ing("TARANTULA_SILK", "§9Tarantula Silk", 64, "minecraft:web"),
                        ing("TESSELLATED_ENDER_PEARL", "§9Tessellated Ender Pearl", 8, "minecraft:ender_pearl"), ing("BRAIDED_GRIFFIN_FEATHER", "§9Braided Griffin Feather", 4, "minecraft:feather"), ing("TARANTULA_SILK", "§9Tarantula Silk", 64, "minecraft:web"),
                        null, ing("NULL_BLADE", "§5Null Blade", 3, "minecraft:diamond_sword"), ing("TARANTULA_SILK", "§9Tarantula Silk", 64, "minecraft:web")
                });

        // --- DUNGEONS & COMBAT ---
        IngredientSlot diamHandle = ing("DIAMANTE_HANDLE", "§5Diamante's Handle", 1, "minecraft:diamond_horse_armor");
        craft("NECRON_CHESTPLATE", "§6Necron's Chestplate", "Dungeon", "minecraft:leather_chestplate", 0,
                new String[]{"§7Floor 7 Completion Required", "§7Top Berserk/Archer Chestplate"},
                new IngredientSlot[]{
                        diamHandle, diamHandle, diamHandle,
                        diamHandle, ing("WITHER_CHESTPLATE", "§6Wither Chestplate", 1, "minecraft:leather_chestplate"), diamHandle,
                        diamHandle, diamHandle, diamHandle
                });

        IngredientSlot lasr = ing("LASR_EYE", "§5L.A.S.R.'s Eye", 1, "minecraft:ender_eye");
        craft("HYPERION", "§6Hyperion", "Dungeon", "minecraft:iron_sword", 0,
                new String[]{"§7Floor 7 Completion Required", "§7Add 3 Wither Scrolls for Wither Impact"},
                new IngredientSlot[]{
                        lasr, lasr, lasr,
                        lasr, ing("NECRON_BLADE", "§6Necron's Blade (Unrefined)", 1, "minecraft:iron_sword"), lasr,
                        lasr, lasr, lasr
                });

        craft("ASPECT_OF_THE_VOID", "§5Aspect of the Void", "Utility", "minecraft:diamond_shovel", 0,
                new String[]{"§7Enderman Slayer 6", "§7Instant Transmission + Etherwarp capable"},
                new IngredientSlot[]{
                        null, ing("NULL_OVOID", "§9Null Ovoid", 16, "minecraft:ender_eye"), null,
                        null, ing("ASPECT_OF_THE_END", "§9Aspect of the End", 1, "minecraft:diamond_sword"), null,
                        null, ing("NULL_OVOID", "§9Null Ovoid", 16, "minecraft:ender_eye"), null
                });

        craft("ASPECT_OF_THE_END", "§9Aspect of the End", "Utility", "minecraft:diamond_sword", 0,
                new String[]{"§7Ender Pearl Collection VIII", "§7Teleports 8 blocks ahead"},
                new IngredientSlot[]{
                        null, ing("ENCHANTED_EYE_OF_ENDER", "§aEnchanted Eye of Ender", 16, "minecraft:ender_eye"), null,
                        null, ing("ENCHANTED_EYE_OF_ENDER", "§aEnchanted Eye of Ender", 16, "minecraft:ender_eye"), null,
                        null, ing("ENCHANTED_DIAMOND", "§aEnchanted Diamond", 1, "minecraft:diamond"), null
                });

        // --- CORE UTILITIES & MINIONS ---
        IngredientSlot eRed = ing("ENCHANTED_REDSTONE_BLOCK", "§9Enchanted Redstone Block", 1, "minecraft:redstone_block");
        craft("PERSONAL_COMPACTOR_4000", "§aPersonal Compactor 4000", "Utility", "minecraft:dropper", 0,
                new String[]{"§7Redstone Collection IX", "§7Auto-compacts items in inventory"},
                new IngredientSlot[]{
                        eRed, eRed, eRed,
                        eRed, ing("SUPER_COMPACTOR_3000", "§9Super Compactor 3000", 1, "minecraft:dropper"), eRed,
                        eRed, null, eRed
                });

        IngredientSlot eCobble = ing("ENCHANTED_COBBLESTONE", "§aEnchanted Cobblestone", 64, "minecraft:cobblestone");
        craft("SUPER_COMPACTOR_3000", "§9Super Compactor 3000", "Utility", "minecraft:dropper", 0,
                new String[]{"§7Cobblestone Collection X", "§7Minion upgrade -> Enchanted form"},
                new IngredientSlot[]{
                        eCobble, eCobble, eCobble,
                        eCobble, null, eCobble,
                        eCobble, ing("ENCHANTED_REDSTONE_BLOCK", "§9Enchanted Redstone Block", 1, "minecraft:redstone_block"), eCobble
                });

        // --- HELPFUL CRYSTAL HOLLOWS INFO CARDS ---
        info("WISHING_COMPASS", "§aWishing Compass", "Mining", "minecraft:compass", 0,
                "§7Obtained from Crystal Hollows Treasure Chests",
                "§7Points to the nearest uncollected Crystal structure",
                "§eMcQueen's mod automatically tracks this!");

        info("JUNGLE_KEY", "§5Jungle Key", "Mining", "minecraft:tripwire_hook", 0,
                "§7Drop from Key Guardian or buy from Odawa (Sludge Juice)",
                "§7Required to enter Jungle Temple for Amethyst Crystal");

        info("AUTOMATON_PARTS", "§9Automaton Parts (6 Total)", "Mining", "minecraft:repeater", 0,
                "§7Drops from Automatons in Precursor Remnants:",
                "§fControl Switch, Electron Transmitter, FTX 3070,",
                "§fRobotron Reflector, Superlite Motor, Synthetic Heart",
                "§7Give all 6 to Professor Robot for Sapphire Crystal");
    }

    // --- Custom NEU-Compatible JSON Folder Loader ---

    private void loadCustomJsonFolder() {
        File[] files = customFolder.listFiles();
        if (files == null) return;
        JsonParser parser = new JsonParser();

        for (File f : files) {
            if (f == null || !f.isFile() || !f.getName().toLowerCase(Locale.US).endsWith(".json")) continue;
            InputStreamReader reader = null;
            try {
                reader = new InputStreamReader(new FileInputStream(f), "UTF-8");
                JsonElement rootEl = parser.parse(reader);
                if (!rootEl.isJsonObject()) continue;
                JsonObject obj = rootEl.getAsJsonObject();

                String id = f.getName().substring(0, f.getName().length() - 5).toUpperCase(Locale.US);
                String name = getStr(obj, "displayname", id);
                String itemId = getStr(obj, "itemid", "minecraft:paper");
                int meta = obj.has("damage") ? obj.get("damage").getAsInt() : 0;

                RecipeEntry entry = null;

                // 1. Standard NEU 3x3 "recipe": { "A1": "ITEM:1", ... }
                if (obj.has("recipe") && obj.get("recipe").isJsonObject()) {
                    entry = new RecipeEntry(id, name, "Custom", itemId, meta, RecipeType.CRAFTING, "");
                    JsonObject rec = obj.getAsJsonObject("recipe");
                    String[] keys = {"A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"};
                    for (int i = 0; i < 9; i++) {
                        String val = getStr(rec, keys[i], "");
                        if (!val.isEmpty()) {
                            entry.grid[i] = parseNeuIngredient(val);
                        }
                    }
                }

                // 2. NEU "recipes" array (Forge or Crafting)
                if (entry == null && obj.has("recipes") && obj.get("recipes").isJsonArray()) {
                    JsonArray arr = obj.getAsJsonArray("recipes");
                    for (int i = 0; i < arr.size(); i++) {
                        if (!arr.get(i).isJsonObject()) continue;
                        JsonObject rObj = arr.get(i).getAsJsonObject();
                        String rType = getStr(rObj, "type", "").toLowerCase(Locale.US);
                        if (rType.equals("forge") && rObj.has("inputs") && rObj.get("inputs").isJsonArray()) {
                            String dur = rObj.has("duration") ? formatSeconds(rObj.get("duration").getAsInt()) : "";
                            entry = new RecipeEntry(id, name, "Custom", itemId, meta, RecipeType.FORGE, dur);
                            JsonArray ins = rObj.getAsJsonArray("inputs");
                            for (int j = 0; j < ins.size(); j++) {
                                entry.forgeInputs.add(parseNeuIngredient(ins.get(j).getAsString()));
                            }
                            break;
                        }
                    }
                }

                if (entry == null) {
                    entry = new RecipeEntry(id, name, "Custom", itemId, meta, RecipeType.INFO, "");
                }

                if (obj.has("lore") && obj.get("lore").isJsonArray()) {
                    JsonArray loreArr = obj.getAsJsonArray("lore");
                    int max = Math.min(loreArr.size(), 6);
                    for (int i = 0; i < max; i++) {
                        entry.lore.add(loreArr.get(i).getAsString());
                    }
                }

                register(entry);
                customCount++;
            } catch (Exception ignored) {
            } finally {
                if (reader != null) {
                    try {
                        reader.close();
                    } catch (Exception ignored) {
                    }
                }
            }
        }
    }

    private static IngredientSlot parseNeuIngredient(String token) {
        String id = token.trim();
        int count = 1;
        int colon = id.lastIndexOf(':');
        if (colon > 0 && colon < id.length() - 1) {
            try {
                count = Integer.parseInt(id.substring(colon + 1).trim());
                id = id.substring(0, colon).trim();
            } catch (NumberFormatException ignored) {
            }
        }
        String pretty = id.replace('_', ' ');
        return new IngredientSlot(id, "§f" + pretty, count, "minecraft:paper", 0);
    }

    private static String formatSeconds(int sec) {
        if (sec <= 0) return "";
        if (sec < 60) return sec + "s";
        int mins = sec / 60;
        if (mins < 60) return mins + "m";
        int hrs = mins / 60;
        if (hrs < 24) return hrs + "h";
        int days = hrs / 24;
        int remH = hrs % 24;
        return remH > 0 ? (days + "d " + remH + "h") : (days + "d");
    }

    private static String getStr(JsonObject obj, String key, String def) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return def;
        try {
            return obj.get(key).getAsString();
        } catch (Exception e) {
            return def;
        }
    }

    public static ItemStack resolveItemStack(String itemId, int meta) {
        if (itemId != null && !itemId.trim().isEmpty()) {
            String key = itemId.trim();
            Item item = Item.getByNameOrId(key);
            if (item == null && !key.contains(":")) {
                item = Item.getByNameOrId("minecraft:" + key);
            }
            if (item != null) {
                return new ItemStack(item, 1, Math.max(0, meta));
            }
        }
        return new ItemStack(Items.paper, 1, 0);
    }
}