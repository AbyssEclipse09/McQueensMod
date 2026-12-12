package com.mcqueen.mod;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class RecipeDatabase {

    public enum RecipeType {
        CRAFTING,
        FORGE,
        INFO
    }

    public static final String[] RARITY_FILTERS = {
            "Any", "Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic", "Divine", "Special"
    };

    public static final String[] TYPE_FILTERS = {
            "Any", "Armor", "Weapon", "Tool", "Pet", "Accessory", "Mining", "Forge", "Slayer", "Dungeon", "Material"
    };

    private static final String NEU_REPO_ZIP_URL =
            "https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/archive/refs/heads/master.zip";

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

        public ItemStack getIconStack(RecipeDatabase db) {
            if (db != null && !itemId.isEmpty()) {
                RecipeEntry linked = db.findById(itemId);
                if (linked != null) {
                    return linked.getIconStack();
                }
            }
            if (cachedStack == null) {
                cachedStack = IconLibrary.resolveVanilla(iconId, iconMeta);
            }
            return cachedStack;
        }
    }

    public static class RecipeVariant {
        public final RecipeType type;
        public final String title;
        public final String forgeTime;
        public final int outputCount;
        public final IngredientSlot[] grid = new IngredientSlot[9];
        public final List<IngredientSlot> forgeInputs = new ArrayList<IngredientSlot>();

        public RecipeVariant(RecipeType type, String title, String forgeTime, int outputCount) {
            this.type = type;
            this.title = title == null ? "" : title;
            this.forgeTime = forgeTime == null ? "" : forgeTime;
            this.outputCount = Math.max(1, outputCount);
        }
    }

    public static class RecipeEntry {
        public final String id;
        public final String displayName;
        public final String cleanName;
        public final String category;
        public final String rarity;
        public final int rarityColor;
        public final String iconId;
        public final int iconMeta;
        public final String rawNbt;
        public final List<RecipeVariant> recipes = new ArrayList<RecipeVariant>();
        public final List<String> lore = new ArrayList<String>();
        private ItemStack cachedStack;

        public RecipeEntry(String id, String displayName, String category, String rarity, String iconId, int iconMeta, String rawNbt) {
            this.id = id;
            this.displayName = displayName;
            this.cleanName = CrystalState.stripClean(displayName);
            this.category = category == null ? "Material" : category;
            this.rarity = rarity == null ? "Common" : rarity;
            this.rarityColor = getRarityColorInt(this.rarity);
            this.iconId = iconId == null ? "minecraft:paper" : iconId;
            this.iconMeta = iconMeta;
            this.rawNbt = rawNbt == null ? "" : rawNbt;
        }

        public RecipeType getPrimaryType() {
            if (recipes.isEmpty()) return RecipeType.INFO;
            return recipes.get(0).type;
        }

        public String getPrimaryForgeTime() {
            if (recipes.isEmpty()) return "";
            return recipes.get(0).forgeTime;
        }

        public ItemStack getIconStack() {
            if (cachedStack == null) {
                ItemStack stack = IconLibrary.resolveVanilla(iconId, iconMeta);
                if (!rawNbt.isEmpty()) {
                    try {
                        NBTTagCompound tag = JsonToNBT.getTagFromJson(rawNbt);
                        if (tag != null) {
                            stack.setTagCompound(tag);
                        }
                    } catch (Exception ignored) {
                    }
                }
                cachedStack = stack;
            }
            return cachedStack;
        }
    }

    private final List<RecipeEntry> allEntries = new ArrayList<RecipeEntry>();
    private final Map<String, RecipeEntry> byId = new HashMap<String, RecipeEntry>();
    private final Map<String, List<RecipeEntry>> usesIndex = new HashMap<String, List<RecipeEntry>>();

    private final File customFolder;
    private final File repoCacheFolder;
    private int customCount = 0;
    private int syncedCount = 0;

    private volatile boolean syncing = false;
    private volatile String syncStatus = "Idle (Offline Ready)";

    public RecipeDatabase() {
        File cfgDir = new File(Minecraft.getMinecraft().mcDataDir, "config");
        this.customFolder = new File(cfgDir, "mcqueen_recipes");
        this.repoCacheFolder = new File(cfgDir, "mcqueen_repo_cache");
        if (!this.customFolder.exists()) this.customFolder.mkdirs();
        if (!this.repoCacheFolder.exists()) this.repoCacheFolder.mkdirs();
        reloadAll();
    }

    public boolean isSyncing() {
        return syncing;
    }

    public String getSyncStatus() {
        return syncStatus;
    }

    public int getTotalCount() {
        return allEntries.size();
    }

    public int getCustomCount() {
        return customCount;
    }

    public int getSyncedCount() {
        return syncedCount;
    }

    public String getCustomFolderPath() {
        return "config/mcqueen_recipes/";
    }

    public synchronized void reloadAll() {
        allEntries.clear();
        byId.clear();
        usesIndex.clear();
        customCount = 0;
        syncedCount = 0;

        // 1. Always load built-in offline SkyBlock essentials
        loadBuiltInRecipes();

        // 2. If user manually dropped a NEU repo zip inside config/mcqueen_recipes/, unpack it once
        unpackAnyLocalZipInCustomFolder();

        // 3. Load cached NotEnoughUpdates-REPO items (if synced)
        syncedCount = loadJsonDirectory(repoCacheFolder, false);

        // 4. Load user custom JSON overrides
        customCount = loadJsonDirectory(customFolder, true);

        Collections.sort(allEntries, new Comparator<RecipeEntry>() {
            @Override
            public int compare(RecipeEntry a, RecipeEntry b) {
                return a.cleanName.compareTo(b.cleanName);
            }
        });

        rebuildUsesIndex();
        if (syncedCount > 0) {
            syncStatus = "Synced (" + allEntries.size() + " items offline)";
        } else {
            syncStatus = "Built-in (" + allEntries.size() + " items) - Tap Sync for 4,000+";
        }
    }

    public void syncFromGithubAsync() {
        if (syncing) {
            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Repo sync is already running...");
            return;
        }
        syncing = true;
        syncStatus = "Connecting to GitHub...";
        CompassTracker.sendChat(EnumChatFormatting.AQUA + "Starting 1-time SkyBlock Repo sync (cached offline afterward)...");

        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                InputStream in = null;
                ZipInputStream zis = null;
                try {
                    HttpURLConnection conn = openWithRedirects(NEU_REPO_ZIP_URL, 5);
                    int code = conn.getResponseCode();
                    if (code != 200) {
                        throw new Exception("HTTP " + code);
                    }

                    syncStatus = "Downloading & unpacking items...";
                    in = new BufferedInputStream(conn.getInputStream(), 32768);
                    zis = new ZipInputStream(in);

                    int extracted = extractItemsFromZip(zis, repoCacheFolder);
                    if (extracted <= 0) {
                        throw new Exception("No item JSONs found in archive");
                    }

                    syncStatus = "Indexing " + extracted + " items...";
                    reloadAll();

                    final int total = getTotalCount();
                    Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                        @Override
                        public void run() {
                            CompassTracker.sendChat(EnumChatFormatting.GREEN + "SkyBlock Repo synced! "
                                    + EnumChatFormatting.AQUA + total + EnumChatFormatting.GREEN
                                    + " items & recipes cached offline.");
                        }
                    });
                } catch (final Exception ex) {
                    syncStatus = "Sync failed: " + ex.getMessage();
                    Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                        @Override
                        public void run() {
                            CompassTracker.sendChat(EnumChatFormatting.RED + "Repo sync failed: " + ex.getMessage());
                            CompassTracker.sendChat(EnumChatFormatting.GRAY + "Tip: You can also drop master.zip into config/mcqueen_recipes/ and run /mq recipes.");
                        }
                    });
                } finally {
                    try { if (zis != null) zis.close(); } catch (Exception ignored) {}
                    try { if (in != null) in.close(); } catch (Exception ignored) {}
                    syncing = false;
                }
            }
        }, "McQueen-RepoSync");
        t.setDaemon(true);
        t.start();
    }

    private static HttpURLConnection openWithRedirects(String urlStr, int maxHops) throws Exception {
        String current = urlStr;
        for (int i = 0; i < maxHops; i++) {
            URL url = new URL(current);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "McQueensMod-Fakepixel/4.0");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) throw new Exception("Empty redirect");
                current = loc;
            } else {
                return conn;
            }
        }
        throw new Exception("Too many redirects");
    }

    private int extractItemsFromZip(ZipInputStream zis, File outDir) throws Exception {
        if (!outDir.exists()) outDir.mkdirs();
        byte[] buf = new byte[16384];
        int count = 0;
        ZipEntry entry;
        while ((entry = zis.getNextEntry()) != null) {
            if (entry.isDirectory()) continue;
            String name = entry.getName().replace('\\', '/');
            int idx = name.indexOf("/items/");
            String fileName = null;
            if (idx >= 0) {
                fileName = name.substring(idx + 7);
            } else if (name.startsWith("items/")) {
                fileName = name.substring(6);
            }
            if (fileName == null || fileName.contains("/") || !fileName.toLowerCase(Locale.US).endsWith(".json")) {
                continue;
            }

            File target = new File(outDir, fileName);
            FileOutputStream fos = null;
            try {
                fos = new FileOutputStream(target);
                int len;
                while ((len = zis.read(buf)) > 0) {
                    fos.write(buf, 0, len);
                }
                count++;
                if (count % 250 == 0) {
                    syncStatus = "Extracted " + count + " items...";
                }
            } finally {
                if (fos != null) {
                    try { fos.close(); } catch (Exception ignored) {}
                }
            }
        }
        return count;
    }

    private void unpackAnyLocalZipInCustomFolder() {
        File[] files = customFolder.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f != null && f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".zip")) {
                ZipInputStream zis = null;
                try {
                    zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(f), 32768));
                    int n = extractItemsFromZip(zis, repoCacheFolder);
                    if (n > 0) {
                        f.renameTo(new File(customFolder, f.getName() + ".imported"));
                    }
                } catch (Exception ignored) {
                } finally {
                    try { if (zis != null) zis.close(); } catch (Exception ignored) {}
                }
            }
        }
    }

    private void rebuildUsesIndex() {
        usesIndex.clear();
        for (int i = 0; i < allEntries.size(); i++) {
            RecipeEntry result = allEntries.get(i);
            if (result.recipes.isEmpty()) continue;

            for (int v = 0; v < result.recipes.size(); v++) {
                RecipeVariant rv = result.recipes.get(v);
                if (rv.type == RecipeType.CRAFTING) {
                    for (int s = 0; s < 9; s++) {
                        addUseLink(rv.grid[s], result);
                    }
                } else if (rv.type == RecipeType.FORGE) {
                    for (int s = 0; s < rv.forgeInputs.size(); s++) {
                        addUseLink(rv.forgeInputs.get(s), result);
                    }
                }
            }
        }
    }

    private void addUseLink(IngredientSlot slot, RecipeEntry result) {
        if (slot == null || slot.itemId.isEmpty()) return;
        String key = slot.itemId.toUpperCase(Locale.US);
        List<RecipeEntry> list = usesIndex.get(key);
        if (list == null) {
            list = new ArrayList<RecipeEntry>();
            usesIndex.put(key, list);
        }
        if (!list.contains(result)) {
            list.add(result);
        }
    }

    public List<RecipeEntry> getUsesFor(RecipeEntry entry) {
        if (entry == null) return Collections.emptyList();
        List<RecipeEntry> list = usesIndex.get(entry.id.toUpperCase(Locale.US));
        return list == null ? Collections.<RecipeEntry>emptyList() : list;
    }

    public List<RecipeEntry> search(String query) {
        return search(query, "Any", "Any", null);
    }

    public synchronized List<RecipeEntry> search(String query, String rarityFilter, String typeFilter, Set<String> favorites) {
        String q = (query == null) ? "" : query.trim().toLowerCase(Locale.US);
        String[] tokens = q.isEmpty() ? new String[0] : q.split("\\s+");
        boolean filterRarity = rarityFilter != null && !rarityFilter.equalsIgnoreCase("Any");
        boolean filterType = typeFilter != null && !typeFilter.equalsIgnoreCase("Any");

        List<RecipeEntry> favMatches = new ArrayList<RecipeEntry>();
        List<RecipeEntry> normalMatches = new ArrayList<RecipeEntry>();

        for (int i = 0; i < allEntries.size(); i++) {
            RecipeEntry e = allEntries.get(i);
            if (filterRarity && !e.rarity.equalsIgnoreCase(rarityFilter)) continue;
            if (filterType && !e.category.equalsIgnoreCase(typeFilter)) continue;

            boolean ok = true;
            for (String tok : tokens) {
                if (!e.cleanName.contains(tok)
                        && !e.category.toLowerCase(Locale.US).contains(tok)
                        && !e.id.toLowerCase(Locale.US).contains(tok)) {
                    ok = false;
                    break;
                }
            }
            if (!ok) continue;

            if (favorites != null && favorites.contains(e.id)) {
                favMatches.add(e);
            } else {
                normalMatches.add(e);
            }
        }

        if (favMatches.isEmpty()) return normalMatches;
        favMatches.addAll(normalMatches);
        return favMatches;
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
            if (e.cleanName.equals(clean)) return e;
        }
        return null;
    }

    public Map<String, Integer> computeBaseMaterials(RecipeEntry entry, int variantIdx) {
        Map<String, Integer> totals = new LinkedHashMap<String, Integer>();
        if (entry == null || entry.recipes.isEmpty()) return totals;
        int idx = Math.max(0, Math.min(variantIdx, entry.recipes.size() - 1));
        accumulateVariant(entry, entry.recipes.get(idx), 1, 0, totals);
        return totals;
    }

    private void accumulateVariant(RecipeEntry owner, RecipeVariant rv, int mult, int depth, Map<String, Integer> totals) {
        List<IngredientSlot> inputs = new ArrayList<IngredientSlot>();
        if (rv.type == RecipeType.FORGE) {
            inputs.addAll(rv.forgeInputs);
        } else if (rv.type == RecipeType.CRAFTING) {
            for (int i = 0; i < 9; i++) {
                if (rv.grid[i] != null) inputs.add(rv.grid[i]);
            }
        }

        for (IngredientSlot slot : inputs) {
            int needed = slot.count * mult;
            RecipeEntry sub = (depth < 3) ? findByIngredient(slot) : null;
            if (sub != null && sub != owner && !sub.recipes.isEmpty()) {
                accumulateVariant(sub, sub.recipes.get(0), needed, depth + 1, totals);
            } else {
                String pretty = slot.displayName.replaceAll("§.", "").trim();
                if (pretty.isEmpty()) pretty = slot.itemId.replace('_', ' ');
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

    private int loadJsonDirectory(File dir, boolean isCustomOverride) {
        if (dir == null || !dir.exists()) return 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;

        JsonParser parser = new JsonParser();
        int loaded = 0;

        for (File f : files) {
            if (f == null || !f.isFile() || !f.getName().toLowerCase(Locale.US).endsWith(".json")) continue;
            InputStreamReader reader = null;
            try {
                reader = new InputStreamReader(new FileInputStream(f), "UTF-8");
                JsonElement rootEl = parser.parse(reader);
                if (!rootEl.isJsonObject()) continue;
                JsonObject obj = rootEl.getAsJsonObject();

                String id = getStr(obj, "internalname", f.getName().substring(0, f.getName().length() - 5)).toUpperCase(Locale.US);
                String name = getStr(obj, "displayname", id);
                String itemId = getStr(obj, "itemid", "minecraft:paper");
                int meta = obj.has("damage") ? obj.get("damage").getAsInt() : 0;
                String rawNbt = getStr(obj, "nbttag", "");

                List<String> loreList = new ArrayList<String>();
                if (obj.has("lore") && obj.get("lore").isJsonArray()) {
                    JsonArray loreArr = obj.getAsJsonArray("lore");
                    for (int i = 0; i < loreArr.size(); i++) {
                        try { loreList.add(loreArr.get(i).getAsString()); } catch (Exception ignored) {}
                    }
                }

                String rarity = detectRarity(name, loreList);
                String category = detectCategory(id, name, loreList, obj);

                RecipeEntry entry = new RecipeEntry(id, name, category, rarity, itemId, meta, rawNbt);
                int maxLore = Math.min(loreList.size(), 10);
                for (int i = 0; i < maxLore; i++) {
                    entry.lore.add(loreList.get(i));
                }

                // 1. Primary 3x3 "recipe" object
                if (obj.has("recipe") && obj.get("recipe").isJsonObject()) {
                    RecipeVariant v = parseCraftingObject(obj.getAsJsonObject("recipe"));
                    if (v != null) entry.recipes.add(v);
                }

                // 2. NEU "recipes" array (Crafting + Forge)
                if (obj.has("recipes") && obj.get("recipes").isJsonArray()) {
                    JsonArray arr = obj.getAsJsonArray("recipes");
                    for (int i = 0; i < arr.size(); i++) {
                        if (!arr.get(i).isJsonObject()) continue;
                        JsonObject rObj = arr.get(i).getAsJsonObject();
                        String rType = getStr(rObj, "type", "").toLowerCase(Locale.US);
                        if (rType.equals("forge") && rObj.has("inputs") && rObj.get("inputs").isJsonArray()) {
                            String dur = rObj.has("duration") ? formatSeconds(rObj.get("duration").getAsInt()) : "";
                            int outCnt = rObj.has("count") ? rObj.get("count").getAsInt() : 1;
                            RecipeVariant fv = new RecipeVariant(RecipeType.FORGE, "Dwarven Forge", dur, outCnt);
                            JsonArray ins = rObj.getAsJsonArray("inputs");
                            for (int j = 0; j < ins.size(); j++) {
                                IngredientSlot slot = parseNeuIngredient(ins.get(j).getAsString());
                                if (slot != null) fv.forgeInputs.add(slot);
                            }
                            if (!fv.forgeInputs.isEmpty()) entry.recipes.add(fv);
                        } else if (rType.equals("crafting") || rObj.has("A1") || rObj.has("B2")) {
                            RecipeVariant cv = parseCraftingObject(rObj);
                            if (cv != null) entry.recipes.add(cv);
                        }
                    }
                }

                // Preserve built-in recipe if synced file has none and it's not a custom override
                if (!isCustomOverride && entry.recipes.isEmpty() && byId.containsKey(id)) {
                    RecipeEntry old = byId.get(id);
                    entry.recipes.addAll(old.recipes);
                }

                register(entry);
                loaded++;
            } catch (Exception ignored) {
            } finally {
                if (reader != null) {
                    try { reader.close(); } catch (Exception ignored) {}
                }
            }
        }
        return loaded;
    }

    private static RecipeVariant parseCraftingObject(JsonObject rec) {
        String[] keys = {"A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"};
        int outCnt = rec.has("count") ? rec.get("count").getAsInt() : 1;
        RecipeVariant cv = new RecipeVariant(RecipeType.CRAFTING, "Crafting Table", "", outCnt);
        boolean any = false;
        for (int i = 0; i < 9; i++) {
            String val = getStr(rec, keys[i], "");
            if (!val.isEmpty()) {
                IngredientSlot slot = parseNeuIngredient(val);
                if (slot != null) {
                    cv.grid[i] = slot;
                    any = true;
                }
            }
        }
        return any ? cv : null;
    }

    private static IngredientSlot parseNeuIngredient(String token) {
        if (token == null) return null;
        String id = token.trim();
        if (id.isEmpty()) return null;
        int count = 1;
        int colon = id.lastIndexOf(':');
        if (colon > 0 && colon < id.length() - 1) {
            try {
                count = Integer.parseInt(id.substring(colon + 1).trim());
                id = id.substring(0, colon).trim();
            } catch (NumberFormatException ignored) {
            }
        }
        if (id.isEmpty()) return null;
        String pretty = formatPrettyName(id);
        return new IngredientSlot(id.toUpperCase(Locale.US), "§f" + pretty, count, "minecraft:paper", 0);
    }

    private static String detectRarity(String displayName, List<String> lore) {
        for (int i = lore.size() - 1; i >= 0; i--) {
            String clean = CrystalState.stripClean(lore.get(i)).toUpperCase(Locale.US);
            if (clean.contains("VERY SPECIAL") || clean.contains("SPECIAL")) return "Special";
            if (clean.contains("DIVINE")) return "Divine";
            if (clean.contains("MYTHIC")) return "Mythic";
            if (clean.contains("LEGENDARY")) return "Legendary";
            if (clean.contains("EPIC")) return "Epic";
            if (clean.contains("RARE")) return "Rare";
            if (clean.contains("UNCOMMON")) return "Uncommon";
            if (clean.contains("COMMON")) return "Common";
        }
        if (displayName != null) {
            if (displayName.startsWith("§d")) return "Mythic";
            if (displayName.startsWith("§6")) return "Legendary";
            if (displayName.startsWith("§5")) return "Epic";
            if (displayName.startsWith("§9")) return "Rare";
            if (displayName.startsWith("§a")) return "Uncommon";
            if (displayName.startsWith("§b")) return "Divine";
            if (displayName.startsWith("§c")) return "Special";
        }
        return "Common";
    }

    private static String detectCategory(String id, String name, List<String> lore, JsonObject obj) {
        String lowId = id.toLowerCase(Locale.US);
        String lowName = CrystalState.stripClean(name);
        if (lowId.contains(";") || lowName.startsWith("[lvl")) return "Pet";
        String tail = lore.isEmpty() ? "" : CrystalState.stripClean(lore.get(lore.size() - 1));
        if (tail.contains("helmet") || tail.contains("chestplate") || tail.contains("leggings") || tail.contains("boots") || tail.contains("cloak") || tail.contains("necklace") || tail.contains("belt") || tail.contains("gloves")) {
            return "Armor";
        }
        if (tail.contains("sword") || tail.contains("bow") || tail.contains("wand") || tail.contains("longsword") || tail.contains("gauntlet")) {
            return "Weapon";
        }
        if (tail.contains("drill") || tail.contains("pickaxe") || tail.contains("hoe") || tail.contains("axe") || tail.contains("fishing rod") || tail.contains("shovel")) {
            return "Tool";
        }
        if (tail.contains("accessory") || tail.contains("hatcessory")) return "Accessory";
        if (tail.contains("dungeon")) return "Dungeon";
        if (obj.has("recipes") && obj.get("recipes").toString().contains("\"forge\"")) return "Forge";
        if (lowName.contains("gemstone") || lowName.contains("mithril") || lowName.contains("titanium") || lowName.contains("divan") || lowName.contains("sorrow")) {
            return "Mining";
        }
        return "Material";
    }

    public static int getRarityColorInt(String rarity) {
        if (rarity == null) return 0xFFFFFFFF;
        String r = rarity.toLowerCase(Locale.US);
        if (r.equals("uncommon")) return 0xFF55FF55;
        if (r.equals("rare")) return 0xFF5555FF;
        if (r.equals("epic")) return 0xFFAA00AA;
        if (r.equals("legendary")) return 0xFFFFAA00;
        if (r.equals("mythic")) return 0xFFFF55FF;
        if (r.equals("divine")) return 0xFF55FFFF;
        if (r.equals("special")) return 0xFFFF5555;
        return 0xFFCCCCCC;
    }

    // --- Built-In Offline SkyBlock Essentials ---

    private static IngredientSlot ing(String id, String name, int count, String icon, int meta) {
        return new IngredientSlot(id, name, count, icon, meta);
    }

    private static IngredientSlot ing(String id, String name, int count, String icon) {
        return new IngredientSlot(id, name, count, icon, 0);
    }

    private void addForge(String id, String name, String cat, String rarity, String icon, int meta, String time, String[] loreLines, IngredientSlot... inputs) {
        RecipeEntry e = new RecipeEntry(id, name, cat, rarity, icon, meta, "");
        RecipeVariant v = new RecipeVariant(RecipeType.FORGE, "Dwarven Forge", time, 1);
        for (IngredientSlot s : inputs) {
            if (s != null) v.forgeInputs.add(s);
        }
        e.recipes.add(v);
        if (loreLines != null) {
            for (String l : loreLines) e.lore.add(l);
        }
        register(e);
    }

    private void addCraft(String id, String name, String cat, String rarity, String icon, int meta, String[] loreLines, IngredientSlot[] gridSlots) {
        RecipeEntry e = new RecipeEntry(id, name, cat, rarity, icon, meta, "");
        RecipeVariant v = new RecipeVariant(RecipeType.CRAFTING, "Crafting Table", "", 1);
        for (int i = 0; i < 9 && i < gridSlots.length; i++) {
            v.grid[i] = gridSlots[i];
        }
        e.recipes.add(v);
        if (loreLines != null) {
            for (String l : loreLines) e.lore.add(l);
        }
        register(e);
    }

    private void addInfo(String id, String name, String cat, String rarity, String icon, int meta, String... loreLines) {
        RecipeEntry e = new RecipeEntry(id, name, cat, rarity, icon, meta, "");
        if (loreLines != null) {
            for (String l : loreLines) e.lore.add(l);
        }
        register(e);
    }

    private void loadBuiltInRecipes() {
        // Forge Core
        addForge("REFINED_DIAMOND", "§5Refined Diamond", "Forge", "Epic", "minecraft:diamond", 0, "8h",
                new String[]{"§7HOTM Tier 2", "§7Core Forge material for drills & armor"},
                ing("ENCHANTED_DIAMOND_BLOCK", "§9Enchanted Diamond Block", 2, "minecraft:diamond_block"));

        addForge("REFINED_MITHRIL", "§5Refined Mithril", "Forge", "Epic", "minecraft:prismarine_crystals", 0, "6h",
                new String[]{"§7HOTM Tier 2", "§7Core Forge material for Mithril & Divan gear"},
                ing("ENCHANTED_MITHRIL", "§aEnchanted Mithril", 160, "minecraft:prismarine_crystals"));

        addForge("REFINED_TITANIUM", "§5Refined Titanium", "Forge", "Epic", "minecraft:iron_ingot", 0, "12h",
                new String[]{"§7HOTM Tier 2", "§7Used in Titanium Drills & Plates"},
                ing("ENCHANTED_TITANIUM", "§9Enchanted Titanium", 16, "minecraft:iron_ingot"));

        addForge("GOLDEN_PLATE", "§9Golden Plate", "Forge", "Rare", "minecraft:light_weighted_pressure_plate", 0, "6h",
                new String[]{"§7HOTM Tier 3"},
                ing("ENCHANTED_GOLD_BLOCK", "§9Enchanted Gold Block", 2, "minecraft:gold_block"),
                ing("GLACITE_JEWEL", "§9Glacite Jewel", 5, "minecraft:prismarine_shard"),
                ing("REFINED_DIAMOND", "§5Refined Diamond", 1, "minecraft:diamond"));

        addForge("MITHRIL_PLATE", "§5Mithril Plate", "Forge", "Epic", "minecraft:heavy_weighted_pressure_plate", 0, "18h",
                new String[]{"§7HOTM Tier 3"},
                ing("REFINED_MITHRIL", "§5Refined Mithril", 5, "minecraft:prismarine_crystals"),
                ing("GOLDEN_PLATE", "§9Golden Plate", 1, "minecraft:light_weighted_pressure_plate"),
                ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 1, "minecraft:iron_block"),
                ing("REFINED_TITANIUM", "§5Refined Titanium", 1, "minecraft:iron_ingot"));

        addForge("DRILL_ENGINE", "§9Drill Motor", "Forge", "Rare", "minecraft:piston", 0, "1d 6h",
                new String[]{"§7HOTM Tier 3"},
                ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 1, "minecraft:iron_block"),
                ing("ENCHANTED_REDSTONE_BLOCK", "§9Enchanted Redstone Block", 3, "minecraft:redstone_block"),
                ing("GOLDEN_PLATE", "§9Golden Plate", 1, "minecraft:light_weighted_pressure_plate"),
                ing("TREASURITE", "§5Treasurite", 10, "minecraft:dye", 12));

        addForge("FUEL_TANK", "§9Fuel Tank", "Forge", "Rare", "minecraft:bucket", 0, "10h",
                new String[]{"§7HOTM Tier 3"},
                ing("ENCHANTED_COAL_BLOCK", "§9Enchanted Coal Block", 2, "minecraft:coal_block"));

        addForge("GEMSTONE_MIXTURE", "§9Gemstone Mixture", "Forge", "Rare", "minecraft:stained_glass_pane", 2, "4h",
                new String[]{"§7HOTM Tier 4", "§7Used in Divan Armor & Gemstone Drills"},
                ing("FINE_JADE_GEM", "§9Fine Jade Gemstone", 4, "minecraft:stained_glass", 5),
                ing("FINE_AMBER_GEM", "§9Fine Amber Gemstone", 4, "minecraft:stained_glass", 1),
                ing("FINE_AMETHYST_GEM", "§9Fine Amethyst Gemstone", 4, "minecraft:stained_glass", 10),
                ing("FINE_SAPPHIRE_GEM", "§9Fine Sapphire Gemstone", 4, "minecraft:stained_glass", 3),
                ing("SLUDGE_JUICE", "§aSludge Juice", 320, "minecraft:slime_ball"));

        // Gemstones
        IngredientSlot fRuby = ing("FINE_RUBY_GEM", "§9Fine Ruby Gemstone", 16, "minecraft:stained_glass", 14);
        addCraft("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", "Mining", "Epic", "minecraft:stained_glass", 14,
                new String[]{"§780x Fine Ruby Gemstone", "§7Grants Health"},
                new IngredientSlot[]{null, fRuby, null, fRuby, fRuby, fRuby, null, fRuby, null});

        IngredientSlot fJade = ing("FINE_JADE_GEM", "§9Fine Jade Gemstone", 16, "minecraft:stained_glass", 5);
        addCraft("FLAWLESS_JADE_GEM", "§5Flawless Jade Gemstone", "Mining", "Epic", "minecraft:stained_glass", 5,
                new String[]{"§780x Fine Jade Gemstone", "§7Grants Mining Fortune"},
                new IngredientSlot[]{null, fJade, null, fJade, fJade, fJade, null, fJade, null});

        IngredientSlot fAmber = ing("FINE_AMBER_GEM", "§9Fine Amber Gemstone", 16, "minecraft:stained_glass", 1);
        addCraft("FLAWLESS_AMBER_GEM", "§5Flawless Amber Gemstone", "Mining", "Epic", "minecraft:stained_glass", 1,
                new String[]{"§780x Fine Amber Gemstone", "§7Grants Mining Speed"},
                new IngredientSlot[]{null, fAmber, null, fAmber, fAmber, fAmber, null, fAmber, null});

        IngredientSlot fTopaz = ing("FINE_TOPAZ_GEM", "§9Fine Topaz Gemstone", 16, "minecraft:stained_glass", 4);
        addCraft("FLAWLESS_TOPAZ_GEM", "§5Flawless Topaz Gemstone", "Mining", "Epic", "minecraft:stained_glass", 4,
                new String[]{"§780x Fine Topaz Gemstone", "§7Grants Pristine"},
                new IngredientSlot[]{null, fTopaz, null, fTopaz, fTopaz, fTopaz, null, fTopaz, null});

        IngredientSlot fSapp = ing("FINE_SAPPHIRE_GEM", "§9Fine Sapphire Gemstone", 16, "minecraft:stained_glass", 3);
        addCraft("FLAWLESS_SAPPHIRE_GEM", "§5Flawless Sapphire Gemstone", "Mining", "Epic", "minecraft:stained_glass", 3,
                new String[]{"§780x Fine Sapphire Gemstone", "§7Grants Intelligence"},
                new IngredientSlot[]{null, fSapp, null, fSapp, fSapp, fSapp, null, fSapp, null});

        IngredientSlot fJasper = ing("FINE_JASPER_GEM", "§9Fine Jasper Gemstone", 16, "minecraft:stained_glass", 2);
        addCraft("FLAWLESS_JASPER_GEM", "§5Flawless Jasper Gemstone", "Mining", "Epic", "minecraft:stained_glass", 2,
                new String[]{"§780x Fine Jasper Gemstone", "§7Grants Strength"},
                new IngredientSlot[]{null, fJasper, null, fJasper, fJasper, fJasper, null, fJasper, null});

        addForge("PERFECT_TOPAZ_GEM", "§6Perfect Topaz Gemstone", "Forge", "Legendary", "minecraft:stained_glass", 4, "20h",
                new String[]{"§7HOTM Tier 2", "§7Max Pristine gemstone"},
                ing("FLAWLESS_TOPAZ_GEM", "§5Flawless Topaz Gemstone", 5, "minecraft:stained_glass", 4),
                ing("TOPAZ_CRYSTAL", "§5Topaz Crystal", 1, "minecraft:nether_star"));

        addForge("PERFECT_JADE_GEM", "§6Perfect Jade Gemstone", "Forge", "Legendary", "minecraft:stained_glass", 5, "20h",
                new String[]{"§7HOTM Tier 2", "§7Max Mining Fortune gemstone"},
                ing("FLAWLESS_JADE_GEM", "§5Flawless Jade Gemstone", 5, "minecraft:stained_glass", 5),
                ing("JADE_CRYSTAL", "§5Jade Crystal", 1, "minecraft:nether_star"));

        addForge("PERFECT_AMBER_GEM", "§6Perfect Amber Gemstone", "Forge", "Legendary", "minecraft:stained_glass", 1, "20h",
                new String[]{"§7HOTM Tier 2", "§7Max Mining Speed gemstone"},
                ing("FLAWLESS_AMBER_GEM", "§5Flawless Amber Gemstone", 5, "minecraft:stained_glass", 1),
                ing("AMBER_CRYSTAL", "§5Amber Crystal", 1, "minecraft:nether_star"));

        // Mining Armor
        addForge("DIVAN_HELMET", "§6Helmet of Divan", "Armor", "Legendary", "minecraft:golden_helmet", 0, "23h",
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots (Jade, Amber, Topaz)"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 5, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        addForge("DIVAN_CHESTPLATE", "§6Chestplate of Divan", "Armor", "Legendary", "minecraft:golden_chestplate", 0, "23h",
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots (Jade, Amber, Topaz)"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 8, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        addForge("DIVAN_LEGGINGS", "§6Leggings of Divan", "Armor", "Legendary", "minecraft:golden_leggings", 0, "23h",
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots (Jade, Amber, Topaz)"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 7, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        addForge("DIVAN_BOOTS", "§6Boots of Divan", "Armor", "Legendary", "minecraft:golden_boots", 0, "23h",
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots (Jade, Amber, Topaz)"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 4, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        IngredientSlot sorrow = ing("SORROW", "§9Sorrow", 3, "minecraft:ghast_tear");
        addCraft("SORROW_HELMET", "§6Sorrow Helmet", "Armor", "Legendary", "minecraft:chainmail_helmet", 0,
                new String[]{"§715x Sorrow (from Ghosts)", "§7Topaz + Universal Slots"},
                new IngredientSlot[]{sorrow, sorrow, sorrow, sorrow, null, sorrow, null, null, null});
        addCraft("SORROW_CHESTPLATE", "§6Sorrow Chestplate", "Armor", "Legendary", "minecraft:chainmail_chestplate", 0,
                new String[]{"§724x Sorrow (from Ghosts)", "§7Topaz + Universal Slots"},
                new IngredientSlot[]{sorrow, null, sorrow, sorrow, sorrow, sorrow, sorrow, sorrow, sorrow});
        addCraft("SORROW_LEGGINGS", "§6Sorrow Leggings", "Armor", "Legendary", "minecraft:chainmail_leggings", 0,
                new String[]{"§721x Sorrow (from Ghosts)", "§7Topaz + Universal Slots"},
                new IngredientSlot[]{sorrow, sorrow, sorrow, sorrow, null, sorrow, sorrow, null, sorrow});
        addCraft("SORROW_BOOTS", "§6Sorrow Boots", "Armor", "Legendary", "minecraft:chainmail_boots", 0,
                new String[]{"§712x Sorrow (from Ghosts)", "§7Topaz + Universal Slots"},
                new IngredientSlot[]{null, null, null, sorrow, null, sorrow, sorrow, null, sorrow});

        // Drills & Gauntlet
        addForge("GEMSTONE_GAUNTLET", "§6Gemstone Gauntlet", "Tool", "Legendary", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 6", "§7Breaking Power 8 + 5 Gemstone Slots"},
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 8, "minecraft:stained_glass", 14),
                ing("ENCHANTED_GOLD_BLOCK", "§9Enchanted Gold Block", 16, "minecraft:gold_block"));

        addForge("RUBY_DRILL_TX15", "§9Ruby Drill TX-15", "Tool", "Rare", "minecraft:prismarine_shard", 0, "1h",
                new String[]{"§7HOTM Tier 3", "§7Breaking Power 7"},
                ing("FUEL_TANK", "§9Fuel Tank", 1, "minecraft:bucket"),
                ing("DRILL_ENGINE", "§9Drill Motor", 1, "minecraft:piston"),
                ing("FINE_RUBY_GEM", "§9Fine Ruby Gemstone", 6, "minecraft:stained_glass", 14));

        addForge("GEMSTONE_DRILL_LT522", "§9Gemstone Drill LT-522", "Tool", "Rare", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 4", "§7Breaking Power 8"},
                ing("RUBY_DRILL_TX15", "§9Ruby Drill TX-15", 1, "minecraft:prismarine_shard"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 3, "minecraft:stained_glass_pane", 2));

        addForge("TOPAZ_DRILL_KGR12", "§5Topaz Drill KGR-12", "Tool", "Epic", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 5", "§7Breaking Power 9"},
                ing("GEMSTONE_DRILL_LT522", "§9Gemstone Drill LT-522", 1, "minecraft:prismarine_shard"),
                ing("FLAWLESS_TOPAZ_GEM", "§5Flawless Topaz Gemstone", 1, "minecraft:stained_glass", 4),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 3, "minecraft:stained_glass_pane", 2),
                ing("MAGMA_CORE", "§9Magma Core", 8, "minecraft:magma_cream"));

        addForge("JASPER_DRILL_X", "§5Jasper Drill X", "Tool", "Epic", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 6", "§7Breaking Power 9 + Extra Gemstone Fortune"},
                ing("TOPAZ_DRILL_KGR12", "§5Topaz Drill KGR-12", 1, "minecraft:prismarine_shard"),
                ing("FLAWLESS_JASPER_GEM", "§5Flawless Jasper Gemstone", 1, "minecraft:stained_glass", 2),
                ing("TREASURITE", "§5Treasurite", 100, "minecraft:dye", 12),
                ing("MAGMA_CORE", "§9Magma Core", 16, "minecraft:magma_cream"));

        addForge("TITANIUM_DRILL_655", "§6Titanium Drill DR-X655", "Tool", "Legendary", "minecraft:prismarine_shard", 0, "30s",
                new String[]{"§7HOTM Tier 7", "§7Breaking Power 9"},
                ing("TITANIUM_DRILL_555", "§5Titanium Drill DR-X555", 1, "minecraft:prismarine_shard"),
                ing("CORLEONITE", "§9Corleonite", 30, "minecraft:nether_star"),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14),
                ing("REFINED_DIAMOND", "§5Refined Diamond", 5, "minecraft:diamond"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 16, "minecraft:stained_glass_pane", 2),
                ing("REFINED_TITANIUM", "§5Refined Titanium", 32, "minecraft:iron_ingot"),
                ing("MITHRIL_PLATE", "§5Mithril Plate", 2, "minecraft:heavy_weighted_pressure_plate"));

        // Slayer & Dungeon Staples
        IngredientSlot visc = ing("REVENANT_VISCERA", "§9Revenant Viscera", 64, "minecraft:cooked_porkchop");
        IngredientSlot shard = ing("SHARD_OF_THE_SHREDDED", "§6Shard of the Shredded", 1, "minecraft:diamond");
        addCraft("AXE_OF_THE_SHREDDED", "§6Axe of the Shredded", "Weapon", "Legendary", "minecraft:diamond_axe", 0,
                new String[]{"§7Zombie Slayer 8", "§7Right-Click: Throw Axe"},
                new IngredientSlot[]{shard, shard, visc, shard, ing("REAPER_FALCHION", "§5Reaper Falchion", 1, "minecraft:diamond_sword"), visc, shard, visc, null});

        addCraft("WARDEN_HELMET", "§6Warden Helmet", "Armor", "Legendary", "minecraft:diamond_helmet", 0,
                new String[]{"§7Zombie Slayer 8", "§7Halves Speed for massive melee damage"},
                new IngredientSlot[]{
                        ing("REVIVED_HEART", "§5Revived Heart", 1, "minecraft:skull"),
                        ing("WARDEN_HEART", "§6Warden Heart", 1, "minecraft:skull"),
                        ing("REVIVED_HEART", "§5Revived Heart", 1, "minecraft:skull"),
                        ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 2, "minecraft:iron_block"),
                        null,
                        ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 2, "minecraft:iron_block"),
                        null, null, null
                });

        addCraft("ATOMSPLIT_KATANA", "§6Atomsplit Katana", "Weapon", "Legendary", "minecraft:diamond_sword", 0,
                new String[]{"§7Enderman Slayer 6", "§7+300% Damage to Endermen"},
                new IngredientSlot[]{
                        null, ing("NULL_BLADE", "§5Null Blade", 2, "minecraft:diamond_sword"), null,
                        null, ing("VORPAL_KATANA", "§5Vorpal Katana", 1, "minecraft:diamond_sword"), null,
                        null, ing("REFINED_MITHRIL", "§5Refined Mithril", 8, "minecraft:prismarine_crystals"), null
                });

        IngredientSlot ovoid32 = ing("NULL_OVOID", "§9Null Ovoid", 32, "minecraft:ender_eye");
        IngredientSlot qtz = ing("ENCHANTED_QUARTZ_BLOCK", "§9Enchanted Quartz Block", 32, "minecraft:quartz_block");
        addCraft("JUJU_SHORTBOW", "§5Juju Shortbow", "Weapon", "Epic", "minecraft:bow", 0,
                new String[]{"§7Enderman Slayer 5", "§7Instant shoot + hits 3 mobs"},
                new IngredientSlot[]{
                        null, ovoid32, ing("ENCHANTED_STRING", "§aEnchanted String", 64, "minecraft:string"),
                        qtz, null, ing("ENCHANTED_STRING", "§aEnchanted String", 64, "minecraft:string"),
                        null, ovoid32, ing("ENCHANTED_STRING", "§aEnchanted String", 64, "minecraft:string")
                });

        addCraft("TERMINATOR", "§6Terminator", "Weapon", "Legendary", "minecraft:bow", 0,
                new String[]{"§7Enderman Slayer 7", "§7Shoots 3 arrows instantly"},
                new IngredientSlot[]{
                        null, ing("JUDGEMENT_CORE", "§6Judgement Core", 1, "minecraft:skull"), ing("TARANTULA_SILK", "§9Tarantula Silk", 64, "minecraft:web"),
                        ing("TESSELLATED_ENDER_PEARL", "§9Tessellated Ender Pearl", 8, "minecraft:ender_pearl"), ing("BRAIDED_GRIFFIN_FEATHER", "§9Braided Griffin Feather", 4, "minecraft:feather"), ing("TARANTULA_SILK", "§9Tarantula Silk", 64, "minecraft:web"),
                        null, ing("NULL_BLADE", "§5Null Blade", 3, "minecraft:diamond_sword"), ing("TARANTULA_SILK", "§9Tarantula Silk", 64, "minecraft:web")
                });

        IngredientSlot lasr = ing("LASR_EYE", "§5L.A.S.R.'s Eye", 1, "minecraft:ender_eye");
        addCraft("HYPERION", "§6Hyperion", "Weapon", "Legendary", "minecraft:iron_sword", 0,
                new String[]{"§7Floor 7 Completion Required", "§7Wither Impact Mage Blade"},
                new IngredientSlot[]{lasr, lasr, lasr, lasr, ing("NECRON_BLADE", "§6Necron's Blade (Unrefined)", 1, "minecraft:iron_sword"), lasr, lasr, lasr, lasr});

        addCraft("ASPECT_OF_THE_VOID", "§5Aspect of the Void", "Tool", "Epic", "minecraft:diamond_shovel", 0,
                new String[]{"§7Enderman Slayer 6", "§7Instant Transmission + Etherwarp"},
                new IngredientSlot[]{
                        null, ing("NULL_OVOID", "§9Null Ovoid", 16, "minecraft:ender_eye"), null,
                        null, ing("ASPECT_OF_THE_END", "§9Aspect of the End", 1, "minecraft:diamond_sword"), null,
                        null, ing("NULL_OVOID", "§9Null Ovoid", 16, "minecraft:ender_eye"), null
                });

        addCraft("ASPECT_OF_THE_END", "§9Aspect of the End", "Weapon", "Rare", "minecraft:diamond_sword", 0,
                new String[]{"§7Ender Pearl Collection VIII", "§7Teleports 8 blocks ahead"},
                new IngredientSlot[]{
                        null, ing("ENCHANTED_EYE_OF_ENDER", "§aEnchanted Eye of Ender", 16, "minecraft:ender_eye"), null,
                        null, ing("ENCHANTED_EYE_OF_ENDER", "§aEnchanted Eye of Ender", 16, "minecraft:ender_eye"), null,
                        null, ing("ENCHANTED_DIAMOND", "§aEnchanted Diamond", 1, "minecraft:diamond"), null
                });

        addInfo("WISHING_COMPASS", "§aWishing Compass", "Mining", "Uncommon", "minecraft:compass", 0,
                "§7Points to the closest Crystal Hollows structure",
                "§eTracked automatically by McQueen's mod!");
    }

    private static String formatPrettyName(String id) {
        String[] parts = id.split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i].toLowerCase(Locale.US);
            if (p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" ");
            sb.append(Character.toUpperCase(p.charAt(0)));
            if (p.length() > 1) sb.append(p.substring(1));
        }
        return sb.toString();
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
        return IconLibrary.resolveVanilla(itemId, meta);
    }
}
