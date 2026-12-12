package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.List;
import java.util.Locale;

public class HudRenderer {

    private final McQueenConfig config;
    private final CrystalState crystalState;
    private final CompassTracker tracker;
    private final HollowsUtilities utilities;

    public HudRenderer(McQueenConfig config, CrystalState crystalState, CompassTracker tracker, HollowsUtilities utilities) {
        this.config = config;
        this.crystalState = crystalState;
        this.tracker = tracker;
        this.utilities = utilities;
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

        // Hide HUDs outside Crystal Hollows unless user is inside /mq menu previewing positions
        if (!inCH && !preview) return;

        // 1. Wishing Compass 20s Timer HUD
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

        // 2. Mini Nucleus Checklist + Lobby Day + Automaton Parts HUD
        if (config.checklistHudEnabled || config.lobbyDayEnabled) {
            int cx = config.checklistX;
            int cy = config.checklistY;

            if (config.lobbyDayEnabled) {
                int day = crystalState.getLobbyDay();
                EnumChatFormatting dayCol = day < 10 ? EnumChatFormatting.GREEN
                        : (day <= 16 ? EnumChatFormatting.YELLOW : EnumChatFormatting.RED);
                String lobby = crystalState.getLobbyId();
                String lobbyTag = (lobby != null && !lobby.isEmpty())
                        ? (EnumChatFormatting.GRAY + "[" + lobby + "] ")
                        : "";
                fr.drawStringWithShadow(
                        lobbyTag + EnumChatFormatting.WHITE + "Day " + dayCol + day,
                        cx, cy, 0xFFFFFF
                );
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

                // Show missing Automaton Parts inside Precursor Remnants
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
                        fr.drawStringWithShadow(
                                EnumChatFormatting.AQUA + "Need (" + (6 - missing.size()) + "/6): "
                                        + EnumChatFormatting.RED + sb.toString(),
                                cx, cy, 0xFFFFFF
                        );
                    }
                    cy += 10;
                }

                // Show Jungle Key count inside Jungle when Amethyst is still Not Found
                if (crystalState.getCurrentZone().toLowerCase().contains("jungle")
                        && !crystalState.isCrystalDone(crystalState.getAmethyst())) {
                    int keys = crystalState.getJungleKeyCount();
                    EnumChatFormatting kCol = keys > 0 ? EnumChatFormatting.GREEN : EnumChatFormatting.RED;
                    fr.drawStringWithShadow(
                            EnumChatFormatting.DARK_GREEN + "Jungle Keys: " + kCol + keys
                                    + (keys == 0 ? (EnumChatFormatting.GRAY + " (Find Odawa)") : ""),
                            cx, cy, 0xFFFFFF
                    );
                }
            }
        }

        // 3. Rare Mob / Fairy Grotto Alert Banner
        String alert = utilities.getActiveAlertText();
        if (alert != null && !alert.isEmpty()) {
            ScaledResolution sr = new ScaledResolution(mc);
            float scale = 1.6F;
            GlStateManager.pushMatrix();
            GlStateManager.scale(scale, scale, 1.0F);
            int w = fr.getStringWidth(alert);
            float drawX = (sr.getScaledWidth() / (2.0F * scale)) - (w / 2.0F);
            float drawY = (sr.getScaledHeight() * 0.22F) / scale;
            fr.drawStringWithShadow(alert, drawX, drawY, 0xFFFFFF);
            GlStateManager.popMatrix();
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
        if (status == CrystalState.CrystalStatus.PLACED) {
            return EnumChatFormatting.GREEN + shortName;
        }
        if (status == CrystalState.CrystalStatus.NOT_PLACED) {
            return EnumChatFormatting.YELLOW + shortName;
        }
        if (status == CrystalState.CrystalStatus.NOT_FOUND) {
            return EnumChatFormatting.RED + shortName;
        }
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
