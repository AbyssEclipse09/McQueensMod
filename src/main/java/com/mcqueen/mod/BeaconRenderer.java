package com.mcqueen.mod;

import net.minecraft.block.Block;
import net.minecraft.block.BlockStainedGlassPane;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.util.List;

public class BeaconRenderer {

    private final McQueenConfig config;
    private final CrystalState crystalState;
    private final CompassTracker tracker;
    private final HollowsUtilities utilities;
    private final RouteManager routeManager;

    public BeaconRenderer(
            McQueenConfig config,
            CrystalState crystalState,
            CompassTracker tracker,
            HollowsUtilities utilities,
            RouteManager routeManager
    ) {
        this.config = config;
        this.crystalState = crystalState;
        this.tracker = tracker;
        this.utilities = utilities;
        this.routeManager = routeManager;
    }

    // v5.0 Full-Block Gemstone Panes: Replaces thin glass pane wireframe with crisp full 1x1x1 block highlight!
    @SubscribeEvent
    public void onDrawBlockHighlight(DrawBlockHighlightEvent event) {
        if (!config.enabled || !config.fullBlockGemstonePanes) return;
        if (!crystalState.isInCrystalHollows()) return;
        if (event.target == null || event.target.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || event.player == null) return;
        BlockPos pos = event.target.getBlockPos();
        if (pos == null) return;

        IBlockState state = mc.theWorld.getBlockState(pos);
        Block block = state.getBlock();
        if (!(block instanceof BlockStainedGlassPane)) return;

        // Cancel thin pane selection outline and render crisp full 1x1x1 block gemstone box
        event.setCanceled(true);
        double camX = event.player.lastTickPosX + (event.player.posX - event.player.lastTickPosX) * event.partialTicks;
        double camY = event.player.lastTickPosY + (event.player.posY - event.player.lastTickPosY) * event.partialTicks;
        double camZ = event.player.lastTickPosZ + (event.player.posZ - event.player.lastTickPosZ) * event.partialTicks;

        drawBoxOutlineWithDepth(pos.getX() - camX, pos.getY() - camY, pos.getZ() - camZ, 1.0, 0.25F, 0.95F, 1.0F, 0.92F, 2.2F);
        drawFilledBoxWithDepth(pos.getX() - camX, pos.getY() - camY, pos.getZ() - camZ, 1.0, 0.25F, 0.95F, 1.0F, 0.14F);
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (!config.enabled) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) return;
        Entity view = mc.getRenderViewEntity();
        if (view == null) return;

        float pt = event.partialTicks;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;

        // 0. v5.0 Active NPC Shop Waypoint (from 1-Tap "Set Waypoint to NPC" in Recipe GUI!)
        McQueensMod.NpcWaypoint npcWp = McQueensMod.activeNpcWaypoint;
        if (npcWp != null) {
            double nx = npcWp.x + 0.5;
            double ny = npcWp.y + 0.5;
            double nz = npcWp.z + 0.5;
            double dist = CompassTracker.distance3D(camX, camY, camZ, nx, ny, nz);
            if (dist < 3.5) {
                McQueensMod.clearNpcWaypoint(true);
            } else {
                drawBeam(nx - camX, 0.0 - camY, nz - camZ, 256.0, 0.16F, 0.25F, 1.0F, 0.55F, 0.36F);
                drawBoxOutline(npcWp.x - camX, npcWp.y - camY, npcWp.z - camZ, 1.0, 0.25F, 1.0F, 0.55F, 0.92F, 2.2F);
                drawCleanFloatingLabel(mc, "NPC: " + npcWp.name, npcWp.island + " (" + (int) Math.round(dist) + "m)",
                        nx - camX, (npcWp.y + 2.3) - camY, nz - camZ, dist, 0xFF44FF88);
            }
        }

        // 1. Structure & Compass Waypoints
        List<CompassTracker.Waypoint> active = tracker.getActiveWaypoints();
        CompassTracker.Waypoint tracerTarget = null;
        double bestTracerDist = Double.MAX_VALUE;

