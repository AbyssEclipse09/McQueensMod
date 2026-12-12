package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.EnumChatFormatting;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CrystalState {

    public enum CrystalStatus {
        NOT_FOUND,
        NOT_PLACED,
        PLACED,
        UNKNOWN
    }

    public static final String[] AUTOMATON_NAMES = {
            "Control Switch",
            "Electron Transmitter",
            "FTX 3070",
            "Robotron Reflector",
            "Superlite Motor",
            "Synthetic Heart"
    };

    private static final Pattern LOBBY_PATTERN = Pattern.compile("\\b(ch-?[0-9a-z]+|mini[0-9a-z]+|mega[0-9a-z]+)\\b");

    private boolean inCrystalHollows = false;
    private String currentZone = "";
    private String lobbyId = "";
    private int lobbyDay = 0;

    private CrystalStatus jade = CrystalStatus.UNKNOWN;
    private CrystalStatus sapphire = CrystalStatus.UNKNOWN;
    private CrystalStatus topaz = CrystalStatus.UNKNOWN;
    private CrystalStatus amethyst = CrystalStatus.UNKNOWN;
    private CrystalStatus amber = CrystalStatus.UNKNOWN;

    private int jungleKeyCount = 0;
    private boolean hasKingsScentTab = false;
    private long kingsScentChatUntilMs = 0L;

    private final boolean[] automatonParts = new boolean[6];

    public void onWorldReset() {
        inCrystalHollows = false;
        currentZone = "";
        lobbyId = "";
        lobbyDay = 0;
    }

    public void onChatMessage(String cleanLower) {
        long now = System.currentTimeMillis();
        // Detect King's Scent activation from King Yolkar
        if (cleanLower.contains("king's scent")
                || cleanLower.contains("smell like a king")
                || cleanLower.contains("smells like a king")
                || (cleanLower.contains("king yolkar") && cleanLower.contains("scent"))) {
            kingsScentChatUntilMs = now + 20L * 60L * 1000L;
        }
        // Instant backup updates when picking up or placing crystals
        if (cleanLower.contains("you found the jade crystal")) jade = CrystalStatus.NOT_PLACED;
        else if (cleanLower.contains("you found the sapphire crystal")) sapphire = CrystalStatus.NOT_PLACED;
        else if (cleanLower.contains("you found the topaz crystal")) topaz = CrystalStatus.NOT_PLACED;
        else if (cleanLower.contains("you found the amethyst crystal")) amethyst = CrystalStatus.NOT_PLACED;
        else if (cleanLower.contains("you found the amber crystal")) amber = CrystalStatus.NOT_PLACED;

        if (cleanLower.contains("you placed the jade crystal")) jade = CrystalStatus.PLACED;
        else if (cleanLower.contains("you placed the sapphire crystal")) sapphire = CrystalStatus.PLACED;
        else if (cleanLower.contains("you placed the topaz crystal")) topaz = CrystalStatus.PLACED;
        else if (cleanLower.contains("you placed the amethyst crystal")) amethyst = CrystalStatus.PLACED;
        else if (cleanLower.contains("you placed the amber crystal")) amber = CrystalStatus.PLACED;
    }

    public void update(Minecraft mc) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            inCrystalHollows = false;
            return;
        }

        lobbyDay = (int) (mc.theWorld.getWorldTime() / 24000L);

        List<String> sbLines = getCleanScoreboardLines(mc);
        List<String> tabLines = getCleanTabLines(mc);

        // 1. Detect Crystal Hollows, current zone, and lobby ID
        boolean foundCH = false;
        String zone = "";
        String foundLobby = "";

        for (String line : sbLines) {
            if (foundLobby.isEmpty()) {
                Matcher m = LOBBY_PATTERN.matcher(line);
                if (m.find()) {
                    foundLobby = m.group(1);
                }
            }
            if (isHollowsKeyword(line)) {
                foundCH = true;
                String detected = extractZoneName(line);
                if (!detected.isEmpty()) {
                    zone = detected;
                }
            }
        }

        // 2. Parse Tab List for Crystals, Server ID, Area, and King's Scent
        boolean foundKingsScent = false;
        for (String line : tabLines) {
            if (line.startsWith("area:") && isHollowsKeyword(line)) {
                foundCH = true;
                if (zone.isEmpty()) {
                    zone = extractZoneName(line);
                }
            }
            if (foundLobby.isEmpty() && line.startsWith("server:")) {
                Matcher m = LOBBY_PATTERN.matcher(line);
                if (m.find()) {
                    foundLobby = m.group(1);
                }
            }

            if (line.contains("jade:")) jade = parseCrystalStatus(line);
            else if (line.contains("sapphire:")) sapphire = parseCrystalStatus(line);
            else if (line.contains("topaz:")) topaz = parseCrystalStatus(line);
            else if (line.contains("amethyst:")) amethyst = parseCrystalStatus(line);
            else if (line.contains("amber:")) amber = parseCrystalStatus(line);

            if (line.contains("king's scent") || line.contains("kings scent")) {
                foundKingsScent = true;
            }
        }

        inCrystalHollows = foundCH;
        currentZone = zone;
        if (!foundLobby.isEmpty()) {
            lobbyId = foundLobby;
        }
        hasKingsScentTab = foundKingsScent;

        // 3. Scan Inventory for Jungle Keys and Automaton Parts
        int keys = 0;
        for (int i = 0; i < 6; i++) {
            automatonParts[i] = false;
        }
        ItemStack[] inv = mc.thePlayer.inventory.mainInventory;
        if (inv != null) {
            for (ItemStack stack : inv) {
                if (stack == null || !stack.hasDisplayName()) continue;
                String itemClean = stripClean(stack.getDisplayName());
                if (itemClean.contains("jungle key")) {
                    keys += stack.stackSize;
                }
                for (int i = 0; i < AUTOMATON_NAMES.length; i++) {
                    if (itemClean.contains(AUTOMATON_NAMES[i].toLowerCase())) {
                        automatonParts[i] = true;
                    }
                }
            }
        }
        jungleKeyCount = keys;
    }

    public boolean isInCrystalHollows() {
        return inCrystalHollows;
    }

    public String getCurrentZone() {
        return currentZone;
    }

    public String getLobbyId() {
        return lobbyId;
    }

    public int getLobbyDay() {
        return lobbyDay;
    }

    public int getJungleKeyCount() {
        return jungleKeyCount;
    }

    public boolean hasJungleKey() {
        return jungleKeyCount > 0;
    }

    public boolean hasKingsScent() {
        return hasKingsScentTab || System.currentTimeMillis() < kingsScentChatUntilMs;
    }

    public CrystalStatus getJade() {
        return jade;
    }

    public CrystalStatus getSapphire() {
        return sapphire;
    }

    public CrystalStatus getTopaz() {
        return topaz;
    }

    public CrystalStatus getAmethyst() {
        return amethyst;
    }

    public CrystalStatus getAmber() {
        return amber;
    }

    public boolean isCrystalDone(CrystalStatus status) {
        return status == CrystalStatus.NOT_PLACED || status == CrystalStatus.PLACED;
    }

    public boolean isAllFiveDone() {
        return isCrystalDone(jade)
                && isCrystalDone(sapphire)
                && isCrystalDone(topaz)
                && isCrystalDone(amethyst)
                && isCrystalDone(amber);
    }

    public boolean isInMagmaFields(EntityPlayer player) {
        String z = currentZone.toLowerCase();
        if (z.contains("magma fields") || z.contains("khazad")) {
            return true;
        }
        if (z.contains("mithril deposits")
                || z.contains("mines of divan")
                || z.contains("precursor")
                || z.contains("goblin")
                || z.contains("jungle")
                || z.contains("crystal nucleus")) {
            return false;
        }
        return player != null && player.posY < 64.0;
    }

    public boolean isInPrecursorRemnants() {
        String z = currentZone.toLowerCase();
        return z.contains("precursor");
    }

    public boolean isInMinesOfDivan() {
        return currentZone.toLowerCase().contains("mines of divan");
    }

    public String getDetectedStructureName() {
        String z = currentZone.toLowerCase();
        if (z.contains("mines of divan")) return "Mines of Divan";
        if (z.contains("khazad")) return "Khazad-dum (Bal)";
        if (z.contains("jungle temple")) return "Jungle Temple";
        if (z.contains("goblin queen") || z.contains("queen's den")) return "Goblin Queen's Den";
        if (z.contains("precursor city")) return "Lost Precursor City";
        if (z.contains("fairy grotto")) return "Fairy Grotto";
        if (z.contains("dragon") && z.contains("lair")) return "Dragon's Lair";
        if (z.contains("crystal nucleus")) return "Crystal Nucleus";
        return null;
    }

    public boolean[] getAutomatonParts() {
        return automatonParts;
    }

    public int getMissingAutomatonCount() {
        int missing = 0;
        for (boolean has : automatonParts) {
            if (!has) missing++;
        }
        return missing;
    }

    public List<String> getMissingAutomatonNames() {
        List<String> list = new ArrayList<String>();
        for (int i = 0; i < AUTOMATON_NAMES.length; i++) {
            if (!automatonParts[i]) {
                list.add(AUTOMATON_NAMES[i]);
            }
        }
        return list;
    }

    private static CrystalStatus parseCrystalStatus(String line) {
        if (line.contains("not found")) return CrystalStatus.NOT_FOUND;
        if (line.contains("not placed")) return CrystalStatus.NOT_PLACED;
        if (line.contains("placed") || line.contains("found")) return CrystalStatus.PLACED;
        return CrystalStatus.UNKNOWN;
    }

    private static boolean isHollowsKeyword(String clean) {
        return clean.contains("crystal hollows")
                || clean.contains("crystal nucleus")
                || clean.contains("mithril deposits")
                || clean.contains("mines of divan")
                || clean.contains("precursor remnants")
                || clean.contains("precursor city")
                || clean.contains("goblin holdout")
                || clean.contains("goblin queen")
                || clean.contains("jungle")
                || clean.contains("magma fields")
                || clean.contains("khazad")
                || clean.contains("fairy grotto")
                || (clean.contains("dragon") && clean.contains("lair"));
    }

    private static String extractZoneName(String clean) {
        if (clean.contains("mines of divan")) return "Mines of Divan";
        if (clean.contains("khazad")) return "Khazad-dum (Bal)";
        if (clean.contains("jungle temple")) return "Jungle Temple";
        if (clean.contains("goblin queen") || clean.contains("queen's den")) return "Goblin Queen's Den";
        if (clean.contains("precursor city")) return "Lost Precursor City";
        if (clean.contains("fairy grotto")) return "Fairy Grotto";
        if (clean.contains("dragon") && clean.contains("lair")) return "Dragon's Lair";
        if (clean.contains("crystal nucleus")) return "Crystal Nucleus";
        if (clean.contains("magma fields")) return "Magma Fields";
        if (clean.contains("mithril deposits")) return "Mithril Deposits";
        if (clean.contains("precursor remnants")) return "Precursor Remnants";
        if (clean.contains("goblin holdout")) return "Goblin Holdout";
        if (clean.contains("jungle")) return "Jungle";
        return "";
    }

    private static List<String> getCleanScoreboardLines(Minecraft mc) {
        List<String> lines = new ArrayList<String>();
        Scoreboard scoreboard = mc.theWorld.getScoreboard();
        if (scoreboard == null) return lines;
        ScoreObjective objective = scoreboard.getObjectiveInDisplaySlot(1);
        if (objective == null) return lines;
        Collection<Score> scores = scoreboard.getSortedScores(objective);
        if (scores == null) return lines;

        for (Score score : scores) {
            if (score == null || score.getPlayerName() == null) continue;
            ScorePlayerTeam team = scoreboard.getPlayersTeam(score.getPlayerName());
            String raw = ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
            if (raw != null) {
                lines.add(stripClean(raw));
            }
        }
        return lines;
    }

    private static List<String> getCleanTabLines(Minecraft mc) {
        List<String> lines = new ArrayList<String>();
        if (mc.getNetHandler() == null) return lines;
        Collection<NetworkPlayerInfo> infos = mc.getNetHandler().getPlayerInfoMap();
        if (infos == null) return lines;

        for (NetworkPlayerInfo info : infos) {
            if (info == null) continue;
            String raw = null;
            if (info.getDisplayName() != null) {
                raw = info.getDisplayName().getUnformattedText();
            } else if (info.getGameProfile() != null && info.getGameProfile().getName() != null) {
                raw = ScorePlayerTeam.formatPlayerName(info.getPlayerTeam(), info.getGameProfile().getName());
            }
            if (raw != null && !raw.isEmpty()) {
                lines.add(stripClean(raw));
            }
        }
        return lines;
    }

    public static String stripClean(String raw) {
        if (raw == null) return "";
        return EnumChatFormatting.getTextWithoutFormattingCodes(raw)
                .replaceAll("[^\\x20-\\x7E]", "")
                .trim()
                .toLowerCase();
    }
          }
