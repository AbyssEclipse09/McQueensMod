package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class CompassTracker {

    public static class Waypoint {
        public final String name;
        public final double x;
        public final double y;
        public final double z;
        public final boolean manual;

        public Waypoint(String name, double x, double y, double z, boolean manual) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.manual = manual;
        }
    }

    private static class Ray2D {
        final double ox, oz, dx, dz;

        Ray2D(double ox, double oz, double dx, double dz) {
            this.ox = ox;
            this.oz = oz;
            this.dx = dx;
            this.dz = dz;
        }
    }

    private static final long COOLDOWN_MS = 20000L;
    private static final Waypoint NUCLEUS_WAYPOINT = new Waypoint("Crystal Nucleus", 512, 106, 512, true);

    private final McQueenConfig config;
    private final List<Waypoint> waypoints = new ArrayList<Waypoint>();

    private long lastCompassClickMs = 0L;
    private long cooldownEndMs = 0L;
    private long listenUntilMs = 0L;

    private BlockPos lastWorldSpawn = null;
    private int lastHandledX = Integer.MIN_VALUE;
    private int lastHandledY = Integer.MIN_VALUE;
    private int lastHandledZ = Integer.MIN_VALUE;
    private long lastHandledMs = 0L;

    private Ray2D firstRay = null;
    private int tickCounter = 0;

    public CompassTracker(McQueenConfig config) {
        this.config = config;
    }

    public List<Waypoint> getActiveWaypoints() {
        List<Waypoint> result = new ArrayList<Waypoint>(waypoints);
        if (config.nucleusEnabled) {
            boolean alreadyHasNucleus = false;
            for (Waypoint wp : result) {
                if ("Crystal Nucleus".equalsIgnoreCase(wp.name)) {
                    alreadyHasNucleus = true;
                    break;
                }
            }
            if (!alreadyHasNucleus) {
                result.add(NUCLEUS_WAYPOINT);
            }
        }
        return result;
    }

    public double getCooldownSecondsLeft() {
        long rem = cooldownEndMs - System.currentTimeMillis();
        return rem > 0L ? (rem / 1000.0) : 0.0;
    }

    public void onWorldUnload() {
        waypoints.clear();
        firstRay = null;
        lastWorldSpawn = null;
        listenUntilMs = 0L;
    }

    public void clearAll(boolean notify) {
        waypoints.clear();
        firstRay = null;
        if (notify) {
            sendChat(EnumChatFormatting.YELLOW + "Cleared all saved lobby beacons.");
        }
    }

    public void addManualWaypoint(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        int x = (int) Math.floor(mc.thePlayer.posX);
        int y = (int) Math.floor(mc.thePlayer.posY);
        int z = (int) Math.floor(mc.thePlayer.posZ);
        saveOrUpdateWaypoint(new Waypoint(name, x, y, z, true));
        sendChat(EnumChatFormatting.GREEN + "Added beacon " + EnumChatFormatting.AQUA + name
                + EnumChatFormatting.GREEN + " at " + EnumChatFormatting.YELLOW + x + ", " + y + ", " + z);
    }

    public void spawnTestBeacon() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        Vec3 look = mc.thePlayer.getLookVec();
        int x = (int) Math.floor(mc.thePlayer.posX + look.xCoord * 15.0);
        int y = (int) Math.floor(mc.thePlayer.posY + 1.0);
        int z = (int) Math.floor(mc.thePlayer.posZ + look.zCoord * 15.0);
        saveOrUpdateWaypoint(new Waypoint("Test Structure", x, y, z, true));
        sendChat(EnumChatFormatting.GREEN + "Test beacon placed at "
                + EnumChatFormatting.YELLOW + x + ", " + y + ", " + z
                + EnumChatFormatting.GRAY + " (/mq c to clear)");
    }

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent event) {
        if (event.type == 2 || event.message == null) return;
        String clean = EnumChatFormatting.getTextWithoutFormattingCodes(
                event.message.getUnformattedText()
        ).toLowerCase();

        if (clean.contains("the compass is pointing to the closest structure")) {
            long now = System.currentTimeMillis();
            cooldownEndMs = now + COOLDOWN_MS;
            listenUntilMs = now + 4500L;

            if (config.debugMode) {
                sendChat(EnumChatFormatting.GRAY + "[Debug] Server confirmed compass use - 20s timer started.");
            }
        }
    }

    @SubscribeEvent
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.world == null || !event.world.isRemote) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || event.entityPlayer != mc.thePlayer) return;

        if (event.action != PlayerInteractEvent.Action.RIGHT_CLICK_AIR
                && event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        if (isHoldingWishingCompass(mc.thePlayer)) {
            long now = System.currentTimeMillis();
            if (now - lastCompassClickMs < 500L) return;
            lastCompassClickMs = now;
            listenUntilMs = now + 4500L;

            if (config.debugMode) {
                sendChat(EnumChatFormatting.GRAY + "[Debug] Wishing Compass clicked - waiting for server confirmation...");
            }
        }
    }

    public void onClientTick(Minecraft mc) {
        if (mc.theWorld == null || mc.thePlayer == null) return;

        BlockPos currentSpawn = mc.theWorld.getSpawnPoint();
        if (currentSpawn != null) {
            if (lastWorldSpawn != null && !currentSpawn.equals(lastWorldSpawn)) {
                onSpawnPacket(currentSpawn.getX(), currentSpawn.getY(), currentSpawn.getZ(), "WorldSpawn");
            }
            lastWorldSpawn = currentSpawn;
        }

        tickCounter++;
        if (tickCounter >= 10) {
            tickCounter = 0;
            checkArrivalRename(mc, mc.thePlayer);
        }
    }

    public void onSpawnPacket(int x, int y, int z, String source) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;

        long now = System.currentTimeMillis();

        if (x == lastHandledX && y == lastHandledY && z == lastHandledZ && (now - lastHandledMs) < 1500L) {
            return;
        }

        if (config.debugMode) {
            sendChat(EnumChatFormatting.GRAY + "[Debug:" + source + "] Compass Target -> "
                    + EnumChatFormatting.AQUA + "X:" + x + " Y:" + y + " Z:" + z);
        }

        boolean recentlyClicked = now <= listenUntilMs;
        boolean holdingCompass = isHoldingWishingCompass(mc.thePlayer);

        if (!recentlyClicked && !holdingCompass) {
            return;
        }

        lastHandledX = x;
        lastHandledY = y;
        lastHandledZ = z;
        lastHandledMs = now;
        listenUntilMs = 0L;

        if (config.twoClickMode) {
            handleTwoClickTriangulation(mc, mc.thePlayer, x, y, z);
        } else {
            handleDirectTarget(mc, mc.thePlayer, x, y, z);
        }
    }

    private void handleDirectTarget(Minecraft mc, EntityPlayer player, int x, int y, int z) {
        boolean hasRealY = (y >= 31 && y <= 190);
        int safeY = hasRealY ? y : clampInt((int) Math.floor(player.posY), 64, 150);
        String name = guessStructureName(mc, player, x, y, z, hasRealY);

        saveOrUpdateWaypoint(new Waypoint(name, x, safeY, z, false));

        int dist = (int) Math.round(distance3D(player.posX, player.posY, player.posZ, x, safeY, z));
        sendChat(EnumChatFormatting.GREEN + "Found " + EnumChatFormatting.AQUA + name
                + EnumChatFormatting.GREEN + " at "
                + EnumChatFormatting.YELLOW + "X: " + x + ", Y: " + safeY + ", Z: " + z
                + EnumChatFormatting.GRAY + " (" + dist + "m)");

        if (x < 150 || x > 900 || z < 150 || z > 900) {
            sendChat(EnumChatFormatting.GOLD + "Tip: Target looks far outside Crystal Hollows - switch to 2-Click Mode in /mq!");
        }
    }

    private void handleTwoClickTriangulation(Minecraft mc, EntityPlayer player, int targetX, int targetY, int targetZ) {
        double ox = player.posX;
        double oz = player.posZ;
        double vx = (targetX + 0.5) - ox;
        double vz = (targetZ + 0.5) - oz;
        double len = Math.sqrt(vx * vx + vz * vz);

        if (len < 1.0) {
            sendChat(EnumChatFormatting.YELLOW + "You are already right on top of the compass target!");
            return;
        }

        Ray2D newRay = new Ray2D(ox, oz, vx / len, vz / len);

        if (firstRay == null) {
            firstRay = newRay;
            sendChat(EnumChatFormatting.GREEN + "Point 1/2 saved! "
                    + EnumChatFormatting.WHITE + "Walk 20+ blocks sideways and use Wishing Compass again after cooldown.");
            return;
        }

        double rx = newRay.ox - firstRay.ox;
        double rz = newRay.oz - firstRay.oz;
        double det = newRay.dx * firstRay.dz - firstRay.dx * newRay.dz;

        if (Math.abs(det) < 0.03) {
            sendChat(EnumChatFormatting.RED + "Too straight! Walk further sideways (20+ blocks) and try again.");
            return;
        }

        double t = (newRay.dx * rz - rx * newRay.dz) / det;
        double s = (firstRay.dx * rz - rx * firstRay.dz) / det;

        if (t < 0.0 || s < 0.0 || t > 1000.0 || s > 1000.0) {
            firstRay = newRay;
            sendChat(EnumChatFormatting.YELLOW + "Compass pointed to a different spot - saved as new Point 1/2.");
            return;
        }

        int ix = (int) Math.round(firstRay.ox + t * firstRay.dx);
        int iz = (int) Math.round(firstRay.oz + t * firstRay.dz);
        boolean hasRealY = (targetY >= 31 && targetY <= 190);
        int iy = hasRealY ? targetY : clampInt((int) Math.floor(player.posY), 64, 150);

        String name = guessStructureName(mc, player, ix, targetY, iz, hasRealY);
        saveOrUpdateWaypoint(new Waypoint(name, ix, iy, iz, false));
        firstRay = null;

        int dist = (int) Math.round(distance3D(player.posX, player.posY, player.posZ, ix, iy, iz));
        sendChat(EnumChatFormatting.GREEN + "Triangulated " + EnumChatFormatting.AQUA + name
                + EnumChatFormatting.GREEN + " at "
                + EnumChatFormatting.YELLOW + "X: " + ix + ", Y: " + iy + ", Z: " + iz
                + EnumChatFormatting.GRAY + " (" + dist + "m)");
    }

    private void checkArrivalRename(Minecraft mc, EntityPlayer player) {
        if (waypoints.isEmpty()) return;

        String detected = getScoreboardStructureName(mc);
        if (detected == null) return;

        for (int i = 0; i < waypoints.size(); i++) {
            Waypoint wp = waypoints.get(i);
            if (wp.manual || wp.name.equalsIgnoreCase(detected)) continue;

            double distXZ = Math.hypot(player.posX - wp.x, player.posZ - wp.z);
            double dist3D = distance3D(player.posX, player.posY, player.posZ, wp.x, wp.y, wp.z);

            boolean isGenericLabel = wp.name.equals("Divan / Bal")
                    || wp.name.equals("Jungle Structure")
                    || wp.name.equals("Goblin Structure");

            // Rename generic labels within 75 blocks horizontally, or any compass label within 55 blocks 3D
            if ((isGenericLabel && distXZ <= 75.0) || dist3D <= 55.0) {
                String oldName = wp.name;
                waypoints.set(i, new Waypoint(detected, wp.x, wp.y, wp.z, false));
                sendChat(EnumChatFormatting.YELLOW + "Updated beacon: "
                        + EnumChatFormatting.GRAY + oldName
                        + EnumChatFormatting.WHITE + " -> "
                        + EnumChatFormatting.AQUA + detected);
                return;
            }
        }
    }

    private void saveOrUpdateWaypoint(Waypoint wp) {
        for (int i = 0; i < waypoints.size(); i++) {
            if (waypoints.get(i).name.equalsIgnoreCase(wp.name)) {
                waypoints.set(i, wp);
                return;
            }
        }
        waypoints.add(wp);
    }

    private String guessStructureName(Minecraft mc, EntityPlayer player, int x, int y, int z, boolean hasRealY) {
        if (x >= 462 && x <= 564 && z >= 462 && z <= 564 && (!hasRealY || y >= 64)) {
            return "Crystal Nucleus";
        }
        if (isPlayerInMagmaFields(mc, player)) {
            return "Khazad-dum (Bal)";
        }
        if (hasRealY && y < 64) {
            if (x >= 512 && z < 512) {
                return "Divan / Bal";
            }
            return "Khazad-dum (Bal)";
        }
        if (x < 512 && z < 512) {
            return "Jungle Structure";
        }
        if (x >= 512 && z < 512) {
            return "Mines of Divan";
        }
        if (x < 512 && z >= 512) {
            return "Goblin Structure";
        }
        return "Lost Precursor City";
    }

    private List<String> getCleanScoreboardLines(Minecraft mc) {
        List<String> lines = new ArrayList<String>();
        if (mc == null || mc.theWorld == null) return lines;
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
            if (raw == null) continue;
            String clean = EnumChatFormatting.getTextWithoutFormattingCodes(raw)
                    .replaceAll("[^\\x20-\\x7E]", "")
                    .toLowerCase();
            lines.add(clean);
        }
        return lines;
    }

    private String getScoreboardStructureName(Minecraft mc) {
        for (String clean : getCleanScoreboardLines(mc)) {
            if (clean.contains("mines of divan")) return "Mines of Divan";
            if (clean.contains("khazad")) return "Khazad-dum (Bal)";
            if (clean.contains("jungle temple")) return "Jungle Temple";
            if (clean.contains("goblin queen") || clean.contains("queen's den")) return "Goblin Queen's Den";
            if (clean.contains("precursor city")) return "Lost Precursor City";
            if (clean.contains("fairy grotto")) return "Fairy Grotto";
            if (clean.contains("dragon") && clean.contains("lair")) return "Dragon's Lair";
            if (clean.contains("crystal nucleus")) return "Crystal Nucleus";
        }
        return null;
    }

    private boolean isPlayerInMagmaFields(Minecraft mc, EntityPlayer player) {
        for (String clean : getCleanScoreboardLines(mc)) {
            if (clean.contains("magma fields") || clean.contains("khazad")) {
                return true;
            }
            if (clean.contains("mithril deposits")
                    || clean.contains("mines of divan")
                    || clean.contains("precursor remnants")
                    || clean.contains("precursor city")
                    || clean.contains("goblin holdout")
                    || clean.contains("goblin queen")
                    || clean.contains("jungle")) {
                return false;
            }
        }
        return player.posY < 64.0;
    }

    private boolean isHoldingWishingCompass(EntityPlayer player) {
        ItemStack held = player.getHeldItem();
        if (held == null) return false;
        if (held.hasDisplayName()) {
            String clean = EnumChatFormatting.getTextWithoutFormattingCodes(held.getDisplayName()).toLowerCase();
            if (clean.contains("wishing")) return true;
        }
        return held.getItem() == Items.compass && held.hasDisplayName();
    }

    private static double distance3D(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = ax - bx;
        double dy = ay - by;
        double dz = az - bz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    public static void sendChat(String msg) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage(new ChatComponentText(
                    EnumChatFormatting.GOLD + "[" + EnumChatFormatting.AQUA + "McQueen" + EnumChatFormatting.GOLD + "] "
                            + EnumChatFormatting.RESET + msg
            ));
        }
    }
}
