package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockPos;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CompassTracker {

    public static class Waypoint {
        public String name;
        public double x;
        public double y;
        public double z;
        public boolean manual;
        public boolean hidden;
        public String sourceTag;

        public Waypoint(String name, double x, double y, double z, boolean manual, String sourceTag) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.manual = manual;
            this.hidden = false;
            this.sourceTag = sourceTag == null ? "compass" : sourceTag;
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
    private static final Waypoint NUCLEUS_WAYPOINT = new Waypoint("Crystal Nucleus", 512, 106, 512, true, "nucleus");
    private static final Pattern CHAT_COORD_PATTERN = Pattern.compile(
            "(?:^|\\s)(?:x\\s*[:=]?\\s*)?(\\d{3})\\s*[,/\\s]+\\s*(?:y\\s*[:=]?\\s*)?(\\d{2,3})\\s*[,/\\s]+\\s*(?:z\\s*[:=]?\\s*)?(\\d{3})(?:\\s|$|[,.)!])"
    );

    private final McQueenConfig config;
    private final CrystalState crystalState;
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
    private String lastLobbyId = "";
    private int currentRouteIndex = 0;

    public CompassTracker(McQueenConfig config, CrystalState crystalState) {
        this.config = config;
        this.crystalState = crystalState;
    }

    public List<Waypoint> getActiveWaypoints() {
        boolean inCH = crystalState.isInCrystalHollows();
        List<Waypoint> result = new ArrayList<Waypoint>();

        for (Waypoint wp : waypoints) {
            if (wp.hidden) continue;
            if (!inCH && !wp.manual) continue;
            if (inCH && config.autoHideFinished && !wp.manual && isWaypointCrystalDone(wp.name)) {
                continue;
            }
            result.add(wp);
        }

        if (inCH && config.nucleusEnabled) {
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

    public List<Waypoint> getAllSavedWaypoints() {
        return waypoints;
    }

    public void toggleWaypointHidden(int index) {
        if (index >= 0 && index < waypoints.size()) {
            waypoints.get(index).hidden = !waypoints.get(index).hidden;
        }
    }

    public void removeWaypoint(int index) {
        if (index >= 0 && index < waypoints.size()) {
            Waypoint removed = waypoints.remove(index);
            sendChat(EnumChatFormatting.YELLOW + "Removed beacon: " + EnumChatFormatting.AQUA + removed.name);
        }
    }

    public void renameWaypoint(int index, String newName) {
        if (index >= 0 && index < waypoints.size() && newName != null && !newName.trim().isEmpty()) {
            waypoints.get(index).name = newName.trim();
        }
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
        lastLobbyId = "";
        crystalState.onWorldReset();
    }

    public void clearAll(boolean notify) {
        waypoints.clear();
        firstRay = null;
        if (config.nucleusEnabled) {
            config.nucleusEnabled = false;
            config.save();
        }
        if (notify) {
            sendChat(EnumChatFormatting.YELLOW + "Cleared all beacons (including Nucleus).");
        }
    }

    public void addManualWaypoint(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        int x = (int) Math.floor(mc.thePlayer.posX);
        int y = (int) Math.floor(mc.thePlayer.posY);
        int z = (int) Math.floor(mc.thePlayer.posZ);
        saveOrMergeWaypoint(new Waypoint(name, x, y, z, true, "manual"), 0.0);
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
        saveOrMergeWaypoint(new Waypoint("Test Structure", x, y, z, true, "manual"), 0.0);
        sendChat(EnumChatFormatting.GREEN + "Test beacon placed at "
                + EnumChatFormatting.YELLOW + x + ", " + y + ", " + z
                + EnumChatFormatting.GRAY + " (/mq c to clear)");
    }

    public boolean addOrMergeExternalWaypoint(String name, double x, double y, double z, String sourceTag, double mergeRadius) {
        for (Waypoint wp : waypoints) {
            if (distance3D(wp.x, wp.y, wp.z, x, y, z) <= mergeRadius) {
                if (isGenericName(wp.name) && !isGenericName(name)) {
                    wp.name = name;
                }
                return false;
            }
            if (wp.name.equalsIgnoreCase(name) && distance3D(wp.x, wp.y, wp.z, x, y, z) <= Math.max(mergeRadius, 45.0)) {
                wp.x = x;
                wp.y = y;
                wp.z = z;
                return false;
            }
        }
        waypoints.add(new Waypoint(name, x, y, z, false, sourceTag));
        return true;
    }

    public void confirmNearbyStructure(String confirmedName, double px, double py, double pz, double maxDist) {
        for (Waypoint wp : waypoints) {
            if (wp.manual || wp.name.equalsIgnoreCase(confirmedName)) continue;
            if (distance3D(px, py, pz, wp.x, wp.y, wp.z) <= maxDist) {
                if (isGenericName(wp.name) || wp.sourceTag.equals("compass")) {
                    String oldName = wp.name;
                    wp.name = confirmedName;
                    sendChat(EnumChatFormatting.YELLOW + "Verified beacon: "
                            + EnumChatFormatting.GRAY + oldName
                            + EnumChatFormatting.WHITE + " -> "
                            + EnumChatFormatting.AQUA + confirmedName);
                    return;
                }
            }
        }
    }

    // --- Quick Share (/mq s) ---

    public void shareToChat(String target) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;

        if (target == null || target.trim().isEmpty() || target.equalsIgnoreCase("here")) {
            int x = (int) Math.floor(mc.thePlayer.posX);
            int y = (int) Math.floor(mc.thePlayer.posY);
            int z = (int) Math.floor(mc.thePlayer.posZ);
            String zone = crystalState.getCurrentZone();
            if (zone == null || zone.isEmpty()) zone = "Location";
            mc.thePlayer.sendChatMessage(zone + " at " + x + " " + y + " " + z);
            return;
        }

        String query = target.trim().toLowerCase();
        for (Waypoint wp : waypoints) {
            if (wp.name.toLowerCase().contains(query)) {
                mc.thePlayer.sendChatMessage(wp.name + " at "
                        + (int) Math.round(wp.x) + " "
                        + (int) Math.round(wp.y) + " "
                        + (int) Math.round(wp.z));
                return;
            }
        }
        sendChat(EnumChatFormatting.RED + "No saved beacon matched '" + target + "'.");
    }

    // --- Gemstone Mining Route (/mq r) ---

    public void addRoutePoint() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        int x = (int) Math.floor(mc.thePlayer.posX);
        int y = (int) Math.floor(mc.thePlayer.posY);
        int z = (int) Math.floor(mc.thePlayer.posZ);
        config.routePoints.add(new McQueenConfig.RoutePoint(x, y, z));
        config.routeEnabled = true;
        config.save();
        sendChat(EnumChatFormatting.GREEN + "Added Route Point #" + config.routePoints.size()
                + EnumChatFormatting.YELLOW + " (" + x + ", " + y + ", " + z + ")");
    }

    public void removeLastRoutePoint() {
        if (config.routePoints.isEmpty()) {
            sendChat(EnumChatFormatting.YELLOW + "Route is already empty.");
            return;
        }
        config.routePoints.remove(config.routePoints.size() - 1);
        if (currentRouteIndex >= config.routePoints.size()) {
            currentRouteIndex = 0;
        }
        config.save();
        sendChat(EnumChatFormatting.YELLOW + "Removed last route point (" + config.routePoints.size() + " left).");
    }

    public void clearRoute() {
        config.routePoints.clear();
        currentRouteIndex = 0;
        config.routeEnabled = false;
        config.save();
        sendChat(EnumChatFormatting.YELLOW + "Cleared saved gemstone route.");
    }

    public void nextRoutePoint() {
        if (config.routePoints.isEmpty()) return;
        currentRouteIndex = (currentRouteIndex + 1) % config.routePoints.size();
    }

    public int getCurrentRouteIndex() {
        if (config.routePoints.isEmpty()) return 0;
        if (currentRouteIndex >= config.routePoints.size()) currentRouteIndex = 0;
        return currentRouteIndex;
    }

    // --- Events ---

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent event) {
        if (event.type == 2 || event.message == null) return;
        String raw = event.message.getUnformattedText();
        if (raw == null) return;
        String clean = CrystalState.stripClean(raw);

        // Ignore our own mod chat messages
        if (clean.startsWith("[mcqueen]")) return;

        crystalState.onChatMessage(clean);

        if (clean.contains("the compass is pointing to the closest structure")) {
            long now = System.currentTimeMillis();
            cooldownEndMs = now + COOLDOWN_MS;
            listenUntilMs = now + 4500L;

            if (config.debugMode) {
                sendChat(EnumChatFormatting.GRAY + "[Debug] Server confirmed compass use - 20s timer started.");
            }
            return;
        }

        if (config.chatCoordsEnabled && crystalState.isInCrystalHollows()) {
            tryParseChatCoords(clean);
        }
    }

    private void tryParseChatCoords(String clean) {
        Matcher m = CHAT_COORD_PATTERN.matcher(clean);
        if (!m.find()) return;
        try {
            int x = Integer.parseInt(m.group(1));
            int y = Integer.parseInt(m.group(2));
            int z = Integer.parseInt(m.group(3));
            if (x < 200 || x > 830 || y < 30 || y > 190 || z < 200 || z > 830) return;

            String label = guessChatCoordLabel(clean);
            boolean added = addOrMergeExternalWaypoint(label, x, y, z, "chat", 18.0);
            if (added) {
                sendChat(EnumChatFormatting.LIGHT_PURPLE + "Chat Beacon: "
                        + EnumChatFormatting.AQUA + label
                        + EnumChatFormatting.GRAY + " (" + x + ", " + y + ", " + z + ")");
            }
        } catch (NumberFormatException ignored) {
        }
    }

    private static String guessChatCoordLabel(String clean) {
        if (clean.contains("grotto") || clean.contains("fairy")) return "Fairy Grotto";
        if (clean.contains("corleone")) return "Boss Corleone";
        if (clean.contains("key guardian") || clean.contains("guardian")) return "Key Guardian";
        if (clean.contains("divan") || clean.contains("mod")) return "Mines of Divan";
        if (clean.contains("bal") || clean.contains("khazad")) return "Khazad-dum (Bal)";
        if (clean.contains("temple")) return "Jungle Temple";
        if (clean.contains("odawa")) return "Odawa";
        if (clean.contains("yolkar") || clean.contains("king")) return "King Yolkar";
        if (clean.contains("queen")) return "Goblin Queen's Den";
        if (clean.contains("city") || clean.contains("precursor")) return "Lost Precursor City";
        if (clean.contains("dragon") || clean.contains("lair")) return "Dragon's Lair";
        if (clean.contains("nucleus")) return "Crystal Nucleus";
        return "Chat Coords";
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
                sendChat(EnumChatFormatting.GRAY + "[Debug] Wishing Compass clicked - waiting for server...");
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

        // Auto-advance gemstone mining route when reaching current vein
        if (config.routeEnabled && crystalState.isInCrystalHollows() && !config.routePoints.isEmpty()) {
            int idx = getCurrentRouteIndex();
            McQueenConfig.RoutePoint rp = config.routePoints.get(idx);
            double dist = distance3D(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ, rp.x + 0.5, rp.y + 0.5, rp.z + 0.5);
            if (dist <= 4.5 && config.routePoints.size() > 1) {
                currentRouteIndex = (idx + 1) % config.routePoints.size();
            }
        }

        tickCounter++;
        if (tickCounter >= 10) {
            tickCounter = 0;
            crystalState.update(mc);

            // Clean lobby reset when hopping between Crystal Hollows servers (e.g. ch-1 -> ch-2)
            String currentLobby = crystalState.getLobbyId();
            if (currentLobby != null && !currentLobby.isEmpty()) {
                if (!lastLobbyId.isEmpty() && !lastLobbyId.equalsIgnoreCase(currentLobby)) {
                    waypoints.clear();
                    firstRay = null;
                    if (config.debugMode) {
                        sendChat(EnumChatFormatting.GRAY + "[Debug] New lobby detected (" + currentLobby + ") - cleared old beacons.");
                    }
                }
                lastLobbyId = currentLobby;
            }

            checkArrivalRename(mc.thePlayer);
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

        // Refresh CrystalState right before naming so Tab & Inventory are 100% up to date
        crystalState.update(mc);

        lastHandledX = x;
        lastHandledY = y;
        lastHandledZ = z;
        lastHandledMs = now;
        listenUntilMs = 0L;

        if (config.twoClickMode) {
            handleTwoClickTriangulation(mc.thePlayer, x, y, z);
        } else {
            handleDirectTarget(mc.thePlayer, x, y, z);
        }
    }

    private void handleDirectTarget(EntityPlayer player, int x, int y, int z) {
        boolean hasRealY = (y >= 31 && y <= 190);
        int safeY = hasRealY ? y : clampInt((int) Math.floor(player.posY), 64, 150);
        String name = guessStructureName(player, x, y, z, hasRealY);

        saveOrMergeWaypoint(new Waypoint(name, x, safeY, z, false, "compass"), 25.0);

        int dist = (int) Math.round(distance3D(player.posX, player.posY, player.posZ, x, safeY, z));
        sendChat(EnumChatFormatting.GREEN + "Found " + EnumChatFormatting.AQUA + name
                + EnumChatFormatting.GREEN + " at "
                + EnumChatFormatting.YELLOW + "X: " + x + ", Y: " + safeY + ", Z: " + z
                + EnumChatFormatting.GRAY + " (" + dist + "m)");

        if (x < 150 || x > 900 || z < 150 || z > 900) {
            sendChat(EnumChatFormatting.GOLD + "Tip: Target looks far outside Crystal Hollows - switch to 2-Click Mode in /mq!");
        }
    }

    private void handleTwoClickTriangulation(EntityPlayer player, int targetX, int targetY, int targetZ) {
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

        String name = guessStructureName(player, ix, targetY, iz, hasRealY);
        saveOrMergeWaypoint(new Waypoint(name, ix, iy, iz, false, "compass"), 25.0);
        firstRay = null;

        int dist = (int) Math.round(distance3D(player.posX, player.posY, player.posZ, ix, iy, iz));
        sendChat(EnumChatFormatting.GREEN + "Triangulated " + EnumChatFormatting.AQUA + name
                + EnumChatFormatting.GREEN + " at "
                + EnumChatFormatting.YELLOW + "X: " + ix + ", Y: " + iy + ", Z: " + iz
                + EnumChatFormatting.GRAY + " (" + dist + "m)");
    }

    private void checkArrivalRename(EntityPlayer player) {
        if (waypoints.isEmpty()) return;

        String detected = crystalState.getDetectedStructureName();
        if (detected == null) return;

        for (int i = 0; i < waypoints.size(); i++) {
            Waypoint wp = waypoints.get(i);
            if (wp.manual || wp.name.equalsIgnoreCase(detected)) continue;

            double distXZ = Math.hypot(player.posX - wp.x, player.posZ - wp.z);
            double dist3D = distance3D(player.posX, player.posY, player.posZ, wp.x, wp.y, wp.z);

            if ((isGenericName(wp.name) && distXZ <= 75.0) || dist3D <= 55.0) {
                String oldName = wp.name;
                wp.name = detected;
                sendChat(EnumChatFormatting.YELLOW + "Updated beacon: "
                        + EnumChatFormatting.GRAY + oldName
                        + EnumChatFormatting.WHITE + " -> "
                        + EnumChatFormatting.AQUA + detected);
                return;
            }
        }
    }

    private void saveOrMergeWaypoint(Waypoint wp, double mergeRadius) {
        // 1. Smart merge if another non-manual beacon is already within mergeRadius
        if (mergeRadius > 0.0 && !wp.manual) {
            for (Waypoint existing : waypoints) {
                if (existing.manual) continue;
                if (distance3D(existing.x, existing.y, existing.z, wp.x, wp.y, wp.z) <= mergeRadius) {
                    existing.x = wp.x;
                    existing.y = wp.y;
                    existing.z = wp.z;
                    existing.hidden = false;
                    if (isGenericName(existing.name) || !isGenericName(wp.name)) {
                        existing.name = wp.name;
                    }
                    return;
                }
            }
        }

        // 2. Replace same-name beacon so duplicate structures don't stack
        for (int i = 0; i < waypoints.size(); i++) {
            if (waypoints.get(i).name.equalsIgnoreCase(wp.name)) {
                waypoints.set(i, wp);
                return;
            }
        }
        waypoints.add(wp);
    }

    private String guessStructureName(EntityPlayer player, int x, int y, int z, boolean hasRealY) {
        // All 5 crystals collected -> points to Crystal Nucleus
        if (crystalState.isAllFiveDone()) {
            return "Crystal Nucleus";
        }
        // Inside Crystal Nucleus box above Y 64
        if (x >= 462 && x <= 564 && z >= 462 && z <= 564 && (!hasRealY || y >= 64)) {
            return "Crystal Nucleus";
        }

        boolean topazDone = crystalState.isCrystalDone(crystalState.getTopaz());
        boolean jadeDone = crystalState.isCrystalDone(crystalState.getJade());
        boolean amethystDone = crystalState.isCrystalDone(crystalState.getAmethyst());
        boolean amberDone = crystalState.isCrystalDone(crystalState.getAmber());
        boolean sapphireDone = crystalState.isCrystalDone(crystalState.getSapphire());

        // Standing inside Magma Fields -> only Bal if Topaz is NOT yet collected
        if (crystalState.isInMagmaFields(player) && !topazDone) {
            return "Khazad-dum (Bal)";
        }

        // Target is below Y 64 -> only consider Bal if Topaz is NOT yet collected
        if (hasRealY && y < 64 && !topazDone) {
            if (x >= 512 && z < 512) {
                return jadeDone ? "Khazad-dum (Bal)" : "Divan / Bal";
            }
            return "Khazad-dum (Bal)";
        }

        // Quadrant check with 5-crystal elimination + Jungle Key & King's Scent rules
        if (x < 512 && z < 512) {
            if (!amethystDone) {
                return crystalState.hasJungleKey() ? "Jungle Temple" : "Odawa";
            }
        } else if (x >= 512 && z < 512) {
            if (!jadeDone) {
                return "Mines of Divan";
            }
        } else if (x < 512 && z >= 512) {
            if (!amberDone) {
                return crystalState.hasKingsScent() ? "Goblin Queen's Den" : "King Yolkar";
            }
        } else {
            if (!sapphireDone) {
                return "Lost Precursor City";
            }
        }

        // If the target landed in an already-finished quadrant, fallback to remaining possibilities
        if (!topazDone && hasRealY && y < 72) {
            return "Khazad-dum (Bal)";
        }
        if (x < 512 && z < 512) return crystalState.hasJungleKey() ? "Jungle Temple" : "Odawa";
        if (x >= 512 && z < 512) return "Mines of Divan";
        if (x < 512 && z >= 512) return crystalState.hasKingsScent() ? "Goblin Queen's Den" : "King Yolkar";
        return "Lost Precursor City";
    }

    private boolean isWaypointCrystalDone(String name) {
        String n = name.toLowerCase();
        if (n.contains("divan")) return crystalState.isCrystalDone(crystalState.getJade());
        if (n.contains("precursor")) return crystalState.isCrystalDone(crystalState.getSapphire());
        if (n.contains("bal") || n.contains("khazad")) return crystalState.isCrystalDone(crystalState.getTopaz());
        if (n.contains("jungle") || n.contains("odawa")) return crystalState.isCrystalDone(crystalState.getAmethyst());
        if (n.contains("goblin") || n.contains("yolkar")) return crystalState.isCrystalDone(crystalState.getAmber());
        return false;
    }

    private static boolean isGenericName(String name) {
        return "Divan / Bal".equalsIgnoreCase(name)
                || "Jungle Structure".equalsIgnoreCase(name)
                || "Goblin Structure".equalsIgnoreCase(name)
                || "Chat Coords".equalsIgnoreCase(name);
    }

    private boolean isHoldingWishingCompass(EntityPlayer player) {
        ItemStack held = player.getHeldItem();
        if (held == null) return false;
        if (held.hasDisplayName()) {
            String clean = CrystalState.stripClean(held.getDisplayName());
            if (clean.contains("wishing")) return true;
        }
        return held.getItem() == Items.compass && held.hasDisplayName();
    }

    public static double distance3D(double ax, double ay, double az, double bx, double by, double bz) {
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