package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.List;
import java.util.Locale;
import java.util.Map;

public class HudRenderer {

    private final McQueenConfig config;
    private final CrystalState crystalState;
    private final CompassTracker tracker;
    private final HollowsUtilities utilities;
    private final RouteManager routeManager;
    private final RecipeDatabase recipeDb;

    private int lastHeldSlot = -1;
    private long heldNameExpireMs = 0L;
    private String lastHeldCustomName = "";

    public HudRenderer(
            McQueenConfig config,
            CrystalState crystalState,
            CompassTracker tracker,
            HollowsUtilities utilities,
            RouteManager routeManager,
            RecipeDatabase recipeDb
    ) {
        this.config = config;
        this.crystalState = crystalState;
        this.tracker = tracker;
        this.utilities = utilities;
        this.routeManager = routeManager;
        this.recipeDb = recipeDb;
    }

    // Render customized Glint / Dye visuals directly on the Hotbar slots (safe client-side clone)
    @SubscribeEvent
    public void onRenderHotbarPost(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.HOTBAR) return;
        if (!config.enabled || !config.customizerEnabled || config.customItems.isEmpty()) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;

        ScaledResolution sr = event.resolution;
        int centerX = sr.getScaledWidth() / 2;
        int slotY = sr.getScaledHeight() - 19;

