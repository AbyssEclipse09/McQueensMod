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
        NPC_SHOP,
        MOB_DROP,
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
                if (linked != null) return linked.getIconStack();
            }
            if (cachedStack == null) {
                cachedStack = IconLibrary.resolveVanilla(iconId, iconMeta);
            }
            return cachedStack;
        }
    }

    public static class DropSource {
        public final String mobName;
        public final int mobLevel;
        public final String chance;
        public final String extraNote;

        public DropSource(String mobName, int mobLevel, String chance, String extraNote) {
            this.mobName = mobName == null ? "Mob" : mobName;
            this.mobLevel = mobLevel;
            this.chance = chance == null ? "" : chance;
            this.extraNote = extraNote == null ? "" : extraNote;
        }
    }

    public static class NpcOffer {
        public final String npcName;
        public final String island;
        public final int x, y, z;
        public final boolean hasCoords;
        public final int outputCount;
        public final List<IngredientSlot> costs = new ArrayList<IngredientSlot>();

        public NpcOffer(String npcName, String island, int x, int y, int z, boolean hasCoords, int outputCount) {
            this.npcName = npcName == null ? "NPC" : npcName;
            this.island = island == null ? "SkyBlock" : island;
            this.x = x;
            this.y = y;
            this.z = z;
            this.hasCoords = hasCoords;
            this.outputCount = Math.max(1, outputCount);
        }
    }

    public static class RecipeVariant {
        public final RecipeType type;
        public final String title;
        public final int forgeDurationSeconds;
        public final String forgeTime;
        public final int outputCount;
        public final IngredientSlot[] grid = new IngredientSlot[9];
        public final List<IngredientSlot> forgeInputs = new ArrayList<IngredientSlot>();
        public NpcOffer npcOffer = null;
        public final List<DropSource> mobDrops = new ArrayList<DropSource>();

        public RecipeVariant(RecipeType type, String title, int forgeDurationSeconds, int outputCount) {
            this.type = type;
            this.title = title == null ? "" : title;
            this.forgeDurationSeconds = Math.max(0, forgeDurationSeconds);
            this.forgeTime = formatSeconds(this.forgeDurationSeconds);
            this.outputCount = Math.max(1, outputCount);
        }

        public String getAdjustedForgeTime(McQueenConfig cfg) {
            if (forgeDurationSeconds <= 0) return forgeTime;
            if (cfg == null || cfg.quickForgeLevel <= 0) return formatSeconds(forgeDurationSeconds);
            return formatSeconds(cfg.applyQuickForgeSeconds(forgeDurationSeconds));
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
        // Raw NBT stored as string -> parsed LAZILY on first render for 60+ FPS startup!
        public final String rawNbt;
        public final List<RecipeVariant> recipes = new ArrayList<RecipeVariant>();
        public final List<String> lore = new ArrayList<String>();
        private ItemStack cachedStack;
        private boolean stackResolved = false;

        public RecipeEntry(String id, String displayName, String category, String rarity, String iconId, int iconMeta, String rawNbt) {
            this.id = id;
            this.displayName = cleanPlaceholders(displayName);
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

        public ItemStack getIconStack() {
            if (!stackResolved) {
                stackResolved = true;
                ItemStack stack = IconLibrary.resolveVanilla(iconId, iconMeta);
                if (!rawNbt.isEmpty()) {
                    try {
                        NBTTagCompound tag = JsonToNBT.getTagFromJson(rawNbt);
                        if (tag != null) {
                            if (tag.hasKey("SkullOwner", 10)) {
                                NBTTagCompound so = tag.getCompoundTag("SkullOwner");
                                if (!so.hasKey("Name", 8)) {
                                    String sid = so.hasKey("Id", 8) ? so.getString("Id") : id;
                                    so.setString("Name", sid == null || sid.isEmpty() ? id : sid);
                                }
                            }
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
    // Pending NPC offers & Mob drops collected from NPC/Monster JSON files during directory load
    private final Map<String, List<NpcOffer>> pendingNpcOffers = new HashMap<String, List<NpcOffer>>();
    private final Map<String, List<DropSource>> pendingMobDrops = new HashMap<String, List<DropSource>>();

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

    public boolean isSyncing() { return syncing; }
    public String getSyncStatus() { return syncStatus; }
    public int getTotalCount() { return allEntries.size(); }
    public int getCustomCount() { return customCount; }
    public int getSyncedCount() { return syncedCount; }
    public String getCustomFolderPath() { return "config/mcqueen_recipes/"; }

    public synchronized void reloadAll() {
        allEntries.clear();
        byId.clear();
        usesIndex.clear();
        pendingNpcOffers.clear();
        pendingMobDrops.clear();
        customCount = 0;
        syncedCount = 0;

        loadBuiltInRecipes();
        unpackAnyLocalZipInCustomFolder();
        syncedCount = loadJsonDirectory(repoCacheFolder, false);
        customCount = loadJsonDirectory(customFolder, true);

        // Attach discovered NPC Shops and Mob Drop tables onto their target items!
        attachPendingNpcAndDrops();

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

    private void attachPendingNpcAndDrops() {
        for (Map.Entry<String, List<NpcOffer>> e : pendingNpcOffers.entrySet()) {
            RecipeEntry target = findById(e.getKey());
            if (target == null) continue;
            for (NpcOffer offer : e.getValue()) {
                RecipeVariant rv = new RecipeVariant(RecipeType.NPC_SHOP, "NPC Shop: " + offer.npcName, 0, offer.outputCount);
                rv.npcOffer = offer;
                target.recipes.add(rv);
            }
        }
        for (Map.Entry<String, List<DropSource>> e : pendingMobDrops.entrySet()) {
            RecipeEntry target = findById(e.getKey());
            if (target == null) continue;
            RecipeVariant rv = new RecipeVariant(RecipeType.MOB_DROP, "Mob Drops", 0, 1);
            rv.mobDrops.addAll(e.getValue());
            target.recipes.add(rv);
        }
        pendingNpcOffers.clear();
        pendingMobDrops.clear();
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
                    if (code != 200) throw new Exception("HTTP " + code);

                    syncStatus = "Downloading & unpacking items...";
                    in = new BufferedInputStream(conn.getInputStream(), 32768);
                    zis = new ZipInputStream(in);

                    int extracted = extractItemsFromZip(zis, repoCacheFolder);
                    if (extracted <= 0) throw new Exception("No item JSONs found");

                    syncStatus = "Indexing " + extracted + " items...";
                    reloadAll();

                    final int total = getTotalCount();
                    Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                        @Override
                        public void run() {
                            CompassTracker.sendChat(EnumChatFormatting.GREEN + "SkyBlock Repo synced! "
                                    + EnumChatFormatting.AQUA + total + EnumChatFormatting.GREEN
                                    + " items, Forge, NPC & Mob drops cached offline.");
                        }
                    });
                } catch (final Exception ex) {
                    syncStatus = "Sync failed: " + ex.getMessage();
                    Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                        @Override
                        public void run() {
                            CompassTracker.sendChat(EnumChatFormatting.RED + "Repo sync failed: " + ex.getMessage());
                            CompassTracker.sendChat(EnumChatFormatting.GRAY + "Backup: Drop master.zip in config/mcqueen_recipes/ and run /mq recipes.");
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
            conn.setRequestProperty("User-Agent", "McQueensMod-Fakepixel/5.0");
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
            if (idx >= 0) fileName = name.substring(idx + 7);
            else if (name.startsWith("items/")) fileName = name.substring(6);
            if (fileName == null || fileName.contains("/") || !fileName.toLowerCase(Locale.US).endsWith(".json")) {
                continue;
            }
            File target = new File(outDir, fileName);
            FileOutputStream fos = null;
            try {
                fos = new FileOutputStream(target);
                int len;
                while ((len = zis.read(buf)) > 0) fos.write(buf, 0, len);
                count++;
                if (count % 300 == 0) syncStatus = "Extracted " + count + " items...";
            } finally {
                if (fos != null) try { fos.close(); } catch (Exception ignored) {}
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
                    if (n > 0) f.renameTo(new File(customFolder, f.getName() + ".imported"));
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
            for (int v = 0; v < result.recipes.size(); v++) {
                RecipeVariant rv = result.recipes.get(v);
                if (rv.type == RecipeType.CRAFTING) {
                    for (int s = 0; s < 9; s++) addUseLink(rv.grid[s], result);
                } else if (rv.type == RecipeType.FORGE) {
                    for (int s = 0; s < rv.forgeInputs.size(); s++) addUseLink(rv.forgeInputs.get(s), result);
                } else if (rv.type == RecipeType.NPC_SHOP && rv.npcOffer != null) {
                    for (int s = 0; s < rv.npcOffer.costs.size(); s++) addUseLink(rv.npcOffer.costs.get(s), result);
                }
            }
        }
    }

    private void addUseLink(IngredientSlot slot, RecipeEntry result) {
        if (slot == null || slot.itemId.isEmpty() || slot.itemId.equals("SKYBLOCK_COIN")) return;
        String key = slot.itemId.toUpperCase(Locale.US);
        List<RecipeEntry> list = usesIndex.get(key);
        if (list == null) {
            list = new ArrayList<RecipeEntry>();
            usesIndex.put(key, list);
        }
        if (!list.contains(result)) list.add(result);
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

            if (favorites != null && favorites.contains(e.id)) favMatches.add(e);
            else normalMatches.add(e);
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

    // Returns direct ingredients for Pinned Recipe HUD (with clean name -> required count)
    public Map<String, Integer> getDirectRequirements(RecipeEntry entry, int variantIdx) {
        Map<String, Integer> map = new LinkedHashMap<String, Integer>();
        if (entry == null || entry.recipes.isEmpty()) return map;
        int idx = Math.max(0, Math.min(variantIdx, entry.recipes.size() - 1));
        RecipeVariant rv = entry.recipes.get(idx);
        List<IngredientSlot> slots = new ArrayList<IngredientSlot>();
        if (rv.type == RecipeType.CRAFTING) {
            for (int i = 0; i < 9; i++) if (rv.grid[i] != null) slots.add(rv.grid[i]);
        } else if (rv.type == RecipeType.FORGE) {
            slots.addAll(rv.forgeInputs);
        } else if (rv.type == RecipeType.NPC_SHOP && rv.npcOffer != null) {
            slots.addAll(rv.npcOffer.costs);
        }
        for (int i = 0; i < slots.size(); i++) {
            IngredientSlot s = slots.get(i);
            RecipeEntry linked = findByIngredient(s);
            String label = (linked != null ? linked.displayName : s.displayName).replaceAll("§.", "").trim();
            if (label.isEmpty()) label = formatPrettyName(s.itemId);
            Integer cur = map.get(label);
            map.put(label, (cur == null ? 0 : cur) + s.count);
        }
        return map;
    }

    public Map<String, Integer> computeBaseMaterials(RecipeEntry entry, int variantIdx) {
        Map<String, Integer> totals = new LinkedHashMap<String, Integer>();
        if (entry == null || entry.recipes.isEmpty()) return totals;
        int idx = Math.max(0, Math.min(variantIdx, entry.recipes.size() - 1));
        RecipeVariant rv = entry.recipes.get(idx);
        if (rv.type == RecipeType.CRAFTING || rv.type == RecipeType.FORGE) {
            accumulateVariant(entry, rv, 1, 0, totals);
        }
        return totals;
    }

    private void accumulateVariant(RecipeEntry owner, RecipeVariant rv, int mult, int depth, Map<String, Integer> totals) {
        List<IngredientSlot> inputs = new ArrayList<IngredientSlot>();
        if (rv.type == RecipeType.FORGE) inputs.addAll(rv.forgeInputs);
        else if (rv.type == RecipeType.CRAFTING) {
            for (int i = 0; i < 9; i++) if (rv.grid[i] != null) inputs.add(rv.grid[i]);
        }

        for (IngredientSlot slot : inputs) {
            int needed = slot.count * mult;
            RecipeEntry sub = (depth < 3) ? findByIngredient(slot) : null;
            if (sub != null && sub != owner && !sub.recipes.isEmpty()
                    && (sub.recipes.get(0).type == RecipeType.CRAFTING || sub.recipes.get(0).type == RecipeType.FORGE)) {
                accumulateVariant(sub, sub.recipes.get(0), needed, depth + 1, totals);
            } else {
                String pretty = slot.displayName.replaceAll("§.", "").trim();
                if (pretty.isEmpty()) pretty = formatPrettyName(slot.itemId);
                Integer cur = totals.get(pretty);
                totals.put(pretty, (cur == null ? 0 : cur) + needed);
            }
        }
    }

    private void register(RecipeEntry entry) {
        String key = entry.id.toUpperCase(Locale.US);
        if (byId.containsKey(key)) {
            allEntries.remove(byId.get(key));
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
                String cleanNpcName = name.replaceAll("§.", "").replace("(NPC)", "").trim();

                // Check if this JSON is an NPC file or Monster file with coordinates / shops / mob drops
                boolean hasCoords = obj.has("x") && obj.has("y") && obj.has("z");
                int nx = hasCoords ? obj.get("x").getAsInt() : 0;
                int ny = hasCoords ? obj.get("y").getAsInt() : 0;
                int nz = hasCoords ? obj.get("z").getAsInt() : 0;
                String island = getStr(obj, "island", "SkyBlock");

                if (obj.has("recipes") && obj.get("recipes").isJsonArray()) {
                    JsonArray arr = obj.getAsJsonArray("recipes");
                    for (int i = 0; i < arr.size(); i++) {
                        if (!arr.get(i).isJsonObject()) continue;
                        JsonObject rObj = arr.get(i).getAsJsonObject();
                        String rType = getStr(rObj, "type", "").toLowerCase(Locale.US);

                        if (rType.equals("npc_shop") || rType.equals("trade")) {
                            String resTok = getStr(rObj, "result", "");
                            IngredientSlot resSlot = parseNeuIngredient(resTok);
                            if (resSlot != null && !resSlot.itemId.isEmpty()) {
                                NpcOffer offer = new NpcOffer(cleanNpcName, formatIslandName(island), nx, ny, nz, hasCoords, resSlot.count);
                                if (rObj.has("cost") && rObj.get("cost").isJsonArray()) {
                                    JsonArray costs = rObj.getAsJsonArray("cost");
                                    for (int c = 0; c < costs.size(); c++) {
                                        IngredientSlot cs = parseNeuIngredient(costs.get(c).getAsString());
                                        if (cs != null) offer.costs.add(cs);
                                    }
                                }
                                if (!offer.costs.isEmpty()) {
                                    addPendingNpcOffer(resSlot.itemId, offer);
                                }
                            }
                        } else if (rType.equals("drops") && rObj.has("drops") && rObj.get("drops").isJsonArray()) {
                            String mobName = getStr(rObj, "name", cleanNpcName).replaceAll("§.", "").trim();
                            int mobLvl = rObj.has("level") ? rObj.get("level").getAsInt() : 0;
                            JsonArray dropsArr = rObj.getAsJsonArray("drops");
                            for (int j = 0; j < dropsArr.size(); j++) {
                                if (!dropsArr.get(j).isJsonObject()) continue;
                                JsonObject dObj = dropsArr.get(j).getAsJsonObject();
                                IngredientSlot dSlot = parseNeuIngredient(getStr(dObj, "id", ""));
                                if (dSlot != null && !dSlot.itemId.isEmpty()) {
                                    String chance = getStr(dObj, "chance", "");
                                    String extra = "";
                                    if (dObj.has("extra") && dObj.get("extra").isJsonArray() && dObj.getAsJsonArray("extra").size() > 0) {
                                        extra = dObj.getAsJsonArray("extra").get(0).getAsString().replaceAll("§.", "");
                                    }
                                    addPendingMobDrop(dSlot.itemId, new DropSource(mobName, mobLvl, chance, extra));
                                }
                            }
                        }
                    }
                }

                // Skip adding pure NPC/Monster index entries into the playable item grid
                if (id.endsWith("_NPC") || id.endsWith("_MONSTER") || id.endsWith("_BOSS") || id.endsWith("_MINIBOSS")) {
                    continue;
                }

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
                for (int i = 0; i < maxLore; i++) entry.lore.add(cleanPlaceholders(loreList.get(i)));

                if (obj.has("recipe") && obj.get("recipe").isJsonObject()) {
                    RecipeVariant v = parseCraftingObject(obj.getAsJsonObject("recipe"));
                    if (v != null) entry.recipes.add(v);
                }

                if (obj.has("recipes") && obj.get("recipes").isJsonArray()) {
                    JsonArray arr = obj.getAsJsonArray("recipes");
                    for (int i = 0; i < arr.size(); i++) {
                        if (!arr.get(i).isJsonObject()) continue;
                        JsonObject rObj = arr.get(i).getAsJsonObject();
                        String rType = getStr(rObj, "type", "").toLowerCase(Locale.US);
                        if (rType.equals("forge") && rObj.has("inputs") && rObj.get("inputs").isJsonArray()) {
                            int durSec = rObj.has("duration") ? rObj.get("duration").getAsInt() : 0;
                            int outCnt = rObj.has("count") ? rObj.get("count").getAsInt() : 1;
                            RecipeVariant fv = new RecipeVariant(RecipeType.FORGE, "Dwarven Forge", durSec, outCnt);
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

                if (!isCustomOverride && entry.recipes.isEmpty() && byId.containsKey(id)) {
                    entry.recipes.addAll(byId.get(id).recipes);
                }

                register(entry);
                loaded++;
            } catch (Exception ignored) {
            } finally {
                if (reader != null) try { reader.close(); } catch (Exception ignored) {}
            }
        }
        return loaded;
    }

    private void addPendingNpcOffer(String itemId, NpcOffer offer) {
        String k = itemId.toUpperCase(Locale.US);
        List<NpcOffer> list = pendingNpcOffers.get(k);
        if (list == null) {
            list = new ArrayList<NpcOffer>();
            pendingNpcOffers.put(k, list);
        }
        list.add(offer);
    }

    private void addPendingMobDrop(String itemId, DropSource src) {
        String k = itemId.toUpperCase(Locale.US);
        List<DropSource> list = pendingMobDrops.get(k);
        if (list == null) {
            list = new ArrayList<DropSource>();
            pendingMobDrops.put(k, list);
        }
        if (list.size() < 12) list.add(src);
    }

    private static RecipeVariant parseCraftingObject(JsonObject rec) {
        String[] keys = {"A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"};
        int outCnt = rec.has("count") ? rec.get("count").getAsInt() : 1;
        RecipeVariant cv = new RecipeVariant(RecipeType.CRAFTING, "Crafting Table", 0, outCnt);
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
            } catch (NumberFormatException ignored) {}
        }
        if (id.isEmpty()) return null;
        if (id.equalsIgnoreCase("SKYBLOCK_COIN")) {
            return new IngredientSlot("SKYBLOCK_COIN", "§6" + formatCoins(count) + " Coins", count, "minecraft:gold_ingot", 0);
        }
        return new IngredientSlot(id.toUpperCase(Locale.US), "§f" + formatPrettyName(id), count, "minecraft:paper", 0);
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
        if (tail.contains("helmet") || tail.contains("chestplate") || tail.contains("leggings") || tail.contains("boots") || tail.contains("cloak") || tail.contains("necklace") || tail.contains("belt") || tail.contains("gloves")) return "Armor";
        if (tail.contains("sword") || tail.contains("bow") || tail.contains("wand") || tail.contains("longsword") || tail.contains("gauntlet")) return "Weapon";
        if (tail.contains("drill") || tail.contains("pickaxe") || tail.contains("hoe") || tail.contains("axe") || tail.contains("fishing rod") || tail.contains("shovel")) return "Tool";
        if (tail.contains("accessory") || tail.contains("hatcessory")) return "Accessory";
        if (tail.contains("dungeon")) return "Dungeon";
        if (obj.has("recipes") && obj.get("recipes").toString().contains("\"forge\"")) return "Forge";
        if (lowName.contains("gemstone") || lowName.contains("mithril") || lowName.contains("titanium") || lowName.contains("divan") || lowName.contains("sorrow")) return "Mining";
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

    // --- Built-In Offline SkyBlock Essentials (Crafting, Forge, Mob Drops, NPC Shops) ---

    private static IngredientSlot ing(String id, String name, int count, String icon, int meta) {
        return new IngredientSlot(id, name, count, icon, meta);
    }

    private static IngredientSlot ing(String id, String name, int count, String icon) {
        return new IngredientSlot(id, name, count, icon, 0);
    }

    private void addForge(String id, String name, String cat, String rarity, String icon, int meta, int durSec, String[] loreLines, IngredientSlot... inputs) {
        RecipeEntry e = new RecipeEntry(id, name, cat, rarity, icon, meta, "");
        RecipeVariant v = new RecipeVariant(RecipeType.FORGE, "Dwarven Forge", durSec, 1);
        for (IngredientSlot s : inputs) if (s != null) v.forgeInputs.add(s);
        e.recipes.add(v);
        if (loreLines != null) for (String l : loreLines) e.lore.add(l);
        register(e);
    }

    private void addCraft(String id, String name, String cat, String rarity, String icon, int meta, String[] loreLines, IngredientSlot[] gridSlots) {
        RecipeEntry e = new RecipeEntry(id, name, cat, rarity, icon, meta, "");
        RecipeVariant v = new RecipeVariant(RecipeType.CRAFTING, "Crafting Table", 0, 1);
        for (int i = 0; i < 9 && i < gridSlots.length; i++) v.grid[i] = gridSlots[i];
        e.recipes.add(v);
        if (loreLines != null) for (String l : loreLines) e.lore.add(l);
        register(e);
    }

    private void loadBuiltInRecipes() {
        // Forge Core (exact base seconds so Quick Forge 0..20 calculates live reduced times!)
        addForge("REFINED_DIAMOND", "§5Refined Diamond", "Forge", "Epic", "minecraft:diamond", 0, 28800,
                new String[]{"§7HOTM Tier 2", "§7Core Forge material for drills & armor"},
                ing("ENCHANTED_DIAMOND_BLOCK", "§9Enchanted Diamond Block", 2, "minecraft:diamond_block"));

        addForge("REFINED_MITHRIL", "§5Refined Mithril", "Forge", "Epic", "minecraft:prismarine_crystals", 0, 21600,
                new String[]{"§7HOTM Tier 2", "§7Core Forge material for Mithril & Divan gear"},
                ing("ENCHANTED_MITHRIL", "§aEnchanted Mithril", 160, "minecraft:prismarine_crystals"));

        addForge("REFINED_TITANIUM", "§5Refined Titanium", "Forge", "Epic", "minecraft:iron_ingot", 0, 43200,
                new String[]{"§7HOTM Tier 2", "§7Used in Titanium Drills & Plates"},
                ing("ENCHANTED_TITANIUM", "§9Enchanted Titanium", 16, "minecraft:iron_ingot"));

        addForge("GOLDEN_PLATE", "§9Golden Plate", "Forge", "Rare", "minecraft:light_weighted_pressure_plate", 0, 21600,
                new String[]{"§7HOTM Tier 3"},
                ing("ENCHANTED_GOLD_BLOCK", "§9Enchanted Gold Block", 2, "minecraft:gold_block"),
                ing("GLACITE_JEWEL", "§9Glacite Jewel", 5, "minecraft:prismarine_shard"),
                ing("REFINED_DIAMOND", "§5Refined Diamond", 1, "minecraft:diamond"));

        addForge("MITHRIL_PLATE", "§5Mithril Plate", "Forge", "Epic", "minecraft:heavy_weighted_pressure_plate", 0, 64800,
                new String[]{"§7HOTM Tier 3"},
                ing("REFINED_MITHRIL", "§5Refined Mithril", 5, "minecraft:prismarine_crystals"),
                ing("GOLDEN_PLATE", "§9Golden Plate", 1, "minecraft:light_weighted_pressure_plate"),
                ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 1, "minecraft:iron_block"),
                ing("REFINED_TITANIUM", "§5Refined Titanium", 1, "minecraft:iron_ingot"));

        addForge("DRILL_ENGINE", "§9Drill Motor", "Forge", "Rare", "minecraft:piston", 0, 108000,
                new String[]{"§7HOTM Tier 3"},
                ing("ENCHANTED_IRON_BLOCK", "§9Enchanted Iron Block", 1, "minecraft:iron_block"),
                ing("ENCHANTED_REDSTONE_BLOCK", "§9Enchanted Redstone Block", 3, "minecraft:redstone_block"),
                ing("GOLDEN_PLATE", "§9Golden Plate", 1, "minecraft:light_weighted_pressure_plate"),
                ing("TREASURITE", "§5Treasurite", 10, "minecraft:dye", 12));

        addForge("FUEL_TANK", "§9Fuel Tank", "Forge", "Rare", "minecraft:bucket", 0, 36000,
                new String[]{"§7HOTM Tier 3"},
                ing("ENCHANTED_COAL_BLOCK", "§9Enchanted Coal Block", 2, "minecraft:coal_block"));

        addForge("GEMSTONE_MIXTURE", "§9Gemstone Mixture", "Forge", "Rare", "minecraft:stained_glass_pane", 2, 14400,
                new String[]{"§7HOTM Tier 4", "§7Used in Divan Armor & Gemstone Drills"},
                ing("FINE_JADE_GEM", "§9Fine Jade Gemstone", 4, "minecraft:stained_glass", 5),
                ing("FINE_AMBER_GEM", "§9Fine Amber Gemstone", 4, "minecraft:stained_glass", 1),
                ing("FINE_AMETHYST_GEM", "§9Fine Amethyst Gemstone", 4, "minecraft:stained_glass", 10),
                ing("FINE_SAPPHIRE_GEM", "§9Fine Sapphire Gemstone", 4, "minecraft:stained_glass", 3),
                ing("SLUDGE_JUICE", "§aSludge Juice", 320, "minecraft:slime_ball"));

        // Gemstones
        IngredientSlot fRuby = ing("FINE_RUBY_GEM", "§9Fine Ruby Gemstone", 16, "minecraft:stained_glass", 14);
        addCraft("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", "Mining", "Epic", "minecraft:stained_glass", 14,
                new String[]{"§780x Fine Ruby Gemstone"}, new IngredientSlot[]{null, fRuby, null, fRuby, fRuby, fRuby, null, fRuby, null});

        IngredientSlot fJade = ing("FINE_JADE_GEM", "§9Fine Jade Gemstone", 16, "minecraft:stained_glass", 5);
        addCraft("FLAWLESS_JADE_GEM", "§5Flawless Jade Gemstone", "Mining", "Epic", "minecraft:stained_glass", 5,
                new String[]{"§780x Fine Jade Gemstone"}, new IngredientSlot[]{null, fJade, null, fJade, fJade, fJade, null, fJade, null});

        IngredientSlot fAmber = ing("FINE_AMBER_GEM", "§9Fine Amber Gemstone", 16, "minecraft:stained_glass", 1);
        addCraft("FLAWLESS_AMBER_GEM", "§5Flawless Amber Gemstone", "Mining", "Epic", "minecraft:stained_glass", 1,
                new String[]{"§780x Fine Amber Gemstone"}, new IngredientSlot[]{null, fAmber, null, fAmber, fAmber, fAmber, null, fAmber, null});

        IngredientSlot fTopaz = ing("FINE_TOPAZ_GEM", "§9Fine Topaz Gemstone", 16, "minecraft:stained_glass", 4);
        addCraft("FLAWLESS_TOPAZ_GEM", "§5Flawless Topaz Gemstone", "Mining", "Epic", "minecraft:stained_glass", 4,
                new String[]{"§780x Fine Topaz Gemstone"}, new IngredientSlot[]{null, fTopaz, null, fTopaz, fTopaz, fTopaz, null, fTopaz, null});

        IngredientSlot fJasper = ing("FINE_JASPER_GEM", "§9Fine Jasper Gemstone", 16, "minecraft:stained_glass", 2);
        addCraft("FLAWLESS_JASPER_GEM", "§5Flawless Jasper Gemstone", "Mining", "Epic", "minecraft:stained_glass", 2,
                new String[]{"§780x Fine Jasper Gemstone"}, new IngredientSlot[]{null, fJasper, null, fJasper, fJasper, fJasper, null, fJasper, null});

        addForge("PERFECT_TOPAZ_GEM", "§6Perfect Topaz Gemstone", "Forge", "Legendary", "minecraft:stained_glass", 4, 72000,
                new String[]{"§7HOTM Tier 2", "§7Max Pristine gemstone"},
                ing("FLAWLESS_TOPAZ_GEM", "§5Flawless Topaz Gemstone", 5, "minecraft:stained_glass", 4),
                ing("TOPAZ_CRYSTAL", "§5Topaz Crystal", 1, "minecraft:nether_star"));

        addForge("PERFECT_JADE_GEM", "§6Perfect Jade Gemstone", "Forge", "Legendary", "minecraft:stained_glass", 5, 72000,
                new String[]{"§7HOTM Tier 2", "§7Max Mining Fortune gemstone"},
                ing("FLAWLESS_JADE_GEM", "§5Flawless Jade Gemstone", 5, "minecraft:stained_glass", 5),
                ing("JADE_CRYSTAL", "§5Jade Crystal", 1, "minecraft:nether_star"));

        // Divan & Sorrow Armor
        addForge("DIVAN_HELMET", "§6Helmet of Divan", "Armor", "Legendary", "minecraft:golden_helmet", 0, 82800,
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 5, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        addForge("DIVAN_CHESTPLATE", "§6Chestplate of Divan", "Armor", "Legendary", "minecraft:golden_chestplate", 0, 82800,
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 8, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        addForge("DIVAN_LEGGINGS", "§6Leggings of Divan", "Armor", "Legendary", "minecraft:golden_leggings", 0, 82800,
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 7, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        addForge("DIVAN_BOOTS", "§6Boots of Divan", "Armor", "Legendary", "minecraft:golden_boots", 0, 82800,
                new String[]{"§7HOTM Tier 6", "§75 Gemstone Slots"},
                ing("DIVAN_FRAGMENT", "§5Divan Fragment", 4, "minecraft:gold_nugget"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 10, "minecraft:stained_glass_pane", 2),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14));

        IngredientSlot sorrow = ing("SORROW", "§9Sorrow", 3, "minecraft:ghast_tear");
        addCraft("SORROW_CHESTPLATE", "§6Sorrow Chestplate", "Armor", "Legendary", "minecraft:chainmail_chestplate", 0,
                new String[]{"§724x Sorrow (from Ghosts)", "§7Topaz + Universal Slots"},
                new IngredientSlot[]{sorrow, null, sorrow, sorrow, sorrow, sorrow, sorrow, sorrow, sorrow});

        // Drills & Combat
        addForge("GEMSTONE_GAUNTLET", "§6Gemstone Gauntlet", "Tool", "Legendary", "minecraft:prismarine_shard", 0, 30,
                new String[]{"§7HOTM Tier 6", "§7Breaking Power 8 + 5 Gemstone Slots"},
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 8, "minecraft:stained_glass", 14),
                ing("ENCHANTED_GOLD_BLOCK", "§9Enchanted Gold Block", 16, "minecraft:gold_block"));

        addForge("JASPER_DRILL_X", "§5Jasper Drill X", "Tool", "Epic", "minecraft:prismarine_shard", 0, 30,
                new String[]{"§7HOTM Tier 6", "§7Breaking Power 9"},
                ing("TOPAZ_DRILL_KGR12", "§5Topaz Drill KGR-12", 1, "minecraft:prismarine_shard"),
                ing("FLAWLESS_JASPER_GEM", "§5Flawless Jasper Gemstone", 1, "minecraft:stained_glass", 2),
                ing("TREASURITE", "§5Treasurite", 100, "minecraft:dye", 12),
                ing("MAGMA_CORE", "§9Magma Core", 16, "minecraft:magma_cream"));

        addForge("TITANIUM_DRILL_655", "§6Titanium Drill DR-X655", "Tool", "Legendary", "minecraft:prismarine_shard", 0, 30,
                new String[]{"§7HOTM Tier 7", "§7Breaking Power 9"},
                ing("TITANIUM_DRILL_555", "§5Titanium Drill DR-X555", 1, "minecraft:prismarine_shard"),
                ing("CORLEONITE", "§9Corleonite", 30, "minecraft:nether_star"),
                ing("FLAWLESS_RUBY_GEM", "§5Flawless Ruby Gemstone", 1, "minecraft:stained_glass", 14),
                ing("REFINED_DIAMOND", "§5Refined Diamond", 5, "minecraft:diamond"),
                ing("GEMSTONE_MIXTURE", "§9Gemstone Mixture", 16, "minecraft:stained_glass_pane", 2),
                ing("REFINED_TITANIUM", "§5Refined Titanium", 32, "minecraft:iron_ingot"),
                ing("MITHRIL_PLATE", "§5Mithril Plate", 2, "minecraft:heavy_weighted_pressure_plate"));

        IngredientSlot visc = ing("REVENANT_VISCERA", "§9Revenant Viscera", 64, "minecraft:cooked_porkchop");
        IngredientSlot shard = ing("SHARD_OF_THE_SHREDDED", "§6Shard of the Shredded", 1, "minecraft:diamond");
        addCraft("AXE_OF_THE_SHREDDED", "§6Axe of the Shredded", "Weapon", "Legendary", "minecraft:diamond_axe", 0,
                new String[]{"§7Zombie Slayer 8"},
                new IngredientSlot[]{shard, shard, visc, shard, ing("REAPER_FALCHION", "§5Reaper Falchion", 1, "minecraft:diamond_sword"), visc, shard, visc, null});

        addCraft("ATOMSPLIT_KATANA", "§6Atomsplit Katana", "Weapon", "Legendary", "minecraft:diamond_sword", 0,
                new String[]{"§7Enderman Slayer 6"},
                new IngredientSlot[]{null, ing("NULL_BLADE", "§5Null Blade", 2, "minecraft:diamond_sword"), null,
                        null, ing("VORPAL_KATANA", "§5Vorpal Katana", 1, "minecraft:diamond_sword"), null,
                        null, ing("REFINED_MITHRIL", "§5Refined Mithril", 8, "minecraft:prismarine_crystals"), null});

        addCraft("ASPECT_OF_THE_VOID", "§5Aspect of the Void", "Tool", "Epic", "minecraft:diamond_shovel", 0,
                new String[]{"§7Enderman Slayer 6", "§7Instant Transmission + Etherwarp"},
                new IngredientSlot[]{null, ing("NULL_OVOID", "§9Null Ovoid", 16, "minecraft:ender_eye"), null,
                        null, ing("ASPECT_OF_THE_END", "§9Aspect of the End", 1, "minecraft:diamond_sword"), null,
                        null, ing("NULL_OVOID", "§9Null Ovoid", 16, "minecraft:ender_eye"), null});

        // Built-in Offline Mob Drop & NPC Shop Showcase Items (work even before Sync!)
        RecipeEntry sorrowItem = new RecipeEntry("SORROW", "§9Sorrow", "Material", "Rare", "minecraft:ghast_tear", 0, "");
        sorrowItem.lore.add("§7Dropped by Ghosts in The Mist (Dwarven Mines)");
        RecipeVariant sorrowDrop = new RecipeVariant(RecipeType.MOB_DROP, "Mob Drops", 0, 1);
        sorrowDrop.mobDrops.add(new DropSource("Ghost", 250, "0.12%", "Dwarven Mines - The Mist"));
        sorrowItem.recipes.add(sorrowDrop);
        register(sorrowItem);

        RecipeEntry corlItem = new RecipeEntry("CORLEONITE", "§9Corleonite", "Mining", "Rare", "minecraft:nether_star", 0, "");
        corlItem.lore.add("§7Dropped by Boss Corleone in Mithril Deposits");
        RecipeVariant corlDrop = new RecipeVariant(RecipeType.MOB_DROP, "Mob Drops", 0, 1);
        corlDrop.mobDrops.add(new DropSource("Boss Corleone", 200, "2%", "Crystal Hollows - Mithril Deposits"));
        corlItem.recipes.add(corlDrop);
        register(corlItem);

        RecipeEntry jKey = new RecipeEntry("JUNGLE_KEY", "§5Jungle Key", "Mining", "Epic", "minecraft:tripwire_hook", 0, "");
        jKey.lore.add("§7Opens Jungle Temple in Crystal Hollows");
        RecipeVariant jkDrop = new RecipeVariant(RecipeType.MOB_DROP, "Mob Drops", 0, 1);
        jkDrop.mobDrops.add(new DropSource("Key Guardian", 100, "100%", "Crystal Hollows - Jungle"));
        jKey.recipes.add(jkDrop);
        RecipeVariant jkShop = new RecipeVariant(RecipeType.NPC_SHOP, "NPC Shop: Odawa", 0, 1);
        NpcOffer odawaOffer = new NpcOffer("Odawa", "Crystal Hollows (Jungle)", 0, 0, 0, false, 1);
        odawaOffer.costs.add(ing("WISHING_COMPASS", "§aWishing Compass", 1, "minecraft:compass"));
        odawaOffer.costs.add(ing("SLUDGE_JUICE", "§aSludge Juice", 50, "minecraft:slime_ball"));
        jkShop.npcOffer = odawaOffer;
        jKey.recipes.add(jkShop);
        register(jKey);

        RecipeEntry pick = new RecipeEntry("FRACTURED_MITHRIL_PICKAXE", "§aFractured Mithril Pickaxe", "Tool", "Uncommon", "minecraft:stone_pickaxe", 0, "");
        pick.lore.add("§7Starter Dwarven Mines pickaxe");
        RecipeVariant bubuShop = new RecipeVariant(RecipeType.NPC_SHOP, "NPC Shop: Bubu", 0, 1);
        NpcOffer bubu = new NpcOffer("Bubu", "Dwarven Mines", -11, 201, -104, true, 1);
        bubu.costs.add(ing("SKYBLOCK_COIN", "§610,000 Coins", 10000, "minecraft:gold_ingot"));
        bubuShop.npcOffer = bubu;
        pick.recipes.add(bubuShop);
        register(pick);

        RecipeEntry booster = new RecipeEntry("BOOSTER_COOKIE", "§6Booster Cookie", "Material", "Legendary", "minecraft:cookie", 0, "");
        booster.lore.add("§74 Days of Cookie Buff & Bits");
        RecipeVariant elizShop = new RecipeVariant(RecipeType.NPC_SHOP, "NPC Shop: Elizabeth", 0, 1);
        NpcOffer eliz = new NpcOffer("Elizabeth", "Hub (Community Center)", 0, 71, -101, true, 1);
        eliz.costs.add(ing("SKYBLOCK_COIN", "§6325 Gems / Bazaar", 325, "minecraft:emerald"));
        elizShop.npcOffer = eliz;
        booster.recipes.add(elizShop);
        register(booster);
    }

    private static String formatIslandName(String raw) {
        if (raw == null || raw.isEmpty()) return "SkyBlock";
        String k = raw.toLowerCase(Locale.US);
        if (k.equals("hub")) return "Hub";
        if (k.equals("mining_3")) return "Dwarven Mines";
        if (k.equals("crystal_hollows")) return "Crystal Hollows";
        if (k.equals("combat_3")) return "The End";
        if (k.equals("crimson_isle")) return "Crimson Isle";
        if (k.equals("dungeon_hub")) return "Dungeon Hub";
        return formatPrettyName(raw);
    }

    public static String formatShortCount(int amount) {
        if (amount >= 1000000000) return String.format(Locale.US, "%.1fB", amount / 1000000000.0).replace(".0B", "B");
        if (amount >= 1000000) return String.format(Locale.US, "%.1fM", amount / 1000000.0).replace(".0M", "M");
        if (amount >= 10000) return String.format(Locale.US, "%.0fK", amount / 1000.0);
        if (amount >= 1000) return String.format(Locale.US, "%.1fK", amount / 1000.0).replace(".0K", "K");
        return String.valueOf(amount);
    }

    public static String cleanPlaceholders(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.replace("{LVL}", "100")
                .replace("{0}", "X")
                .replace("{1}", "Y")
                .replace("{2}", "Z")
                .replace("[HEALTH]", "HP")
                .replace("[DEFENSE]", "DEF")
                .replace("[STRENGTH]", "STR")
                .replace("[INTELLIGENCE]", "INT")
                .replace("[SPEED]", "SPD")
                .replace("[CRIT_CHANCE]", "CC")
                .replace("[CRIT_DAMAGE]", "CD")
                .replace("[MAGIC_FIND]", "MF")
                .replace("[MINING_FORTUNE]", "MFort")
                .replace("[MINING_SPEED]", "MSpd");
    }

    private static String formatCoins(int amount) {
        if (amount >= 1000000) return String.format(Locale.US, "%.1fM", amount / 1000000.0);
        if (amount >= 1000) return String.format(Locale.US, "%.1fK", amount / 1000.0);
        return String.valueOf(amount);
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

    public static String formatSeconds(int sec) {
        if (sec <= 0) return "";
        if (sec < 60) return sec + "s";
        int mins = sec / 60;
        int remS = sec % 60;
        if (mins < 60) return remS > 0 ? (mins + "m " + remS + "s") : (mins + "m");
        int hrs = mins / 60;
        int remM = mins % 60;
        if (hrs < 24) return remM > 0 ? (hrs + "h " + remM + "m") : (hrs + "h");
        int days = hrs / 24;
        int remH = hrs % 24;
        return remH > 0 ? (days + "d " + remH + "h") : (days + "d");
    }

    private static String getStr(JsonObject obj, String key, String def) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) return def;
        try { return obj.get(key).getAsString(); } catch (Exception e) { return def; }
    }

    public static ItemStack resolveItemStack(String itemId, int meta) {
        return IconLibrary.resolveVanilla(itemId, meta);
    }
}
