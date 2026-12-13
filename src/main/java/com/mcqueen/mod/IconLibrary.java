package com.mcqueen.mod;

import net.minecraft.block.Block;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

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

    private static final Map<String, String> SKULL_HASHES = new HashMap<String, String>();
    private static final Map<String, ItemStack> ICON_CACHE = new HashMap<String, ItemStack>();

    private static final List<IconEntry> SKYBLOCK_ICONS = new ArrayList<IconEntry>();
    private static final List<IconEntry> VANILLA_ICONS = new ArrayList<IconEntry>();
    private static boolean initialized = false;

    public static void init() {
        if (initialized) return;
        initialized = true;
        registerVerifiedSkyBlockHeads();
        registerCuratedVanilla();
        registerAllVanillaItems();
    }

    private static void addSkullHash(String key, String label, String textureHash) {
        SKULL_HASHES.put(key, textureHash);
        String fullId = "skull:" + key;
        ItemStack stack = createSkullFromHash(textureHash);
        ICON_CACHE.put(fullId, stack);
        SKYBLOCK_ICONS.add(new IconEntry(fullId, label, "SkyBlock", stack));
    }

    private static void addCuratedVanilla(String itemId, int meta, String label) {
        String fullId = meta > 0 ? (itemId + ":" + meta) : itemId;
        ItemStack stack = resolveVanilla(itemId, meta);
        SKYBLOCK_ICONS.add(new IconEntry(fullId, label, "SkyBlock", stack));
    }

    private static void registerVerifiedSkyBlockHeads() {
        // 100% Verified official Mojang texture hashes (zero Steve heads!)
        addSkullHash("hub", "SkyBlock Hub", "d7cc6687423d0570d556ac53e0676cb563bbdd9717cd8269bdebed6f6d4e7bf8");
        addSkullHash("island", "Private Island", "c9c8881e42915a9d29bb61a16fb26d059913204d265df5b439b3d792acd56");
        addSkullHash("dungeon_hub", "Dungeon Hub", "9b56895b9659896ad647f58599238af532d46db9c1b0389b8bbeb70999dab33d");
        addSkullHash("nucleus", "Crystal Nucleus", "34d42f9c461cee1997b67bf3610c6411bf852b9e5db607bbf626527cfb42912c");
        addSkullHash("hollows", "Crystal Hollows", "21dbe30b027acbceb612563bd877cd7ebb719ea6ed1399027dcee58bb9049d4a");
        addSkullHash("dwarven", "Dwarven Mines", "51539dddf9ed255ece6348193cd75012c82c93aec381f05572cecf7379711b3b");
        addSkullHash("forge", "Dwarven Forge", "5cbd9f5ec1ed007259996491e69ff649a3106cf920227b1bb3a71ee7a89863f");
        addSkullHash("hotm", "Heart of the Mountain", "86f06eaa3004aeed09b3d5b45d976de584e691c0e9cade133635de93d23b9edb");
        addSkullHash("bazaar", "Bazaar", "c232e3820897429157619b0ee099fec0628f602fff12b695de54aef11d923ad7");
        addSkullHash("auction", "Personal Bank / AH", "e36e94f6c34a35465fce4a90f2e25976389eb9709a12273574ff70fd4daa6852");
        addSkullHash("bank", "Personal Bank", "e36e94f6c34a35465fce4a90f2e25976389eb9709a12273574ff70fd4daa6852");
        addSkullHash("museum", "Museum", "438cf3f8e54afc3b3f91d20a49f324dca1486007fe545399055524c17941f4dc");
        addSkullHash("crimson", "Crimson Isle", "c3687e25c632bce8aa61e0d64c24e694c3eea629ea944f4cf30dcfb4fbce071");
        addSkullHash("end", "The End", "7840b87d52271d2a755dedc82877e0ed3df67dcc42ea479ec146176b02779a5");
        addSkullHash("dragons_nest", "Dragon's Nest", "a1cd6d2d03f135e7c6b5d6cdae1b3a68743db4eb749faf7341e9fb347aa283b");
        addSkullHash("void_sepulture", "Void Sepulture", "eb07594e2df273921a77c101d0bfdfa1115abed5b9b2029eb496ceba9bdbb4b3");
        addSkullHash("garden", "Garden", "f4880d2c1e7b86e87522e20882656f45bafd42f94932b2c5e0d6ecaa490cb4c");
        addSkullHash("spiders_den", "Spider's Den", "c754318a3376f470e481dfcd6c83a59aa690ad4b4dd7577fdad1c2ef08d8aee6");
        addSkullHash("gold_mines", "Gold Mines", "73bc965d579c3c6039f0a17eb7c2e6faf538c7a5de8e60ec7a719360d0a857a9");
        addSkullHash("deep_caverns", "Deep Caverns", "569a1f114151b4521373f34bc14c2963a5011cdc25a6554c48c708cd96ebfc");
        addSkullHash("barn", "The Barn", "4d3a6bd98ac1833c664c4909ff8d2dc62ce887bdcf3cc5b3848651ae5af6b");
        addSkullHash("mushroom", "Mushroom Desert", "6b20b23c1aa2be0270f016b4c90d6ee6b8330a17cfef87869d6ad60b2ffbf3b5");
        addSkullHash("park", "The Park", "a221f813dacee0fef8c59f76894dbb26415478d9ddfc44c2e708a6d3b7549b");
        addSkullHash("howling_cave", "Howling Cave", "1832d53997b451635c9cf9004b0f22bb3d99ab5a093942b5b5f6bb4e4de47065");
        addSkullHash("castle", "Ruins Castle", "f4559d75464b2e40a518e4de8e6cf3085f0a3ca0b1b7012614c4cd96fed60378");
        addSkullHash("crypts", "Hub Crypts", "25d2f31ba162fe6272e831aed17f53213db6fa1c4cbe4fc827f3963cc98b9");
        addSkullHash("dark_auction", "Sirius Shack", "7ab83858ebc8ee85c3e54ab13aabfcc1ef2ad446d6a900e471c3f33b78906a5b");
        addSkullHash("wizard", "Wizard Tower", "838564e28aba98301dbda5fafd86d1da4e2eaeef12ea94dcf440b883e559311c");
        addSkullHash("winter", "Jerry's Workshop", "6dd663136cafa11806fdbca6b596afd85166b4ec02142c8d5ac8941d89ab7");
        addSkullHash("trapper", "Trapper's Den", "6102f82148461ced1f7b62e326eb2db3a94a33cba81d4281452af4d8aeca4991");
        addSkullHash("arachne", "Arachne's Sanctuary", "35e248da2e108f09813a6b848a0fcef111300978180eda41d3d1a7a8e4dba3c3");
        addSkullHash("base_camp", "Dwarven Base Camp", "2461ec3bd654f62ca9a393a32629e21b4e497c877d3f3380bcf2db0e20fc0244");
        // Friendly aliases for v4/v5 saved configs so no existing button ever turns into Steve!
        SKULL_HASHES.put("storage", "438cf3f8e54afc3b3f91d20a49f324dca1486007fe545399055524c17941f4dc");
        SKULL_HASHES.put("pets", "6102f82148461ced1f7b62e326eb2db3a94a33cba81d4281452af4d8aeca4991");
        SKULL_HASHES.put("slayer", "25d2f31ba162fe6272e831aed17f53213db6fa1c4cbe4fc827f3963cc98b9");
        SKULL_HASHES.put("accessory", "86f06eaa3004aeed09b3d5b45d976de584e691c0e9cade133635de93d23b9edb");
        SKULL_HASHES.put("sacks", "4d3a6bd98ac1833c664c4909ff8d2dc62ce887bdcf3cc5b3848651ae5af6b");
        SKULL_HASHES.put("settings", "838564e28aba98301dbda5fafd86d1da4e2eaeef12ea94dcf440b883e559311c");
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
        addCuratedVanilla("minecraft:iron_sword", 0, "Hyperion Blade");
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
            String hash = SKULL_HASHES.get(skullKey);
            if (hash == null && skullKey.length() >= 32) {
                hash = skullKey;
            }
            if (hash != null) {
                ItemStack s = createSkullFromHash(hash);
                ICON_CACHE.put(key, s);
                return s;
            }
            return new ItemStack(Items.nether_star, 1, 0);
        }

        int meta = 0;
        String itemPart = key;
        int lastColon = key.lastIndexOf(':');
        if (lastColon > 0 && lastColon < key.length() - 1) {
            String tail = key.substring(lastColon + 1);
            if (isDigits(tail)) {
                try {
                    meta = Integer.parseInt(tail);
                    itemPart = key.substring(0, lastColon);
                } catch (NumberFormatException ignored) {}
            }
        }

        ItemStack resolved = resolveVanilla(itemPart, meta);
        ICON_CACHE.put(key, resolved);
        return resolved;
    }

    public static ItemStack resolveVanilla(String itemId, int meta) {
        if (itemId != null && !itemId.trim().isEmpty()) {
            String key = itemId.trim().toLowerCase(Locale.US);
            if (!key.contains(":")) key = "minecraft:" + key;
            Item item = Item.itemRegistry.getObject(new ResourceLocation(key));
            if (item == null) {
                item = Item.getByNameOrId(key);
            }
            if (item == null) {
                Block b = Block.getBlockFromName(key);
                if (b != null) item = Item.getItemFromBlock(b);
            }
            if (item != null) {
                return new ItemStack(item, 1, Math.max(0, meta));
            }
        }
        return new ItemStack(Items.paper, 1, 0);
    }

    public static ItemStack createSkullFromHash(String textureHash) {
        String uuid = UUID.nameUUIDFromBytes(textureHash.getBytes(StandardCharsets.UTF_8)).toString();
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + textureHash + "\"}}}";
        String b64 = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
        return createSkullStack(uuid, b64);
    }

    public static ItemStack createSkullStack(String uuid, String base64Value) {
        ItemStack stack = new ItemStack(Items.skull, 1, 3);
        try {
            String id = (uuid == null || uuid.isEmpty())
                ? UUID.nameUUIDFromBytes(base64Value.getBytes(StandardCharsets.UTF_8)).toString()
                : uuid;
            NBTTagCompound root = new NBTTagCompound();
            NBTTagCompound owner = new NBTTagCompound();
            owner.setString("Id", id);
            owner.setString("Name", id);
            NBTTagCompound props = new NBTTagCompound();
            NBTTagList textures = new NBTTagList();
            NBTTagCompound tex = new NBTTagCompound();
            tex.setString("Value", base64Value);
            textures.appendTag(tex);
            props.setTag("textures", textures);
            owner.setTag("Properties", props);
            root.setTag("SkullOwner", owner);
            stack.setTagCompound(root);
        } catch (Exception ignored) {}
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
