package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.Locale;

public class BeaconRenderer {

    private static final ResourceLocation BEACON_TEXTURE = new ResourceLocation("textures/entity/beacon_beam.png");

    private final McQueenConfig config;
    private final CompassTracker tracker;

    public BeaconRenderer(McQueenConfig config, CompassTracker tracker) {
        this.config = config;
        this.tracker = tracker;
    }

    @SubscribeEvent
    public void onRenderHud(RenderGameOverlayEvent.Text event) {
        if (!config.timerHudEnabled) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.gameSettings.showDebugInfo) return;
        if (mc.currentScreen instanceof McQueenGui.TimerMoveGui) return;

        double left = tracker.getCooldownSecondsLeft();
        String text;
        if (left > 0.0) {
            EnumChatFormatting col = left <= 5.0 ? EnumChatFormatting.YELLOW : EnumChatFormatting.RED;
            text = EnumChatFormatting.AQUA + "Compass: " + col + String.format(Locale.US, "%.1fs", left);
        } else {
            text = EnumChatFormatting.AQUA + "Compass: " + EnumChatFormatting.GREEN + "Ready!";
        }

        drawTimerBox(mc.fontRendererObj, config.timerX, config.timerY, text);
    }

    public static void drawTimerBox(FontRenderer fr, int x, int y, String text) {
        int textW = fr.getStringWidth(text);
        int left = x - 4;
        int top = y - 3;
        int right = x + textW + 4;
        int bottom = y + 11;

        Gui.drawRect(left, top, right, bottom, 0x99000000);
        Gui.drawRect(left, top, right, top + 1, 0xCC00E5FF);
        fr.drawStringWithShadow(text, x, y, 0xFFFFFF);
    }

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        if (!config.beaconsEnabled) return;

        List<CompassTracker.Waypoint> list = tracker.getActiveWaypoints();
        if (list.isEmpty()) return;

        Minecraft mc = Minecraft.getMinecraft();
        Entity viewer = mc.getRenderViewEntity();
        if (viewer == null || mc.theWorld == null) return;

        double vx = viewer.lastTickPosX + (viewer.posX - viewer.lastTickPosX) * event.partialTicks;
        double vy = viewer.lastTickPosY + (viewer.posY - viewer.lastTickPosY) * event.partialTicks;
        double vz = viewer.lastTickPosZ + (viewer.posZ - viewer.lastTickPosZ) * event.partialTicks;

        float[] rgb = config.getBeamRgb();

        for (CompassTracker.Waypoint wp : list) {
            double tx = wp.x + 0.5;
            double ty = wp.y;
            double tz = wp.z + 0.5;

            double dx = tx - vx;
            double dy = (ty + 1.5) - vy;
            double dz = tz - vz;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

            if (!config.autoHideNear || dist >= 10.0) {
                renderEspBeam(mc, tx - vx, -vy, tz - vz, rgb[0], rgb[1], rgb[2], event.partialTicks);
            }

            String line1 = EnumChatFormatting.AQUA + "" + EnumChatFormatting.BOLD + wp.name;
            String line2 = EnumChatFormatting.YELLOW + "" + (int) wp.x + ", " + (int) wp.y + ", " + (int) wp.z
                    + EnumChatFormatting.GREEN + " (" + Math.round(dist) + "m)";

            renderEspLabel(mc, dx, dy, dz, dist, line1, line2);
        }
    }

    private void renderEspBeam(Minecraft mc, double rx, double ry, double rz, float r, float g, float b, float partialTicks) {
        float time = (float) mc.theWorld.getTotalWorldTime() + partialTicks;
        float scroll = -time * 0.05F;
        float height = 256.0F;

        GlStateManager.pushMatrix();
        GlStateManager.translate(rx, ry, rz);

        mc.getTextureManager().bindTexture(BEACON_TEXTURE);
        GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);

        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);

        GlStateManager.pushMatrix();
        GlStateManager.rotate(time * 2.25F, 0.0F, 1.0F, 0.0F);
        GlStateManager.color(r, g, b, 0.85F);
        drawColumn(0.22, height, scroll);
        GlStateManager.popMatrix();

        GlStateManager.color(r, g, b, 0.30F);
        drawColumn(0.42, height, scroll);

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    private void drawColumn(double radius, float height, float vStart) {
        float vEnd = vStart + height * 0.25F;
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);

        wr.pos(-radius, 0, -radius).tex(0, vStart).endVertex();
        wr.pos(-radius, height, -radius).tex(0, vEnd).endVertex();
        wr.pos(radius, height, -radius).tex(1, vEnd).endVertex();
        wr.pos(radius, 0, -radius).tex(1, vStart).endVertex();

        wr.pos(radius, 0, -radius).tex(0, vStart).endVertex();
        wr.pos(radius, height, -radius).tex(0, vEnd).endVertex();
        wr.pos(radius, height, radius).tex(1, vEnd).endVertex();
        wr.pos(radius, 0, radius).tex(1, vStart).endVertex();

        wr.pos(radius, 0, radius).tex(0, vStart).endVertex();
        wr.pos(radius, height, radius).tex(0, vEnd).endVertex();
        wr.pos(-radius, height, radius).tex(1, vEnd).endVertex();
        wr.pos(-radius, 0, radius).tex(1, vStart).endVertex();

        wr.pos(-radius, 0, radius).tex(0, vStart).endVertex();
        wr.pos(-radius, height, radius).tex(0, vEnd).endVertex();
        wr.pos(-radius, height, -radius).tex(1, vEnd).endVertex();
        wr.pos(-radius, 0, -radius).tex(1, vStart).endVertex();

        tess.draw();
    }

    private void renderEspLabel(Minecraft mc, double dx, double dy, double dz, double dist, String line1, String line2) {
        double renderDist = dist;
        if (dist > 28.0) {
            double ratio = 28.0 / dist;
            dx *= ratio;
            dy *= ratio;
            dz *= ratio;
            renderDist = 28.0;
        }

        float scale = (float) (0.016 * Math.max(4.0, renderDist * 0.22));
        FontRenderer fr = mc.fontRendererObj;

        GlStateManager.pushMatrix();
        GlStateManager.translate(dx, dy, dz);
        GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(mc.getRenderManager().playerViewX, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(-scale, -scale, scale);

        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);

        int w1 = fr.getStringWidth(line1);
        int w2 = fr.getStringWidth(line2);
        int halfW = Math.max(w1, w2) / 2 + 4;

        GlStateManager.disableTexture2D();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        wr.pos(-halfW, -12, 0).color(0.0F, 0.0F, 0.0F, 0.60F).endVertex();
        wr.pos(-halfW, 12, 0).color(0.0F, 0.0F, 0.0F, 0.60F).endVertex();
        wr.pos(halfW, 12, 0).color(0.0F, 0.0F, 0.0F, 0.60F).endVertex();
        wr.pos(halfW, -12, 0).color(0.0F, 0.0F, 0.0F, 0.60F).endVertex();
        tess.draw();
        GlStateManager.enableTexture2D();

        fr.drawStringWithShadow(line1, -w1 / 2.0F, -10.0F, 0xFFFFFF);
        fr.drawStringWithShadow(line2, -w2 / 2.0F, 1.0F, 0xFFFFFF);

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }
                                                             }