        for (int i = 0; i < active.size(); i++) {
            CompassTracker.Waypoint wp = active.get(i);
            double wx = wp.x + 0.5;
            double wy = wp.y + 0.5;
            double wz = wp.z + 0.5;
            double dist = CompassTracker.distance3D(camX, camY, camZ, wx, wy, wz);

            float[] rgb = getWaypointColor(wp.name);
            boolean hideBeam = config.hideNearEnabled && dist < 8.0;

            if (!hideBeam) {
                float radius = config.slimBeam ? 0.14F : 0.28F;
                drawBeam(wx - camX, 0.0 - camY, wz - camZ, 256.0, radius, rgb[0], rgb[1], rgb[2], 0.34F);
                drawBoxOutline(wp.x - camX, wp.y - camY, wp.z - camZ, 1.0, rgb[0], rgb[1], rgb[2], 0.85F, 2.0F);
            }

            if (!(config.hideNearEnabled && dist < 4.0)) {
                String line2 = config.showCoords
                        ? ((int) Math.round(wp.x) + ", " + (int) Math.round(wp.y) + ", " + (int) Math.round(wp.z) + " (" + (int) Math.round(dist) + "m)")
                        : ((int) Math.round(dist) + "m");
                int nameColor = rgbToInt(rgb[0], rgb[1], rgb[2]);
                drawCleanFloatingLabel(mc, wp.name, line2, wx - camX, (wp.y + 2.2) - camY, wz - camZ, dist, nameColor);
            }

            boolean isNucleus = "Crystal Nucleus".equalsIgnoreCase(wp.name);
            if (config.tracerEnabled && dist > 6.0) {
                double score = isNucleus ? (dist + 10000.0) : dist;
                if (score < bestTracerDist) {
                    bestTracerDist = score;
                    tracerTarget = wp;
                }
            }
        }

        if (config.tracerEnabled && tracerTarget != null) {
            float[] rgb = getWaypointColor(tracerTarget.name);
            drawTracer(view, pt, (tracerTarget.x + 0.5) - camX, (tracerTarget.y + 1.0) - camY, (tracerTarget.z + 0.5) - camZ, rgb[0], rgb[1], rgb[2]);
        }

        // 2. Metal Detector Solved Treasure
        BlockPos treasure = utilities.getSolvedTreasurePos();
        if (treasure != null) {
            double tx = treasure.getX() + 0.5;
            double ty = treasure.getY() + 0.5;
            double tz = treasure.getZ() + 0.5;
            double dist = CompassTracker.distance3D(camX, camY, camZ, tx, ty, tz);

            drawBeam(tx - camX, treasure.getY() - camY, tz - camZ, 24.0, 0.12F, 1.0F, 0.85F, 0.1F, 0.42F);
            drawFilledBox(treasure.getX() - camX, treasure.getY() - camY, treasure.getZ() - camZ, 1.0, 1.0F, 0.85F, 0.1F, 0.25F);
            drawBoxOutline(treasure.getX() - camX, treasure.getY() - camY, treasure.getZ() - camZ, 1.0, 1.0F, 0.92F, 0.2F, 0.95F, 2.5F);
            drawCleanFloatingLabel(mc, "Treasure!", (int) Math.round(dist) + "m", tx - camX, (treasure.getY() + 1.6) - camY, tz - camZ, dist, 0xFFFFD700);
        }

        // 3. Powder Treasure Chest ESP
        List<BlockPos> chests = utilities.getHighlightedChests();
        for (int i = 0; i < chests.size(); i++) {
            BlockPos cp = chests.get(i);
            double dist = CompassTracker.distance3D(camX, camY, camZ, cp.getX() + 0.5, cp.getY() + 0.5, cp.getZ() + 0.5);
            drawFilledBox(cp.getX() - camX, cp.getY() - camY, cp.getZ() - camZ, 1.0, 1.0F, 0.72F, 0.1F, 0.20F);
            drawBoxOutline(cp.getX() - camX, cp.getY() - camY, cp.getZ() - camZ, 1.0, 1.0F, 0.82F, 0.15F, 0.95F, 2.2F);
            if (dist <= 24.0) {
                drawCleanFloatingLabel(mc, "Chest", (int) Math.round(dist) + "m", (cp.getX() + 0.5) - camX, (cp.getY() + 1.3) - camY, (cp.getZ() + 0.5) - camZ, dist, 0xFFFFB700);
            }
        }