        for (int i = 0; i < 9; i++) {
            ItemStack st = mc.thePlayer.inventory.mainInventory[i];
            if (st == null) continue;
            String key = ItemCustomizer.getItemKey(st);
            if (key == null) continue;
            McQueenConfig.CustomItemData data = config.customItems.get(key);
            if (data == null) continue;
            int slotX = centerX - 90 + i * 20 + 2;
            ItemCustomizer.renderCustomSlotVisual(mc, st, data, slotX, slotY, false);
        }
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Text event) {
        if (!config.enabled) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.gameSettings.showDebugInfo) return;

        FontRenderer fr = mc.fontRendererObj;
        if (fr == null) return;

        boolean preview = mc.currentScreen != null && "McQueenGui".equals(mc.currentScreen.getClass().getSimpleName());
        boolean inCH = crystalState.isInCrystalHollows();

        int routeHudX = config.hudX;
        int routeHudY = config.hudY;

        // 1. Crystal Hollows HUDs
        if (inCH || preview) {
            if (config.timerHudEnabled) {
                double left = tracker.getCooldownSecondsLeft();
                String text;
                if (left > 0.05) {
                    EnumChatFormatting col = left <= 5.0 ? EnumChatFormatting.YELLOW : EnumChatFormatting.RED;
                    text = EnumChatFormatting.AQUA + "Compass: " + col + String.format(Locale.US, "%.1fs", left);
                } else {
                    text = EnumChatFormatting.AQUA + "Compass: " + EnumChatFormatting.GREEN + "Ready!";
                }
                fr.drawStringWithShadow(text, config.hudX, config.hudY, 0xFFFFFF);
            }

            int cx = config.checklistX;
            int cy = config.checklistY;

            if (config.lobbyDayEnabled) {
                int day = crystalState.getLobbyDay();
                EnumChatFormatting dayCol = day < 10 ? EnumChatFormatting.GREEN
                        : (day <= 16 ? EnumChatFormatting.YELLOW : EnumChatFormatting.RED);
                String lobby = crystalState.getLobbyId();
                String lobbyTag = (lobby != null && !lobby.isEmpty()) ? (EnumChatFormatting.GRAY + "[" + lobby + "] ") : "";
                fr.drawStringWithShadow(lobbyTag + EnumChatFormatting.WHITE + "Day " + dayCol + day, cx, cy, 0xFFFFFF);
                cy += 10;
            }

            if (config.checklistHudEnabled) {
                int doneCount = countDoneCrystals();
                String line = EnumChatFormatting.GOLD + "Crystals (" + doneCount + "/5): "
                        + colorCrystal("Jade", crystalState.getJade()) + " "
                        + colorCrystal("Sapp", crystalState.getSapphire()) + " "
                        + colorCrystal("Topz", crystalState.getTopaz()) + " "
                        + colorCrystal("Amet", crystalState.getAmethyst()) + " "
                        + colorCrystal("Ambr", crystalState.getAmber());
                fr.drawStringWithShadow(line, cx, cy, 0xFFFFFF);
                cy += 10;

                if (crystalState.isInPrecursorRemnants()) {
                    List<String> missing = crystalState.getMissingAutomatonNames();
                    if (missing.isEmpty()) {
                        fr.drawStringWithShadow(EnumChatFormatting.GREEN + "Automaton: 6/6 Ready!", cx, cy, 0xFFFFFF);
                    } else {
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < missing.size(); i++) {
                            if (i > 0) sb.append(", ");
                            sb.append(shortPartName(missing.get(i)));
                        }
                        fr.drawStringWithShadow(EnumChatFormatting.AQUA + "Need (" + (6 - missing.size()) + "/6): " + EnumChatFormatting.RED + sb.toString(), cx, cy, 0xFFFFFF);
                    }
                    cy += 10;
                }

                if (crystalState.getCurrentZone().toLowerCase().contains("jungle")
                        && !crystalState.isCrystalDone(crystalState.getAmethyst())) {
                    int keys = crystalState.getJungleKeyCount();
                    EnumChatFormatting kCol = keys > 0 ? EnumChatFormatting.GREEN : EnumChatFormatting.RED;
                    fr.drawStringWithShadow(EnumChatFormatting.DARK_GREEN + "Jungle Keys: " + kCol + keys
                            + (keys == 0 ? (EnumChatFormatting.GRAY + " (Find Odawa)") : ""), cx, cy, 0xFFFFFF);
                    cy += 10;
                }
            }

            routeHudX = cx;
            routeHudY = cy + 2;
        }

        // 2. Live Route Recording / Active Route Status
        if (routeManager != null) {
            if (routeManager.isRecording()) {
                RouteManager.SavedRoute rec = routeManager.getRecordingRoute();
                String state = routeManager.isPaused() ? (EnumChatFormatting.YELLOW + "PAUSED") : (EnumChatFormatting.RED + "REC");
                String scope = (rec.scope == RouteManager.RouteScope.CRYSTAL_HOLLOWS)
                        ? (EnumChatFormatting.LIGHT_PURPLE + "[CH]") : (EnumChatFormatting.GREEN + "[SB]");
                fr.drawStringWithShadow(state + " " + scope + " " + EnumChatFormatting.AQUA + rec.name
                        + EnumChatFormatting.GRAY + " (" + rec.nodes.size() + " pts)", routeHudX, routeHudY, 0xFFFFFF);
                routeHudY += 10;
            }

            if (config.routesRenderEnabled && routeManager.getActiveRoute() != null) {
                RouteManager.SavedRoute active = routeManager.getActiveRoute();
                boolean allow = (active.scope == RouteManager.RouteScope.SKYBLOCK) || inCH;
                if (allow && !active.nodes.isEmpty()) {
                    int idx = routeManager.getActiveNodeIndex();
                    String scope = (active.scope == RouteManager.RouteScope.CRYSTAL_HOLLOWS)
                            ? (EnumChatFormatting.LIGHT_PURPLE + "[CH]") : (EnumChatFormatting.GREEN + "[SB]");
                    String dir = routeManager.isActiveReversed() ? (EnumChatFormatting.YELLOW + " <") : "";
                    fr.drawStringWithShadow(EnumChatFormatting.GOLD + "Route " + scope + " " + EnumChatFormatting.AQUA + active.name
                            + EnumChatFormatting.GRAY + " (" + (idx + 1) + "/" + active.nodes.size() + ")" + dir, routeHudX, routeHudY, 0xFFFFFF);
                }
            }
        }

        // 3. v5.0 Pinned Recipe Live Material Tracker HUD (Auto-counts your inventory!)
        if (config.pinnedRecipeHudEnabled && recipeDb != null) {
            renderPinnedRecipeHud(mc, fr, preview);
        }

        // 4. v5.0 Customized Held-Item Name Overlay above Hotbar
        if (config.customizerEnabled && config.showCustomHotbarName) {
            renderCustomHeldName(mc, fr, event.resolution);
        }

        // 5. Rare Mob / Fairy Grotto Alert Banner
        if (inCH) {
            String alert = utilities.getActiveAlertText();
            if (alert != null && !alert.isEmpty()) {
                ScaledResolution sr = event.resolution;
                float scale = 1.6F;
                GlStateManager.pushMatrix();
                GlStateManager.scale(scale, scale, 1.0F);
                int w = fr.getStringWidth(alert);
                fr.drawStringWithShadow(alert, (sr.getScaledWidth() / (2.0F * scale)) - (w / 2.0F), (sr.getScaledHeight() * 0.22F) / scale, 0xFFFFFF);
                GlStateManager.popMatrix();
            }
        }
    }

    private void renderPinnedRecipeHud(Minecraft mc, FontRenderer fr, boolean preview) {
        RecipeDatabase.RecipeEntry pinned = (config.pinnedRecipeId != null && !config.pinnedRecipeId.isEmpty())
                ? recipeDb.findById(config.pinnedRecipeId) : null;

        int px = config.pinnedHudX;
        int py = config.pinnedHudY;

        if (pinned == null) {
            if (preview) {
                InventoryOverlay.drawBorderedRect(px - 3, py - 3, px + 148, py + 24, 0xAA16161C, 0xFF383844);
                fr.drawStringWithShadow(EnumChatFormatting.GOLD + "Pinned Recipe HUD", px, py, 0xFFFFFF);
                fr.drawStringWithShadow(EnumChatFormatting.GRAY + "Pin any item in Recipe GUI", px, py + 10, 0xAAAAAA);
            }
            return;
        }

        Map<String, Integer> reqs = recipeDb.getDirectRequirements(pinned, config.pinnedRecipeVariant);
        int linesCount = 1 + Math.min(reqs.size(), 6);
        int maxW = fr.getStringWidth("Pinned: " + pinned.displayName);

        String[] lines = new String[Math.min(reqs.size(), 6)];
        int idx = 0;
        for (Map.Entry<String, Integer> e : reqs.entrySet()) {
            if (idx >= lines.length) break;
            String matName = e.getKey();
            int needed = e.getValue();
            int have = countInventoryItemByName(mc, matName);
            boolean done = have >= needed;
            EnumChatFormatting numCol = done ? EnumChatFormatting.GREEN : (have > 0 ? EnumChatFormatting.YELLOW : EnumChatFormatting.RED);
            String row = (done ? EnumChatFormatting.GREEN + "[v] " : EnumChatFormatting.GRAY + "- ")
                    + EnumChatFormatting.WHITE + matName + ": " + numCol + have + "/" + needed;
            lines[idx] = row;
            int rw = fr.getStringWidth(row);
            if (rw > maxW) maxW = rw;
            idx++;
        }

        int boxW = Math.min(210, maxW + 10);
        int boxH = linesCount * 10 + 7;
        InventoryOverlay.drawBorderedRect(px - 4, py - 3, px + boxW, py + boxH, 0xB814141A, 0xFF383846);
        fr.drawStringWithShadow(EnumChatFormatting.GOLD + "Pin: " + pinned.displayName, px, py, 0xFFFFFF);

        for (int i = 0; i < idx; i++) {
            fr.drawStringWithShadow(lines[i], px, py + 11 + i * 10, 0xFFFFFF);
        }
    }

    private int countInventoryItemByName(Minecraft mc, String targetName) {
        if (mc.thePlayer == null || targetName == null || targetName.isEmpty()) return 0;
        String cleanTarget = CrystalState.stripClean(targetName);
        int total = 0;
        ItemStack[] inv = mc.thePlayer.inventory.mainInventory;
        for (int i = 0; i < inv.length; i++) {
            ItemStack st = inv[i];
            if (st == null) continue;
            String clean = CrystalState.stripClean(st.getDisplayName());
            if (clean.equals(cleanTarget) || clean.endsWith(" " + cleanTarget)) {
                total += st.stackSize;
            }
        }
        return total;
    }

    private void renderCustomHeldName(Minecraft mc, FontRenderer fr, ScaledResolution sr) {
        int curSlot = mc.thePlayer.inventory.currentItem;
        ItemStack held = mc.thePlayer.getHeldItem();
        if (curSlot != lastHeldSlot) {
            lastHeldSlot = curSlot;
            lastHeldCustomName = "";
            if (held != null) {
                String key = ItemCustomizer.getItemKey(held);
                if (key != null) {
                    McQueenConfig.CustomItemData data = config.customItems.get(key);
                    if (data != null && data.customName != null && !data.customName.trim().isEmpty()) {
                        lastHeldCustomName = ItemCustomizer.translateColors(data.customName);
                        heldNameExpireMs = System.currentTimeMillis() + 2600L;
                    }
                }
            }
        }
        if (!lastHeldCustomName.isEmpty() && System.currentTimeMillis() < heldNameExpireMs) {
            int w = fr.getStringWidth(lastHeldCustomName);
            int x = (sr.getScaledWidth() - w) / 2;
            int y = sr.getScaledHeight() - 56;
            InventoryOverlay.drawBorderedRect(x - 4, y - 2, x + w + 4, y + 10, 0xBB14141A, 0xFF3E3E4C);
            fr.drawStringWithShadow(lastHeldCustomName, x, y, 0xFFFFFF);
        }
    }

    private int countDoneCrystals() {
        int c = 0;
        if (crystalState.isCrystalDone(crystalState.getJade())) c++;
        if (crystalState.isCrystalDone(crystalState.getSapphire())) c++;
        if (crystalState.isCrystalDone(crystalState.getTopaz())) c++;
        if (crystalState.isCrystalDone(crystalState.getAmethyst())) c++;
        if (crystalState.isCrystalDone(crystalState.getAmber())) c++;
        return c;
    }

    private static String colorCrystal(String shortName, CrystalState.CrystalStatus status) {
        if (status == CrystalState.CrystalStatus.PLACED) return EnumChatFormatting.GREEN + shortName;
        if (status == CrystalState.CrystalStatus.NOT_PLACED) return EnumChatFormatting.YELLOW + shortName;
        if (status == CrystalState.CrystalStatus.NOT_FOUND) return EnumChatFormatting.RED + shortName;
        return EnumChatFormatting.GRAY + shortName;
    }

    private static String shortPartName(String full) {
        if (full.contains("Switch")) return "Switch";
        if (full.contains("Transmitter")) return "Transmitter";
        if (full.contains("FTX")) return "FTX";
        if (full.contains("Reflector")) return "Reflector";
        if (full.contains("Motor")) return "Motor";
        if (full.contains("Heart")) return "Heart";
        return full;
    }
}
