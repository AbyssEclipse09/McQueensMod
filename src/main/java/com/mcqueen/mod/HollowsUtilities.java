package com.mcqueen.mod;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class HollowsUtilities {

    private static class DetectorSample {
        final double x, y, z, dist;

        DetectorSample(double x, double y, double z, double dist) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.dist = dist;
        }
    }

    private static final Pattern TREASURE_PATTERN = Pattern.compile("treasure:\\s*([0-9]+(?:\\.[0-9]+)?)m");

    private final McQueenConfig config;
    private final CrystalState crystalState;
    private final CompassTracker tracker;

    // Metal Detector Solver
    private final List<DetectorSample> samples = new ArrayList<DetectorSample>();
    private BlockPos solvedTreasurePos = null;
    private long lastTreasureMsgMs = 0L;

    // Rare Mob Radar
    private final Set<Integer> alertedEntityIds = new HashSet<Integer>();
    private String activeAlertText = "";
    private long alertExpireMs = 0L;
    private long lastWormChatMs = 0L;

    // Powder Treasure Chest ESP
    private final List<BlockPos> highlightedChests = new ArrayList<BlockPos>();

    // Block Scanner Throttle
    private int scanTick = 0;
    private int radarTick = 0;
    private long lastGrottoSoundMs = 0L;

    public HollowsUtilities(McQueenConfig config, CrystalState crystalState, CompassTracker tracker) {
        this.config = config;
        this.crystalState = crystalState;
        this.tracker = tracker;
    }

    public void onWorldUnload() {
        samples.clear();
        solvedTreasurePos = null;
        alertedEntityIds.clear();
        highlightedChests.clear();
        activeAlertText = "";
        alertExpireMs = 0L;
    }

    public BlockPos getSolvedTreasurePos() {
        if (!config.metalDetectorEnabled || !crystalState.isInCrystalHollows()) return null;
        if (System.currentTimeMillis() - lastTreasureMsgMs > 20000L) {
            return null;
        }
        return solvedTreasurePos;
    }

    public List<BlockPos> getHighlightedChests() {
        if (!config.chestEspEnabled || !crystalState.isInCrystalHollows()) {
            return new ArrayList<BlockPos>();
        }
        return highlightedChests;
    }

    public String getActiveAlertText() {
        if (System.currentTimeMillis() > alertExpireMs) {
            activeAlertText = "";
            return "";
        }
        return activeAlertText;
    }

    @SubscribeEvent
    public void onChat(ClientChatReceivedEvent event) {
        if (event.message == null) return;
        String raw = event.message.getUnformattedText();
        if (raw == null) return;
        String clean = CrystalState.stripClean(raw);

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;

        // 1. Action Bar -> Metal Detector distance ("TREASURE: 40.3m")
        if (event.type == 2) {
            if (!config.metalDetectorEnabled || !crystalState.isInCrystalHollows()) return;
            Matcher m = TREASURE_PATTERN.matcher(clean);
            if (m.find()) {
                try {
                    double dist = Double.parseDouble(m.group(1));
                    lastTreasureMsgMs = System.currentTimeMillis();
                    recordMetalDetectorSample(mc.thePlayer, dist);
                } catch (NumberFormatException ignored) {
                }
            }
            return;
        }

        // 2. Normal Chat -> Treasure found / Worm spawn / Powder chest
        if (clean.contains("you found") && (clean.contains("treasure") || clean.contains("scavenged"))) {
            samples.clear();
            solvedTreasurePos = null;
        }

        if (config.chestEspEnabled && clean.contains("you uncovered a treasure chest")) {
            mc.thePlayer.playSound("random.orb", 0.9F, 1.4F);
        }

        if (config.rareMobRadarEnabled && clean.contains("you hear the sound of something approaching")) {
            long now = System.currentTimeMillis();
            if (now - lastWormChatMs > 5000L) {
                lastWormChatMs = now;
                triggerAlert(mc.thePlayer, EnumChatFormatting.RED + "" + EnumChatFormatting.BOLD + "WORM / SCATHA SPAWNING!");
            }
        }
    }

    public void onClientTick(Minecraft mc) {
        if (mc.theWorld == null || mc.thePlayer == null) return;
        if (!crystalState.isInCrystalHollows()) {
            highlightedChests.clear();
            return;
        }

        // Reset solved Metal Detector point once player arrives right on top of it
        if (solvedTreasurePos != null) {
            double d = CompassTracker.distance3D(
                    mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ,
                    solvedTreasurePos.getX() + 0.5, solvedTreasurePos.getY() + 0.5, solvedTreasurePos.getZ() + 0.5
            );
            if (d < 2.2) {
                solvedTreasurePos = null;
                samples.clear();
            }
        }

        // Every 10 ticks (0.5s): Rare Mob Radar & Powder Chest ESP
        radarTick++;
        if (radarTick >= 10) {
            radarTick = 0;
            if (config.rareMobRadarEnabled) {
                scanRareMobs(mc);
            }
            if (config.chestEspEnabled) {
                scanNearbyChests(mc);
            } else {
                highlightedChests.clear();
            }
        }

        // Every 20 ticks (1.0s): Lightweight Block Scan (Fairy Grotto, Divan Gold, Bal Bedrock)
        scanTick++;
        if (scanTick >= 20) {
            scanTick = 0;
            if (config.blockScanEnabled) {
                scanNearbyBlocks(mc);
            }
        }
    }

    // --- Metal Detector Solver ---

    private void recordMetalDetectorSample(EntityPlayer player, double dist) {
        if (dist <= 1.0 || dist > 85.0) return;

        // If we already solved a chest and the new distance disagrees sharply, a new chest spawned
        if (solvedTreasurePos != null) {
            double expected = CompassTracker.distance3D(
                    player.posX, player.posY, player.posZ,
                    solvedTreasurePos.getX() + 0.5, solvedTreasurePos.getY() + 0.5, solvedTreasurePos.getZ() + 0.5
            );
            if (Math.abs(expected - dist) > 2.8) {
                samples.clear();
                solvedTreasurePos = null;
            } else {
                return;
            }
        }

        // Require at least 2.5 blocks movement between samples for clean geometry
        if (!samples.isEmpty()) {
            DetectorSample last = samples.get(samples.size() - 1);
            double moved = CompassTracker.distance3D(player.posX, player.posY, player.posZ, last.x, last.y, last.z);
            if (moved < 2.5) return;
        }

        samples.add(new DetectorSample(player.posX, player.posY, player.posZ, dist));
        if (samples.size() > 5) {
            samples.remove(0);
        }

        if (samples.size() >= 3) {
            solveTreasureLocation(player);
        }
    }

    private void solveTreasureLocation(EntityPlayer player) {
        DetectorSample s0 = samples.get(0);
        int range = (int) Math.min(60, Math.ceil(s0.dist) + 3);
        int cx = (int) Math.floor(s0.x);
        int cy = (int) Math.floor(s0.y);
        int cz = (int) Math.floor(s0.z);

        int bestX = 0, bestY = 0, bestZ = 0;
        double bestErr = Double.MAX_VALUE;
        int minY = Math.max(31, cy - 18);
        int maxY = Math.min(180, cy + 12);

        for (int bx = cx - range; bx <= cx + range; bx++) {
            double dx0 = (bx + 0.5) - s0.x;
            if (Math.abs(dx0) > s0.dist + 2.0) continue;

            for (int bz = cz - range; bz <= cz + range; bz++) {
                double dz0 = (bz + 0.5) - s0.z;
                double xzSq0 = dx0 * dx0 + dz0 * dz0;
                double maxD0 = s0.dist + 2.0;
                if (xzSq0 > maxD0 * maxD0) continue;

                for (int by = minY; by <= maxY; by++) {
                    double dy0 = (by + 0.5) - s0.y;
                    double d0 = Math.sqrt(xzSq0 + dy0 * dy0);
                    if (Math.abs(d0 - s0.dist) > 1.2) continue;

                    double errSum = 0.0;
                    for (int i = 0; i < samples.size(); i++) {
                        DetectorSample s = samples.get(i);
                        double dx = (bx + 0.5) - s.x;
                        double dy = (by + 0.5) - s.y;
                        double dz = (bz + 0.5) - s.z;
                        double e = Math.abs(Math.sqrt(dx * dx + dy * dy + dz * dz) - s.dist);
                        errSum += e;
                        if (errSum >= bestErr) break;
                    }

                    if (errSum < bestErr) {
                        bestErr = errSum;
                        bestX = bx;
                        bestY = by;
                        bestZ = bz;
                    }
                }
            }
        }

        double avgErr = bestErr / samples.size();
        if (avgErr <= 0.65) {
            solvedTreasurePos = new BlockPos(bestX, bestY, bestZ);
            player.playSound("note.pling", 0.7F, 1.5F);
            CompassTracker.sendChat(EnumChatFormatting.GOLD + "Metal Detector: "
                    + EnumChatFormatting.GREEN + "Treasure pinned at "
                    + EnumChatFormatting.YELLOW + bestX + ", " + bestY + ", " + bestZ);
        }
    }

    // --- Rare Mob Radar ---

    private void scanRareMobs(Minecraft mc) {
        List<Entity> entities = mc.theWorld.loadedEntityList;
        if (entities == null) return;

        for (int i = 0; i < entities.size(); i++) {
            Entity e = entities.get(i);
            if (e == null || e == mc.thePlayer) continue;
            if (alertedEntityIds.contains(e.getEntityId())) continue;

            String rawName = e.hasCustomName() ? e.getCustomNameTag() : e.getDisplayName().getUnformattedText();
            if (rawName == null || rawName.isEmpty()) continue;
            String clean = CrystalState.stripClean(rawName);

            if (clean.contains("corleone")) {
                alertedEntityIds.add(e.getEntityId());
                triggerAlert(mc.thePlayer, EnumChatFormatting.GOLD + "" + EnumChatFormatting.BOLD + "BOSS CORLEONE NEARBY!");
                boolean added = tracker.addOrMergeExternalWaypoint("Boss Corleone", e.posX, e.posY, e.posZ, "mob", 25.0);
                if (added) {
                    CompassTracker.sendChat(EnumChatFormatting.GOLD + "Boss Corleone spotted at "
                            + EnumChatFormatting.YELLOW + (int) e.posX + ", " + (int) e.posY + ", " + (int) e.posZ);
                }
            } else if (clean.contains("key guardian")) {
                alertedEntityIds.add(e.getEntityId());
                triggerAlert(mc.thePlayer, EnumChatFormatting.GREEN + "" + EnumChatFormatting.BOLD + "KEY GUARDIAN NEARBY!");
                boolean added = tracker.addOrMergeExternalWaypoint("Key Guardian", e.posX, e.posY, e.posZ, "mob", 25.0);
                if (added) {
                    CompassTracker.sendChat(EnumChatFormatting.GREEN + "Key Guardian spotted at "
                            + EnumChatFormatting.YELLOW + (int) e.posX + ", " + (int) e.posY + ", " + (int) e.posZ);
                }
            } else if (clean.contains("scatha")) {
                alertedEntityIds.add(e.getEntityId());
                triggerAlert(mc.thePlayer, EnumChatFormatting.LIGHT_PURPLE + "" + EnumChatFormatting.BOLD + "SCATHA SPAWNED!");
            } else if (clean.contains("worm") && (clean.contains("lv") || clean.contains("/"))) {
                alertedEntityIds.add(e.getEntityId());
                triggerAlert(mc.thePlayer, EnumChatFormatting.YELLOW + "" + EnumChatFormatting.BOLD + "WORM NEARBY!");
            }
        }
    }

    private void triggerAlert(EntityPlayer player, String bannerText) {
        activeAlertText = bannerText;
        alertExpireMs = System.currentTimeMillis() + 4500L;
        player.playSound("note.pling", 1.0F, 1.2F);
    }

    // --- Powder Treasure Chest Highlighter ---

    private void scanNearbyChests(Minecraft mc) {
        highlightedChests.clear();
        List<TileEntity> tiles = mc.theWorld.loadedTileEntityList;
        if (tiles == null) return;

        double px = mc.thePlayer.posX;
        double py = mc.thePlayer.posY;
        double pz = mc.thePlayer.posZ;

        for (int i = 0; i < tiles.size(); i++) {
            TileEntity te = tiles.get(i);
            if (!(te instanceof TileEntityChest)) continue;
            BlockPos pos = te.getPos();
            if (pos == null) continue;

            // Ignore permanent chests inside Crystal Nucleus center
            if (pos.getX() >= 485 && pos.getX() <= 540 && pos.getZ() >= 485 && pos.getZ() <= 540 && pos.getY() >= 95) {
                continue;
            }
            if (CompassTracker.distance3D(px, py, pz, pos.getX(), pos.getY(), pos.getZ()) <= 36.0) {
                highlightedChests.add(pos);
            }
        }
    }

    // --- Block-Scan Verification & Fairy Grotto Finder ---

    private void scanNearbyBlocks(Minecraft mc) {
        int px = (int) Math.floor(mc.thePlayer.posX);
        int py = (int) Math.floor(mc.thePlayer.posY);
        int pz = (int) Math.floor(mc.thePlayer.posZ);

        int magentaCount = 0;
        long magentaSumX = 0, magentaSumY = 0, magentaSumZ = 0;

        int goldCount = 0;
        int highBedrockCount = 0;

        int minY = Math.max(31, py - 14);
        int maxY = Math.min(180, py + 14);

        for (int x = px - 28; x <= px + 28; x += 2) {
            for (int z = pz - 28; z <= pz + 28; z += 2) {
                BlockPos colCheck = new BlockPos(x, py, z);
                if (!mc.theWorld.isBlockLoaded(colCheck)) continue;

                for (int y = minY; y <= maxY; y += 2) {
                    BlockPos pos = new BlockPos(x, y, z);
                    IBlockState state = mc.theWorld.getBlockState(pos);
                    Block block = state.getBlock();

                    if (block == Blocks.stained_glass || block == Blocks.stained_glass_pane) {
                        int meta = block.getMetaFromState(state);
                        if (meta == 2) { // Magenta = Jasper / Fairy Grotto
                            magentaCount++;
                            magentaSumX += x;
                            magentaSumY += y;
                            magentaSumZ += z;
                        }
                    } else if (block == Blocks.gold_block) {
                        goldCount++;
                    } else if (block == Blocks.bedrock && y >= 33 && y <= 63) {
                        highBedrockCount++;
                    }
                }
            }
        }

        // Auto Fairy Grotto detection
        if (magentaCount >= 6) {
            int gx = (int) (magentaSumX / magentaCount);
            int gy = (int) (magentaSumY / magentaCount);
            int gz = (int) (magentaSumZ / magentaCount);
            boolean added = tracker.addOrMergeExternalWaypoint("Fairy Grotto", gx, gy, gz, "scan", 40.0);
            if (added) {
                long now = System.currentTimeMillis();
                if (now - lastGrottoSoundMs > 5000L) {
                    lastGrottoSoundMs = now;
                    triggerAlert(mc.thePlayer, EnumChatFormatting.LIGHT_PURPLE + "" + EnumChatFormatting.BOLD + "FAIRY GROTTO FOUND!");
                }
                CompassTracker.sendChat(EnumChatFormatting.LIGHT_PURPLE + "Fairy Grotto detected at "
                        + EnumChatFormatting.YELLOW + gx + ", " + gy + ", " + gz);
            }
        }

        // Confirm Mines of Divan early from Gold Blocks
        if (goldCount >= 8 && px >= 512 && pz < 512) {
            tracker.confirmNearbyStructure("Mines of Divan", px, py, pz, 80.0);
        }

        // Confirm Khazad-dum (Bal) early from upper Magma Fields bedrock structure
        if (highBedrockCount >= 6 && py < 66) {
            tracker.confirmNearbyStructure("Khazad-dum (Bal)", px, py, pz, 80.0);
        }
    }
        }