        // 4. Live Route Recording Trail
        if (routeManager != null && routeManager.isRecording()) {
            renderRecordingPath(mc, routeManager.getRecordingRoute(), camX, camY, camZ);
        }

        // 5. Active Loaded Route
        if (routeManager != null && config.routesRenderEnabled) {
            RouteManager.SavedRoute activeRoute = routeManager.getActiveRoute();
            if (activeRoute != null && !activeRoute.nodes.isEmpty()) {
                boolean allowRender = (activeRoute.scope == RouteManager.RouteScope.SKYBLOCK)
                        || crystalState.isInCrystalHollows();
                if (allowRender) {
                    renderLoadedRoute(mc, activeRoute, routeManager.getActiveNodeIndex(), routeManager.isActiveReversed(), camX, camY, camZ);
                }
            }
        }
    }

    private void renderRecordingPath(Minecraft mc, RouteManager.SavedRoute rec, double camX, double camY, double camZ) {
        if (rec == null || rec.nodes.isEmpty()) return;
        List<RouteManager.PathNode> nodes = rec.nodes;
        drawPathLineBatch(nodes, false, camX, camY, camZ, 1.0F, 0.30F, 0.22F, 0.85F, 2.2F, true, mc.thePlayer.posX, mc.thePlayer.posY + 0.4, mc.thePlayer.posZ);

        int stopNum = 0;
        for (int i = 0; i < nodes.size(); i++) {
            RouteManager.PathNode n = nodes.get(i);
            if (n.stopPoint) {
                stopNum++;
                double dist = CompassTracker.distance3D(camX, camY, camZ, n.x, n.y, n.z);
                if (dist <= 95.0) {
                    drawBoxOutline((n.x - 0.35) - camX, n.y - camY, (n.z - 0.35) - camZ, 0.7, 1.0F, 0.45F, 0.15F, 0.90F, 2.0F);
                    if (dist <= 45.0) {
                        drawCleanFloatingLabel(mc, "REC #" + stopNum, (int) Math.round(dist) + "m", n.x - camX, (n.y + 1.4) - camY, n.z - camZ, dist, 0xFFFF6644);
                    }
                }
            }
        }
    }

    private void renderLoadedRoute(Minecraft mc, RouteManager.SavedRoute route, int activeIdx, boolean reversed, double camX, double camY, double camZ) {
        List<RouteManager.PathNode> nodes = route.nodes;
        int size = nodes.size();
        if (size == 0) return;

        int nextIdx = activeIdx;
        if (size > 1) {
            if (reversed) nextIdx = (activeIdx > 0) ? (activeIdx - 1) : (route.loop ? size - 1 : 0);
            else nextIdx = (activeIdx + 1 < size) ? (activeIdx + 1) : (route.loop ? 0 : size - 1);
        }

        if (config.routeShowLines && size > 1) {
            boolean isCh = (route.scope == RouteManager.RouteScope.CRYSTAL_HOLLOWS);
            drawPathLineBatch(nodes, route.loop, camX, camY, camZ, isCh ? 0.85F : 0.20F, isCh ? 0.40F : 0.92F, isCh ? 1.00F : 0.82F, 0.72F, 2.0F, false, 0, 0, 0);
        }

        for (int i = 0; i < size; i++) {
            RouteManager.PathNode n = nodes.get(i);
            boolean isCurrent = (i == activeIdx);
            boolean isNext = (i == nextIdx && size > 1 && nextIdx != activeIdx);
            if (!isCurrent && !isNext && !n.stopPoint) continue;

            double dist = CompassTracker.distance3D(camX, camY, camZ, n.x, n.y, n.z);
            if (!isCurrent && !isNext && dist > 64.0) continue;

            if (isCurrent) {
                drawBoxOutline((n.x - 0.5) - camX, n.y - camY, (n.z - 0.5) - camZ, 1.0, 0.15F, 1.0F, 0.45F, 0.95F, 2.5F);
                if (!(config.hideNearEnabled && dist < 5.0)) {
                    drawBeam(n.x - camX, n.y - camY, n.z - camZ, 18.0, 0.10F, 0.15F, 1.0F, 0.45F, 0.30F);
                }
                String tag = route.name + " #" + (i + 1);
                String distTxt = config.showCoords
                        ? ((int) Math.floor(n.x) + ", " + (int) Math.floor(n.y) + ", " + (int) Math.floor(n.z) + " (" + (int) Math.round(dist) + "m)")
                        : ((int) Math.round(dist) + "m");
                drawCleanFloatingLabel(mc, tag, distTxt, n.x - camX, (n.y + 1.6) - camY, n.z - camZ, dist, 0xFF33FF77);
            } else if (isNext) {
                drawBoxOutline((n.x - 0.4) - camX, n.y - camY, (n.z - 0.4) - camZ, 0.8, 1.0F, 0.85F, 0.15F, 0.82F, 1.8F);
                if (dist <= 75.0) {
                    drawCleanFloatingLabel(mc, "Next #" + (i + 1), (int) Math.round(dist) + "m", n.x - camX, (n.y + 1.4) - camY, n.z - camZ, dist, 0xFFFFD833);
                }
            } else {
                drawBoxOutline((n.x - 0.35) - camX, n.y - camY, (n.z - 0.35) - camZ, 0.7, 0.30F, 0.85F, 1.0F, 0.65F, 1.4F);
                if (dist <= 32.0) {
                    drawCleanFloatingLabel(mc, "#" + (i + 1), (int) Math.round(dist) + "m", n.x - camX, (n.y + 1.3) - camY, n.z - camZ, dist, 0xFF66DDFF);
                }
            }
        }
    }

    private void drawPathLineBatch(
            List<RouteManager.PathNode> nodes, boolean closeLoop,
            double camX, double camY, double camZ,
            float r, float g, float b, float a, float width,
            boolean linkToPlayer, double px, double py, double pz
    ) {
        if (nodes.isEmpty()) return;
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glLineWidth(width);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);

        for (int i = 0; i < nodes.size() - 1; i++) {
            RouteManager.PathNode n1 = nodes.get(i);
            RouteManager.PathNode n2 = nodes.get(i + 1);
            addLine(wr, n1.x - camX, (n1.y + 0.4) - camY, n1.z - camZ, n2.x - camX, (n2.y + 0.4) - camY, n2.z - camZ, r, g, b, a);
        }
        if (closeLoop && nodes.size() > 2) {
            RouteManager.PathNode last = nodes.get(nodes.size() - 1);
            RouteManager.PathNode first = nodes.get(0);
            addLine(wr, last.x - camX, (last.y + 0.4) - camY, last.z - camZ, first.x - camX, (first.y + 0.4) - camY, first.z - camZ, r, g, b, a * 0.65F);
        }
        if (linkToPlayer) {
            RouteManager.PathNode last = nodes.get(nodes.size() - 1);
            addLine(wr, last.x - camX, (last.y + 0.4) - camY, last.z - camZ, px - camX, py - camY, pz - camZ, 1.0F, 0.80F, 0.20F, 0.90F);
        }
        tess.draw();

        GL11.glLineWidth(1.0F);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private float[] getWaypointColor(String name) {
        if (config.autoColorByStructure && name != null) {
            String n = name.toLowerCase();
            if (n.contains("divan")) return new float[]{1.0F, 0.82F, 0.12F};
            if (n.contains("bal") || n.contains("khazad")) return new float[]{1.0F, 0.25F, 0.18F};
            if (n.contains("grotto") || n.contains("fairy")) return new float[]{1.0F, 0.38F, 0.88F};
            if (n.contains("jungle") || n.contains("odawa") || n.contains("guardian")) return new float[]{0.22F, 0.95F, 0.38F};
            if (n.contains("precursor")) return new float[]{0.15F, 0.88F, 1.0F};
            if (n.contains("goblin") || n.contains("yolkar")) return new float[]{0.75F, 0.35F, 1.0F};
            if (n.contains("corleone")) return new float[]{1.0F, 0.55F, 0.12F};
            if (n.contains("nucleus")) return new float[]{0.95F, 0.95F, 1.0F};
        }
        switch (config.beamColorIndex) {
            case 1: return new float[]{0.22F, 0.95F, 0.38F};
            case 2: return new float[]{1.0F, 0.82F, 0.12F};
            case 3: return new float[]{1.0F, 0.25F, 0.22F};
            case 4: return new float[]{0.75F, 0.35F, 1.0F};
            case 5: return new float[]{1.0F, 0.42F, 0.85F};
            case 6: return new float[]{0.95F, 0.95F, 1.0F};
            case 7: {
                float hue = (System.currentTimeMillis() % 4000L) / 4000.0F;
                int c = Color.HSBtoRGB(hue, 0.85F, 1.0F);
                return new float[]{((c >> 16) & 255) / 255.0F, ((c >> 8) & 255) / 255.0F, (c & 255) / 255.0F};
            }
            default: return new float[]{0.15F, 0.90F, 1.0F};
        }
    }

    private static int rgbToInt(float r, float g, float b) {
        int ri = Math.max(0, Math.min(255, (int) (r * 255.0F)));
        int gi = Math.max(0, Math.min(255, (int) (g * 255.0F)));
        int bi = Math.max(0, Math.min(255, (int) (b * 255.0F)));
        return (0xFF << 24) | (ri << 16) | (gi << 8) | bi;
    }

    private void drawCleanFloatingLabel(Minecraft mc, String line1, String line2, double x, double y, double z, double dist, int nameColor) {
        FontRenderer fr = mc.fontRendererObj;
        if (fr == null) return;

        double renderDist = dist;
        if (dist > 60.0) {
            double ratio = 60.0 / dist;
            x *= ratio; y *= ratio; z *= ratio;
            renderDist = 60.0;
        }
        float scale = (float) (Math.max(renderDist, 6.0) * 0.0026 + 0.014);

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0.0F, 1.0F, 0.0F);
        float pitchMult = (mc.gameSettings.thirdPersonView == 2) ? -1.0F : 1.0F;
        GlStateManager.rotate(mc.getRenderManager().playerViewX * pitchMult, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(-scale, -scale, scale);

        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.enableTexture2D();

        fr.drawStringWithShadow(line1, -fr.getStringWidth(line1) / 2.0F, -10.0F, nameColor);
        if (line2 != null && !line2.isEmpty()) {
            fr.drawStringWithShadow(line2, -fr.getStringWidth(line2) / 2.0F, 0.0F, 0xFFEFEFEF);
        }

        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private void drawBeam(double x, double y, double z, double height, float radius, float r, float g, float b, float a) {
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        double minX = x - radius, maxX = x + radius, minZ = z - radius, maxZ = z + radius, maxY = y + height;

        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        wr.pos(minX, y, minZ).color(r, g, b, a).endVertex();
        wr.pos(maxX, y, minZ).color(r, g, b, a).endVertex();
        wr.pos(maxX, maxY, minZ).color(r, g, b, a).endVertex();
        wr.pos(minX, maxY, minZ).color(r, g, b, a).endVertex();

        wr.pos(maxX, y, maxZ).color(r, g, b, a).endVertex();
        wr.pos(minX, y, maxZ).color(r, g, b, a).endVertex();
        wr.pos(minX, maxY, maxZ).color(r, g, b, a).endVertex();
        wr.pos(maxX, maxY, maxZ).color(r, g, b, a).endVertex();

        wr.pos(minX, y, maxZ).color(r, g, b, a).endVertex();
        wr.pos(minX, y, minZ).color(r, g, b, a).endVertex();
        wr.pos(minX, maxY, minZ).color(r, g, b, a).endVertex();
        wr.pos(minX, maxY, maxZ).color(r, g, b, a).endVertex();

        wr.pos(maxX, y, minZ).color(r, g, b, a).endVertex();
        wr.pos(maxX, y, maxZ).color(r, g, b, a).endVertex();
        wr.pos(maxX, maxY, maxZ).color(r, g, b, a).endVertex();
        wr.pos(maxX, maxY, minZ).color(r, g, b, a).endVertex();
        tess.draw();

        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private void drawFilledBox(double x, double y, double z, double size, float r, float g, float b, float a) {
        drawFilledBoxInternal(x, y, z, size, r, g, b, a, false);
    }

    private void drawFilledBoxWithDepth(double x, double y, double z, double size, float r, float g, float b, float a) {
        drawFilledBoxInternal(x, y, z, size, r, g, b, a, true);
    }

    private void drawFilledBoxInternal(double x, double y, double z, double size, float r, float g, float b, float a, boolean useDepth) {
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        if (!useDepth) GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        double x2 = x + size, y2 = y + size, z2 = z + size;

        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        wr.pos(x, y, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y, z2).color(r, g, b, a).endVertex();

        wr.pos(x, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z).color(r, g, b, a).endVertex();

        wr.pos(x, y, z).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y, z).color(r, g, b, a).endVertex();

        wr.pos(x2, y, z2).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y, z2).color(r, g, b, a).endVertex();

        wr.pos(x, y, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z).color(r, g, b, a).endVertex();
        wr.pos(x, y, z).color(r, g, b, a).endVertex();

        wr.pos(x2, y, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x2, y, z2).color(r, g, b, a).endVertex();
        tess.draw();

        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private void drawBoxOutline(double x, double y, double z, double size, float r, float g, float b, float a, float lineWidth) {
        drawBoxOutlineInternal(x, y, z, size, r, g, b, a, lineWidth, false);
    }

    private void drawBoxOutlineWithDepth(double x, double y, double z, double size, float r, float g, float b, float a, float lineWidth) {
        drawBoxOutlineInternal(x, y, z, size, r, g, b, a, lineWidth, true);
    }

    private void drawBoxOutlineInternal(double x, double y, double z, double size, float r, float g, float b, float a, float lineWidth, boolean useDepth) {
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        if (!useDepth) GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glLineWidth(lineWidth);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        double x2 = x + size, y2 = y + size, z2 = z + size;

        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        addLine(wr, x, y, z, x2, y, z, r, g, b, a);
        addLine(wr, x2, y, z, x2, y, z2, r, g, b, a);
        addLine(wr, x2, y, z2, x, y, z2, r, g, b, a);
        addLine(wr, x, y, z2, x, y, z, r, g, b, a);

        addLine(wr, x, y2, z, x2, y2, z, r, g, b, a);
        addLine(wr, x2, y2, z, x2, y2, z2, r, g, b, a);
        addLine(wr, x2, y2, z2, x, y2, z2, r, g, b, a);
        addLine(wr, x, y2, z2, x, y2, z, r, g, b, a);

        addLine(wr, x, y, z, x, y2, z, r, g, b, a);
        addLine(wr, x2, y, z, x2, y2, z, r, g, b, a);
        addLine(wr, x2, y, z2, x2, y2, z2, r, g, b, a);
        addLine(wr, x, y, z2, x, y2, z2, r, g, b, a);
        tess.draw();

        GL11.glLineWidth(1.0F);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private void drawTracer(Entity view, float partialTicks, double tx, double ty, double tz, float r, float g, float b) {
        Vec3 look = view.getLook(partialTicks);
        drawLine3D(look.xCoord * 1.5, view.getEyeHeight() + look.yCoord * 1.5, look.zCoord * 1.5, tx, ty, tz, r, g, b, 0.72F, 1.6F);
    }

    private void drawLine3D(double x1, double y1, double z1, double x2, double y2, double z2, float r, float g, float b, float a, float width) {
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glLineWidth(width);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        addLine(wr, x1, y1, z1, x2, y2, z2, r, g, b, a);
        tess.draw();

        GL11.glLineWidth(1.0F);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    private static void addLine(WorldRenderer wr, double x1, double y1, double z1, double x2, double y2, double z2, float r, float g, float b, float a) {
        wr.pos(x1, y1, z1).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z2).color(r, g, b, a).endVertex();
    }
}
