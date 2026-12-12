package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.BlockPos;
import net.minecraft.util.Vec3;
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

    public BeaconRenderer(McQueenConfig config, CrystalState crystalState, CompassTracker tracker, HollowsUtilities utilities) {
        this.config = config;
        this.crystalState = crystalState;
        this.tracker = tracker;
        this.utilities = utilities;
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

            // Pick closest non-Nucleus target for tracer (fallback to Nucleus if alone)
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

            drawBeam(tx - camX, (treasure.getY()) - camY, tz - camZ, 24.0, 0.12F, 1.0F, 0.85F, 0.1F, 0.42F);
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

        // 4. Gemstone Mining Route
        if (config.routeEnabled && crystalState.isInCrystalHollows() && !config.routePoints.isEmpty()) {
            int activeIdx = tracker.getCurrentRouteIndex();
            int nextIdx = (activeIdx + 1) % config.routePoints.size();

            for (int i = 0; i < config.routePoints.size(); i++) {
                McQueenConfig.RoutePoint rp = config.routePoints.get(i);
                double rx = rp.x + 0.5;
                double ry = rp.y + 0.5;
                double rz = rp.z + 0.5;
                double dist = CompassTracker.distance3D(camX, camY, camZ, rx, ry, rz);

                boolean isCurrent = (i == activeIdx);
                boolean isNext = (i == nextIdx && config.routePoints.size() > 1);

                float r = isCurrent ? 0.15F : (isNext ? 1.0F : 0.45F);
                float g = isCurrent ? 1.0F : (isNext ? 0.85F : 0.85F);
                float b = isCurrent ? 0.45F : (isNext ? 0.15F : 1.0F);

                drawBoxOutline(rp.x - camX, rp.y - camY, rp.z - camZ, 1.0, r, g, b, isCurrent ? 0.95F : 0.65F, isCurrent ? 2.5F : 1.5F);
                if (isCurrent) {
                    drawBeam(rx - camX, rp.y - camY, rz - camZ, 16.0, 0.10F, r, g, b, 0.30F);
                }

                if (dist <= 90.0 || isCurrent || isNext) {
                    String tag = isCurrent ? ("#" + (i + 1) + " [NEXT]") : ("#" + (i + 1));
                    drawCleanFloatingLabel(mc, tag, (int) Math.round(dist) + "m", rx - camX, (rp.y + 1.5) - camY, rz - camZ, dist, rgbToInt(r, g, b));
                }
            }

            // Connect current route point to next route point with a guide line
            if (config.routePoints.size() > 1) {
                McQueenConfig.RoutePoint a = config.routePoints.get(activeIdx);
                McQueenConfig.RoutePoint b = config.routePoints.get(nextIdx);
                drawLine3D(
                        (a.x + 0.5) - camX, (a.y + 0.5) - camY, (a.z + 0.5) - camZ,
                        (b.x + 0.5) - camX, (b.y + 0.5) - camY, (b.z + 0.5) - camZ,
                        0.2F, 1.0F, 0.7F, 0.75F, 2.0F
                );
            }
        }
    }

    private float[] getWaypointColor(String name) {
        if (config.autoColorByStructure && name != null) {
            String n = name.toLowerCase();
            if (n.contains("divan")) return new float[]{1.0F, 0.82F, 0.12F};      // Gold
            if (n.contains("bal") || n.contains("khazad")) return new float[]{1.0F, 0.25F, 0.18F}; // Red
            if (n.contains("grotto") || n.contains("fairy")) return new float[]{1.0F, 0.38F, 0.88F}; // Pink
            if (n.contains("jungle") || n.contains("odawa") || n.contains("guardian")) return new float[]{0.22F, 0.95F, 0.38F}; // Green
            if (n.contains("precursor")) return new float[]{0.15F, 0.88F, 1.0F};  // Cyan
            if (n.contains("goblin") || n.contains("yolkar")) return new float[]{0.75F, 0.35F, 1.0F}; // Purple
            if (n.contains("corleone")) return new float[]{1.0F, 0.55F, 0.12F};   // Orange
            if (n.contains("nucleus")) return new float[]{0.95F, 0.95F, 1.0F};    // White
        }

        switch (config.beamColorIndex) {
            case 1: return new float[]{0.22F, 0.95F, 0.38F}; // Green
            case 2: return new float[]{1.0F, 0.82F, 0.12F};  // Gold
            case 3: return new float[]{1.0F, 0.25F, 0.22F};  // Red
            case 4: return new float[]{0.75F, 0.35F, 1.0F};  // Purple
            case 5: return new float[]{1.0F, 0.42F, 0.85F};  // Pink
            case 6: return new float[]{0.95F, 0.95F, 1.0F};  // White
            case 7: { // Rainbow
                float hue = (System.currentTimeMillis() % 4000L) / 4000.0F;
                int c = Color.HSBtoRGB(hue, 0.85F, 1.0F);
                return new float[]{((c >> 16) & 255) / 255.0F, ((c >> 8) & 255) / 255.0F, (c & 255) / 255.0F};
            }
            default: return new float[]{0.15F, 0.90F, 1.0F}; // Cyan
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

        // Clamp render distance to 60 blocks along the view ray so distant labels never clip out
        double renderDist = dist;
        if (dist > 60.0) {
            double ratio = 60.0 / dist;
            x *= ratio;
            y *= ratio;
            z *= ratio;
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

        int w1 = fr.getStringWidth(line1);
        fr.drawStringWithShadow(line1, -w1 / 2.0F, -10.0F, nameColor);

        if (line2 != null && !line2.isEmpty()) {
            int w2 = fr.getStringWidth(line2);
            fr.drawStringWithShadow(line2, -w2 / 2.0F, 0.0F, 0xFFEFEFEF);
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
        double minX = x - radius;
        double maxX = x + radius;
        double minZ = z - radius;
        double maxZ = z + radius;
        double maxY = y + height;

        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        // North
        wr.pos(minX, y, minZ).color(r, g, b, a).endVertex();
        wr.pos(maxX, y, minZ).color(r, g, b, a).endVertex();
        wr.pos(maxX, maxY, minZ).color(r, g, b, a).endVertex();
        wr.pos(minX, maxY, minZ).color(r, g, b, a).endVertex();
        // South
        wr.pos(maxX, y, maxZ).color(r, g, b, a).endVertex();
        wr.pos(minX, y, maxZ).color(r, g, b, a).endVertex();
        wr.pos(minX, maxY, maxZ).color(r, g, b, a).endVertex();
        wr.pos(maxX, maxY, maxZ).color(r, g, b, a).endVertex();
        // West
        wr.pos(minX, y, maxZ).color(r, g, b, a).endVertex();
        wr.pos(minX, y, minZ).color(r, g, b, a).endVertex();
        wr.pos(minX, maxY, minZ).color(r, g, b, a).endVertex();
        wr.pos(minX, maxY, maxZ).color(r, g, b, a).endVertex();
        // East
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
        double x2 = x + size, y2 = y + size, z2 = z + size;

        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        // Bottom
        wr.pos(x, y, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y, z2).color(r, g, b, a).endVertex();
        // Top
        wr.pos(x, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z).color(r, g, b, a).endVertex();
        // North
        wr.pos(x, y, z).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z).color(r, g, b, a).endVertex();
        wr.pos(x2, y, z).color(r, g, b, a).endVertex();
        // South
        wr.pos(x2, y, z2).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y, z2).color(r, g, b, a).endVertex();
        // West
        wr.pos(x, y, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z2).color(r, g, b, a).endVertex();
        wr.pos(x, y2, z).color(r, g, b, a).endVertex();
        wr.pos(x, y, z).color(r, g, b, a).endVertex();
        // East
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
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glLineWidth(lineWidth);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        double x2 = x + size, y2 = y + size, z2 = z + size;

        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        // Bottom edges
        addLine(wr, x, y, z, x2, y, z, r, g, b, a);
        addLine(wr, x2, y, z, x2, y, z2, r, g, b, a);
        addLine(wr, x2, y, z2, x, y, z2, r, g, b, a);
        addLine(wr, x, y, z2, x, y, z, r, g, b, a);
        // Top edges
        addLine(wr, x, y2, z, x2, y2, z, r, g, b, a);
        addLine(wr, x2, y2, z, x2, y2, z2, r, g, b, a);
        addLine(wr, x2, y2, z2, x, y2, z2, r, g, b, a);
        addLine(wr, x, y2, z2, x, y2, z, r, g, b, a);
        // Vertical edges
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
        double sx = look.xCoord * 1.5;
        double sy = view.getEyeHeight() + look.yCoord * 1.5;
        double sz = look.zCoord * 1.5;
        drawLine3D(sx, sy, sz, tx, ty, tz, r, g, b, 0.72F, 1.6F);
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