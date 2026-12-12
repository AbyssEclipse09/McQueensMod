package com.mcqueen.mod;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class IconLibrary {

    public static class IconEntry {
        public final String id;
        public final String label;
        public final String category;
        public final String searchKey;
        private ItemStack cachedStack;

        public IconEntry(String id, String label, String category, ItemStack stack) {
            this.id = id;
            this.label = label;
            this.category = category;
            this.searchKey = (label + " " + id + " " + category).toLowerCase(Locale.US);
            this.cachedStack = stack;
        }

        public ItemStack getStack(RecipeDatabase recipeDb) {
            if (cachedStack == null) {
                cachedStack = resolveIcon(id, recipeDb);
            }
            return cachedStack;
        }
    }

    private static final Map<String, String> SKULL_TEXTURES = new HashMap<String, String>();
    private static final Map<String, String> SKULL_UUIDS = new HashMap<String, String>();
    private static final Map<String, ItemStack> ICON_CACHE = new HashMap<String, ItemStack>();

    private static final List<IconEntry> SKYBLOCK_ICONS = new ArrayList<IconEntry>();
    private static final List<IconEntry> VANILLA_ICONS = new ArrayList<IconEntry>();
    private static boolean initialized = false;

    public static void init() {
        if (initialized) return;
        initialized = true;
        registerSkyBlockHeads();
        registerCuratedVanilla();
        registerAllVanillaItems();
    }

    private static void addSkull(String key, String label, String uuid, String base64) {
        SKULL_TEXTURES.put(key, base64);
        SKULL_UUIDS.put(key, uuid);
        String fullId = "skull:" + key;
        ItemStack stack = createSkullStack(uuid, base64);
        ICON_CACHE.put(fullId, stack);
        SKYBLOCK_ICONS.add(new IconEntry(fullId, label, "SkyBlock", stack));
    }

    private static void addCuratedVanilla(String itemId, int meta, String label) {
        String fullId = meta > 0 ? (itemId + ":" + meta) : itemId;
        ItemStack stack = resolveVanilla(itemId, meta);
        SKYBLOCK_ICONS.add(new IconEntry(fullId, label, "SkyBlock", stack));
    }

    private static void registerSkyBlockHeads() {
        // Real SkyBlock / Minecraft-Heads Base64 skull textures for NEU-style quick buttons
        addSkull("hub", "SkyBlock Hub Globe", "11111111-2222-3333-4444-555555550001",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOThkYWExZTNlZDk0ZmYzZTMzZTFkNGM2ZTQzZjAyNGM0N2Q3OGE1N2JhNGQzOGU3NWU3YzkyNjQxMDYifX19");
        addSkull("island", "Private Island", "11111111-2222-3333-4444-555555550002",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYzljODg4MWU0MjkxNWE5ZDI5YmI2MWExNmZiMjZkMDU5OTEzMmE0ZDI2NWRmNWI0MzljM2Q3OTJhY2Q1NiJ9fX0=");
        addSkull("dungeon_hub", "Dungeon Hub", "11111111-2222-3333-4444-555555550003",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvM2U0ZjQ5NTM1YTI3NmFhY2M0ZGM4NDEzM2JmZTgxYmU1ZjJhNDc5OWE0YzA0ZDlhNGRkYjcyZDgxOWVmZTMwIn19fQ==");
        addSkull("nucleus", "Crystal Nucleus", "11111111-2222-3333-4444-555555550004",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZjM5ZTIwNzU5YTRiNjY2ZjM1YjQ0ZTMxNmEzYTM3Y2U3OGU3MmFlN2YyMDFlMWI5YTJmYjI1MmEzYjI2NyJ9fX0=");
        addSkull("hollows", "Crystal Hollows", "11111111-2222-3333-4444-555555550005",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMjY5Y2E1ZGY0ZjI5N2FkZWI0YzRkZDE2YTQ4NDg1ZjRjYTNjOWM5ZjNhYjQyYzc1N2I2ZDM0NjQ0NzQ0OCJ9fX0=");
        addSkull("dwarven", "Dwarven Mines", "11111111-2222-3333-4444-555555550006",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTY5YTM5Y2E5NWZmNzQ5YjI5MTQ5YjU4NTJmOTRmMzI5NDMzMWI2NWY2ZTZhYmU5YmI4NzNhNTc2In19fQ==");
        addSkull("forge", "Dwarven Forge", "11111111-2222-3333-4444-555555550007",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzI0MzE5MTFmNDE3OGI0ZDJiNDEzYWE3ZjVjNzhhZTQ0NDdmZTkyNDY5NDNjMzFkZjMxMTYzYzEyMjMyIn19fQ==");
        addSkull("bazaar", "Bazaar Coins", "11111111-2222-3333-4444-555555550008",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTM2YzVjYmQ1NDZhMjVlOGM0NGE5OTY3ZTY4Nzg4YzYwM2Q3NDI3ZTM5YTI5Mjg4MzI0ZmQ0YmU5NmZmIn19fQ==");
        addSkull("auction", "Auction House", "11111111-2222-3333-4444-555555550009",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZTM2ZTk0ZjZjMzRhMzU0NjVmY2U0YTkwZjJlMjU5NzYzODllYjk3MDlhMTIyNzM1NzRmZjcwZmQ0ZGFhNjg1MiJ9fX0=");
        addSkull("storage", "Backpack Storage", "11111111-2222-3333-4444-555555550010",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvODM1MWU1MDU5ODk4MzhlMjcyODdlN2FmYmM3Zjk3ZTc5NmNhYjVmMzU5OGE3NjE2MGMxMzFjOTQwZDBjNSJ9fX0=");
        addSkull("pets", "Pets Menu", "11111111-2222-3333-4444-555555550011",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNjlkMWQzMTEzZWM0M2FjMjk2MWRkNTlmMjgxNzVmYjQ3MTg4NzNjNmM0NDhkZmNhODcyMjMxN2Q2NyJ9fX0=");
        addSkull("crimson", "Crimson Isle", "11111111-2222-3333-4444-555555550012",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvY2I5YzA3NTUxZGU2MDcyNjI3NmRhZjY2NjUyMWM4ZmI0NmNlOTgxYzQ5ZDg4MjM3YWRkODk4YmQ1YzY4NyJ9fX0=");
        addSkull("end", "The End", "11111111-2222-3333-4444-555555550013",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzg0MGI3N2Q1YjI1NWQ2OGE5MzU5ZjI2OTY2ZjI2ZjE5MzYyZTQ3ZWE2MmIyNTc4ZjQ1M2VlYjQyYyJ9fX0=");
        addSkull("garden", "Garden Warp", "11111111-2222-3333-4444-555555550014",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvY2M5YTI0OTVlOTM5NWIyZDIwOWJmZTRkNWQ4MGUxMWYxZTRhZDA0MzE0ZjM5OTk1MzE5YTMxMjQ2In19fQ==");
        addSkull("slayer", "Maddox Batphone", "11111111-2222-3333-4444-555555550015",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZGE5MWRhYjgzOTFhZjVmZGE1NGJjZDJjMGI4OGI5ZDRmOTY5YTY0ZWRmZTM5MTNkYjcyYjY1In19fQ==");
        addSkull("accessory", "Accessory Bag", "11111111-2222-3333-4444-555555550016",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOTYxYTkxOGMwYzQ5YmE4ZDA1M2U1MjJjYjkxYWJjNzQ2ODkzNjdiNGQ4YWEwNmJmYzFiYTkxNTQ3MzA5ODVmZiJ9fX0=");
        addSkull("sacks", "Sacks of Sacks", "11111111-2222-3333-4444-555555550017",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMzliY2Y2YjBhNGYxOWVmNmFhNzFlYTY4MWU4NjRhMzQ2MjhlZDAyMzJlNGE3YzNkZDM1NTc0NGU5Y2MifX19");
        addSkull("museum", "Museum Warp", "11111111-2222-3333-4444-555555550018",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNDUxZGU4ZDRiMzkxNzk2MmY2NzQyY2Q0NDc4NGUwYzIyYTllNDkxM2YyMzIzMmJmMmRhY2M0MDFjIn19fQ==");
        addSkull("settings", "McQueen Settings", "11111111-2222-3333-4444-555555550019",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMTYzYmNhZjZkMjY3OWQ4ZDdkOWJmNmE0NzRhNDhhNzdhOGU5MTc0N2ExMDg0YzA5MjU2ZWJjODZjYjc0ODExIn19fQ==");
        addSkull("bank", "Personal Bank", "11111111-2222-3333-4444-555555550020",
                "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvMjA5Mjk5YTExN2JlZTg4ZDMyNjJmNmFiOTgyMTFmYmI0N2U3YmNiYzQ3ZmY0YjY0OWZiIn19fQ==");
    }

    private static void registerCuratedVanilla() {
        addCuratedVanilla("minecraft:nether_star", 0, "SkyBlock Menu Star");
        addCuratedVanilla("minecraft:crafting_table", 0, "Crafting Table");
        addCuratedVanilla("minecraft:ender_chest", 0, "Ender Chest");
        addCuratedVanilla("minecraft:chest", 0, "Storage Chest");
        addCuratedVanilla("minecraft:gold_ingot", 0, "Bazaar Gold");
        addCuratedVanilla("minecraft:emerald", 0, "Auction Emerald");
        addCuratedVanilla("minecraft:diamond_chestplate", 0, "Wardrobe Armor");
        addCuratedVanilla("minecraft:leather_chestplate", 0, "Leather Wardrobe");
        addCuratedVanilla("minecraft:golden_chestplate", 0, "Divan Chestplate");
        addCuratedVanilla("minecraft:bone", 0, "Pets Bone");
        addCuratedVanilla("minecraft:clock", 0, "SkyBlock Calendar");
        addCuratedVanilla("minecraft:compass", 0, "Wishing Compass");
        addCuratedVanilla("minecraft:prismarine_shard", 0, "Gemstone Drill");
        addCuratedVanilla("minecraft:prismarine_crystals", 0, "Mithril Crystals");
        addCuratedVanilla("minecraft:diamond_pickaxe", 0, "Mining Pickaxe");
        addCuratedVanilla("minecraft:diamond_sword", 0, "Combat Sword");
        addCuratedVanilla("minecraft:diamond_axe", 0, "Slayer Axe");
        addCuratedVanilla("minecraft:diamond_shovel", 0, "Aspect of the Void");
        addCuratedVanilla("minecraft:bow", 0, "Shortbow");
        addCuratedVanilla("minecraft:blaze_rod", 0, "Blaze Wand");
        addCuratedVanilla("minecraft:ender_pearl", 0, "Warp Pearl");
        addCuratedVanilla("minecraft:ender_eye", 0, "Dungeon Eye");
        addCuratedVanilla("minecraft:anvil", 0, "Anvil / Reforge");
        addCuratedVanilla("minecraft:enchanting_table", 0, "Enchanting Table");
        addCuratedVanilla("minecraft:brewing_stand", 0, "Potion Brewer");
        addCuratedVanilla("minecraft:fishing_rod", 0, "Fishing Rod");
        addCuratedVanilla("minecraft:golden_hoe", 0, "Farming Hoe");
        addCuratedVanilla("minecraft:barrier", 0, "Clear / Stop");
        addCuratedVanilla("minecraft:beacon", 0, "Waypoints Beacon");
        addCuratedVanilla("minecraft:map", 0, "Route Map");
        addCuratedVanilla("minecraft:book", 0, "Recipe Book");
        addCuratedVanilla("minecraft:experience_bottle", 0, "XP / Skills");
        addCuratedVanilla("minecraft:potion", 0, "Booster / Potions");
        addCuratedVanilla("minecraft:ghast_tear", 0, "Sorrow Drop");
        addCuratedVanilla("minecraft:tripwire_hook", 0, "Jungle Key");
        addCuratedVanilla("minecraft:stained_glass", 14, "Ruby Gemstone");
        addCuratedVanilla("minecraft:stained_glass", 5, "Jade Gemstone");
        addCuratedVanilla("minecraft:stained_glass", 1, "Amber Gemstone");
        addCuratedVanilla("minecraft:stained_glass", 4, "Topaz Gemstone");
        addCuratedVanilla("minecraft:stained_glass", 3, "Sapphire Gemstone");
        addCuratedVanilla("minecraft:stained_glass", 10, "Amethyst Gemstone");
        addCuratedVanilla("minecraft:stained_glass", 2, "Jasper Gemstone");
    }

    private static void registerAllVanillaItems() {
        VANILLA_ICONS.clear();
        for (ResourceLocation rl : Item.itemRegistry.getKeys()) {
            if (rl == null) continue;
            Item item = Item.itemRegistry.getObject(rl);
            if (item == null) continue;
            String id = rl.toString();
            String nice = formatResourceName(rl.getResourcePath());
            VANILLA_ICONS.add(new IconEntry(id, nice, "Vanilla", new ItemStack(item, 1, 0)));
        }
        Collections.sort(VANILLA_ICONS, new Comparator<IconEntry>() {
            @Override
            public int compare(IconEntry a, IconEntry b) {
                return a.label.compareToIgnoreCase(b.label);
            }
        });
    }

    public static List<IconEntry> getSkyBlockIcons() {
        init();
        return SKYBLOCK_ICONS;
    }

    public static List<IconEntry> getVanillaIcons() {
        init();
        return VANILLA_ICONS;
    }

    public static List<IconEntry> searchIcons(int tab, String query, RecipeDatabase recipeDb) {
        init();
        String q = (query == null) ? "" : query.trim().toLowerCase(Locale.US);
        List<IconEntry> out = new ArrayList<IconEntry>();

        if (tab == 0) {
            for (int i = 0; i < SKYBLOCK_ICONS.size(); i++) {
                IconEntry e = SKYBLOCK_ICONS.get(i);
                if (q.isEmpty() || e.searchKey.contains(q)) out.add(e);
            }
        } else if (tab == 1) {
            for (int i = 0; i < VANILLA_ICONS.size(); i++) {
                IconEntry e = VANILLA_ICONS.get(i);
                if (q.isEmpty() || e.searchKey.contains(q)) out.add(e);
            }
        } else if (tab == 2 && recipeDb != null) {
            List<RecipeDatabase.RecipeEntry> matches = recipeDb.search(q, "Any", "Any", null);
            int limit = Math.min(matches.size(), 300);
            for (int i = 0; i < limit; i++) {
                RecipeDatabase.RecipeEntry re = matches.get(i);
                out.add(new IconEntry("repo:" + re.id, re.cleanName, re.category, re.getIconStack()));
            }
        }
        return out;
    }

    public static ItemStack resolveIcon(String spec, RecipeDatabase recipeDb) {
        init();
        if (spec == null || spec.trim().isEmpty()) {
            return new ItemStack(Items.nether_star, 1, 0);
        }
        String key = spec.trim();

        if (key.startsWith("repo:")) {
            if (recipeDb != null) {
                RecipeDatabase.RecipeEntry e = recipeDb.findById(key.substring(5));
                if (e != null) return e.getIconStack();
            }
            return new ItemStack(Items.paper, 1, 0);
        }

        ItemStack cached = ICON_CACHE.get(key);
        if (cached != null) return cached;

        if (key.startsWith("skull:")) {
            String skullKey = key.substring(6).trim();
            String b64 = SKULL_TEXTURES.get(skullKey);
            String uuid = SKULL_UUIDS.get(skullKey);
            if (b64 != null) {
                ItemStack s = createSkullStack(uuid, b64);
                ICON_CACHE.put(key, s);
                return s;
            }
            return new ItemStack(Items.skull, 1, 3);
        }

        // Support "minecraft:stained_glass:14" or "minecraft:diamond"
        int meta = 0;
        String itemPart = key;
        int lastColon = key.lastIndexOf(':');
        if (lastColon > 0 && lastColon < key.length() - 1) {
            String tail = key.substring(lastColon + 1);
            if (isDigits(tail)) {
                try {
                    meta = Integer.parseInt(tail);
                    itemPart = key.substring(0, lastColon);
                } catch (NumberFormatException ignored) {
                }
            }
        }

        ItemStack resolved = resolveVanilla(itemPart, meta);
        ICON_CACHE.put(key, resolved);
        return resolved;
    }

    public static ItemStack resolveVanilla(String itemId, int meta) {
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

    public static ItemStack createSkullStack(String uuid, String base64Value) {
        ItemStack stack = new ItemStack(Items.skull, 1, 3);
        try {
            NBTTagCompound root = new NBTTagCompound();
            NBTTagCompound owner = new NBTTagCompound();
            owner.setString("Id", (uuid == null || uuid.isEmpty()) ? "00000000-0000-0000-0000-000000000001" : uuid);
            NBTTagCompound props = new NBTTagCompound();
            NBTTagList textures = new NBTTagList();
            NBTTagCompound tex = new NBTTagCompound();
            tex.setString("Value", base64Value);
            textures.appendTag(tex);
            props.setTag("textures", textures);
            owner.setTag("Properties", props);
            root.setTag("SkullOwner", owner);
            stack.setTagCompound(root);
        } catch (Exception ignored) {
        }
        return stack;
    }

    private static boolean isDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    private static String formatResourceName(String path) {
        if (path == null || path.isEmpty()) return "Item";
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append(" ");
            sb.append(Character.toUpperCase(parts[i].charAt(0)));
            if (parts[i].length() > 1) sb.append(parts[i].substring(1));
        }
        return sb.toString();
    }
}
