package com.mcqueen.mod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.inventory.Slot;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.List;

public class SlotLockManager {

    // 1-Tap Mobile Lock Mode (toggled right from the bottom NEU toolbar padlock!)
    private static boolean lockModeActive = false;

    private final McQueenConfig config;
    private int dragStartPlayerSlot = -1;
    private long lastWarnMs = 0L;

    public SlotLockManager(McQueenConfig config) {
        this.config = config;
    }

    public static boolean isLockModeActive() {
        return lockModeActive;
    }

    public static void toggleLockMode() {
        lockModeActive = !lockModeActive;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) {
            mc.thePlayer.playSound("random.click", 0.5F, lockModeActive ? 1.35F : 0.85F);
        }
    }

    public static void disableLockMode() {
        lockModeActive = false;
    }

    public void toggleHeldSlotLock() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null) return;
        int hotbarIdx = mc.thePlayer.inventory.currentItem;
        if (hotbarIdx < 0 || hotbarIdx > 8) return;
        boolean nowLocked = config.toggleLockedSlot(hotbarIdx);
        mc.thePlayer.playSound("random.click", 0.5F, nowLocked ? 1.2F : 0.8F);
        CompassTracker.sendChat("Hotbar Slot #" + (hotbarIdx + 1) + ": "
                + (nowLocked ? EnumChatFormatting.RED + "LOCKED" : EnumChatFormatting.GREEN + "UNLOCKED"));
    }

    @SubscribeEvent
    public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
        if (!(event.gui instanceof GuiContainer)) {
            lockModeActive = false;
            dragStartPlayerSlot = -1;
        }
    }

    @SubscribeEvent
    public void onKeyInputInWorld(InputEvent.KeyInputEvent event) {
        if (!config.enabled || !config.slotLockEnabled) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.currentScreen != null) return;

        int hotbarIdx = mc.thePlayer.inventory.currentItem;
        if (config.isSlotLocked(hotbarIdx)) {
            int dropCode = mc.gameSettings.keyBindDrop.getKeyCode();
            if (Keyboard.getEventKey() == dropCode && Keyboard.getEventKeyState()) {
                KeyBinding.setKeyBindState(dropCode, false);
                while (mc.gameSettings.keyBindDrop.isPressed()) {}
                warnLocked(mc);
            }
        }
    }

    @SubscribeEvent
    public void onDrawScreenPost(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!config.enabled || !config.slotLockEnabled) return;
        if (!(event.gui instanceof GuiContainer)) return;
        GuiContainer gui = (GuiContainer) event.gui;
        if (!(gui instanceof GuiInventory) && (!config.slotLockInMenus || InventoryOverlay.isCustomStorageOverlay(gui))) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || gui.inventorySlots == null) return;

        int[] bounds = InventoryOverlay.getContainerBounds(gui);
        int guiLeft = bounds[0];
        int guiTop = bounds[1];

        List<Slot> slots = gui.inventorySlots.inventorySlots;
        Slot hoveredSlot = findHoveredSlot(gui, guiLeft, guiTop, event.mouseX, event.mouseY);
        int hoveredPlayerIdx = getPlayerSlotIndex(mc, hoveredSlot);

        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 260.0F);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();

        // Subtle banner when 1-Tap Mobile Lock Mode is ON
        if (lockModeActive && mc.fontRendererObj != null) {
            String banner = EnumChatFormatting.RED + "[LOCK MODE ON] " + EnumChatFormatting.YELLOW + "Tap any slot to Lock / Unlock";
            int bw = mc.fontRendererObj.getStringWidth(banner);
            int bx = (gui.width - bw) / 2;
            int by = Math.max(4, guiTop - 16);
            InventoryOverlay.drawBorderedRect(bx - 5, by - 2, bx + bw + 5, by + 10, 0xDD281214, 0xFFFF5555);
            mc.fontRendererObj.drawStringWithShadow(banner, bx, by, 0xFFFFFF);
        }

        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            int pIdx = getPlayerSlotIndex(mc, s);
            if (pIdx < 0) continue;

            int sx = guiLeft + s.xDisplayPosition;
            int sy = guiTop + s.yDisplayPosition;

            if (config.isSlotLocked(pIdx)) {
                // Crisp textured padlock overlay from neu_panel.png!
                InventoryOverlay.drawTex(mc, InventoryOverlay.TEX_PANEL, sx, sy, 0, 40, 16, 16, 256.0F, 128.0F);
            }

            int partner = config.getBoundPartner(pIdx);
            if (partner >= 0) {
                InventoryOverlay.drawTex(mc, InventoryOverlay.TEX_PANEL, sx, sy, 20, 40, 16, 16, 256.0F, 128.0F);
                if (pIdx == hoveredPlayerIdx || partner == hoveredPlayerIdx) {
                    Slot partnerSlot = findSlotByPlayerIndex(mc, slots, partner);
                    if (partnerSlot != null) {
                        int px = guiLeft + partnerSlot.xDisplayPosition + 8;
                        int py = guiTop + partnerSlot.yDisplayPosition + 8;
                        draw2DLine(sx + 8, sy + 8, px, py, 0.20F, 1.0F, 0.55F, 0.90F, 2.0F);
                    }
                }
            }
        }

        if (dragStartPlayerSlot >= 0) {
            Slot startSlot = findSlotByPlayerIndex(mc, slots, dragStartPlayerSlot);
            if (startSlot != null) {
                int ax = guiLeft + startSlot.xDisplayPosition + 8;
                int ay = guiTop + startSlot.yDisplayPosition + 8;
                draw2DLine(ax, ay, event.mouseX, event.mouseY, 0.30F, 0.85F, 1.0F, 0.95F, 2.2F);
            }
        }

        GlStateManager.enableDepth();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    @SubscribeEvent
    public void onKeyboardInputPre(GuiScreenEvent.KeyboardInputEvent.Pre event) {
        if (!config.enabled || !config.slotLockEnabled) return;
        if (!(event.gui instanceof GuiContainer)) return;
        if (InventoryOverlay.isSearchFocused()) return;

        GuiContainer gui = (GuiContainer) event.gui;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || gui.inventorySlots == null) return;

        int keyCode = Keyboard.getEventKey();
        boolean pressed = Keyboard.getEventKeyState();

        int mouseX = Mouse.getX() * gui.width / Math.max(1, mc.displayWidth);
        int mouseY = gui.height - Mouse.getY() * gui.height / Math.max(1, mc.displayHeight) - 1;
        int[] bounds = InventoryOverlay.getContainerBounds(gui);
        Slot hovered = findHoveredSlot(gui, bounds[0], bounds[1], mouseX, mouseY);
        int pIdx = getPlayerSlotIndex(mc, hovered);

        if (keyCode == Keyboard.KEY_L) {
            if (pressed) {
                if (dragStartPlayerSlot < 0 && pIdx >= 0) {
                    dragStartPlayerSlot = pIdx;
                    event.setCanceled(true);
                }
            } else if (dragStartPlayerSlot >= 0) {
                int endIdx = pIdx;
                if (endIdx < 0 || endIdx == dragStartPlayerSlot) {
                    boolean locked = config.toggleLockedSlot(dragStartPlayerSlot);
                    mc.thePlayer.playSound("random.click", 0.45F, locked ? 1.25F : 0.85F);
                } else {
                    boolean validPair = (dragStartPlayerSlot <= 8 && endIdx >= 9)
                            || (dragStartPlayerSlot >= 9 && endIdx <= 8);
                    if (validPair) {
                        int hotbar = Math.min(dragStartPlayerSlot, endIdx);
                        int inv = Math.max(dragStartPlayerSlot, endIdx);
                        if (config.getBoundPartner(inv) == hotbar) {
                            config.unbindSlot(inv);
                            CompassTracker.sendChat(EnumChatFormatting.YELLOW + "Unbound inventory slot from hotbar #" + (hotbar + 1) + ".");
                        } else {
                            config.bindSlots(inv, hotbar);
                            CompassTracker.sendChat(EnumChatFormatting.GREEN + "Bound slot to hotbar #" + (hotbar + 1)
                                    + EnumChatFormatting.GRAY + " (Shift-Click in inventory to swap)");
                        }
                        mc.thePlayer.playSound("random.orb", 0.5F, 1.3F);
                    }
                }
                dragStartPlayerSlot = -1;
                event.setCanceled(true);
            }
            return;
        }

        if (!pressed) return;

        if (keyCode == mc.gameSettings.keyBindDrop.getKeyCode()) {
            if (pIdx >= 0 && config.isSlotLocked(pIdx)) {
                warnLocked(mc);
                event.setCanceled(true);
                return;
            }
        }

        if (keyCode >= Keyboard.KEY_1 && keyCode <= Keyboard.KEY_9) {
            int hotbarNum = keyCode - Keyboard.KEY_1;
            if (config.isSlotLocked(hotbarNum) || (pIdx >= 0 && config.isSlotLocked(pIdx))) {
                if ((gui instanceof GuiInventory) || config.slotLockInMenus) {
                    warnLocked(mc);
                    event.setCanceled(true);
                }
            }
        }
    }

    @SubscribeEvent
    public void onMouseInputPre(GuiScreenEvent.MouseInputEvent.Pre event) {
        if (!config.enabled || !config.slotLockEnabled) return;
        if (!(event.gui instanceof GuiContainer)) return;
        if (!Mouse.getEventButtonState()) return;

        int btn = Mouse.getEventButton();
        if (btn != 0 && btn != 1 && btn != 2) return;

        GuiContainer gui = (GuiContainer) event.gui;
        if (!(gui instanceof GuiInventory) && (!config.slotLockInMenus || InventoryOverlay.isCustomStorageOverlay(gui))) return;

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || gui.inventorySlots == null) return;

        int mouseX = Mouse.getEventX() * gui.width / Math.max(1, mc.displayWidth);
        int mouseY = gui.height - Mouse.getEventY() * gui.height / Math.max(1, mc.displayHeight) - 1;
        int[] bounds = InventoryOverlay.getContainerBounds(gui);
        Slot hovered = findHoveredSlot(gui, bounds[0], bounds[1], mouseX, mouseY);
        int pIdx = getPlayerSlotIndex(mc, hovered);
        if (pIdx < 0) return;

        // 1. 1-Tap Mobile Lock Mode: Tapping ANY slot toggles lock directly!
        if (lockModeActive && btn == 0) {
            boolean locked = config.toggleLockedSlot(pIdx);
            mc.thePlayer.playSound("random.click", 0.5F, locked ? 1.3F : 0.85F);
            event.setCanceled(true);
            return;
        }

        boolean shiftHeld = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT);

        // 2. Shift-Click Bound Slot Swap inside Inventory
        if (btn == 0 && shiftHeld && (gui instanceof GuiInventory)) {
            int partner = config.getBoundPartner(pIdx);
            if (partner >= 0) {
                int invIdx = Math.max(pIdx, partner);
                int hotbarIdx = Math.min(pIdx, partner);
                Slot invSlot = findSlotByPlayerIndex(mc, gui.inventorySlots.inventorySlots, invIdx);
                if (invSlot != null && hotbarIdx >= 0 && hotbarIdx <= 8) {
                    mc.playerController.windowClick(gui.inventorySlots.windowId, invSlot.slotNumber, hotbarIdx, 2, mc.thePlayer);
                    mc.thePlayer.playSound("random.click", 0.35F, 1.4F);
                    event.setCanceled(true);
                    return;
                }
            }
        }

        // 3. Block picking up / moving locked slot
        if (config.isSlotLocked(pIdx)) {
            warnLocked(mc);
            event.setCanceled(true);
        }
    }

    private void warnLocked(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (now - lastWarnMs > 400L) {
            lastWarnMs = now;
            if (mc.thePlayer != null) mc.thePlayer.playSound("note.bass", 0.5F, 0.7F);
        }
    }

    private static Slot findHoveredSlot(GuiContainer gui, int guiLeft, int guiTop, int mx, int my) {
        if (gui.inventorySlots == null) return null;
        List<Slot> slots = gui.inventorySlots.inventorySlots;
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            int sx = guiLeft + s.xDisplayPosition;
            int sy = guiTop + s.yDisplayPosition;
            if (mx >= sx - 1 && mx < sx + 17 && my >= sy - 1 && my < sy + 17) return s;
        }
        return null;
    }

    private static Slot findSlotByPlayerIndex(Minecraft mc, List<Slot> slots, int targetIdx) {
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            if (getPlayerSlotIndex(mc, s) == targetIdx) return s;
        }
        return null;
    }

    private static int getPlayerSlotIndex(Minecraft mc, Slot slot) {
        if (slot == null || mc.thePlayer == null) return -1;
        if (slot.inventory != mc.thePlayer.inventory) return -1;
        int idx = slot.getSlotIndex();
        return (idx >= 0 && idx < 36) ? idx : -1;
    }

    private static void draw2DLine(int x1, int y1, int x2, int y2, float r, float g, float b, float a, float width) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GL11.glLineWidth(width);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        wr.pos(x1, y1, 0.0).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, 0.0).color(r, g, b, a).endVertex();
        tess.draw();
        GL11.glLineWidth(1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
    }
}
