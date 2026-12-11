package com.mcqueen.mod;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.EnumChatFormatting;

import java.io.IOException;

public class McQueenGui extends GuiScreen {

    private final McQueenConfig config;
    private final CompassTracker tracker;

    public McQueenGui(McQueenConfig config, CompassTracker tracker) {
        this.config = config;
        this.tracker = tracker;
    }

    @Override
    public void initGui() {
        this.buttonList.clear();

        int cx = this.width / 2;
        int topY = Math.max(46, this.height / 2 - 86);
        int leftX = cx - 155;
        int rightX = cx + 5;
        int bw = 150;
        int bh = 20;

        this.buttonList.add(new GuiButton(1, leftX, topY, bw, bh, labelToggle("Beacon Beam", config.beaconsEnabled)));
        this.buttonList.add(new GuiButton(2, rightX, topY, bw, bh, "Color: " + EnumChatFormatting.AQUA + config.getColorName()));

        this.buttonList.add(new GuiButton(3, leftX, topY + 26, bw, bh,
                "Mode: " + EnumChatFormatting.YELLOW + (config.twoClickMode ? "2-Click" : "1-Click Direct")));
        this.buttonList.add(new GuiButton(4, rightX, topY + 26, bw, bh, labelToggle("Auto-Hide Near", config.autoHideNear)));

        this.buttonList.add(new GuiButton(5, leftX, topY + 52, bw, bh, labelToggle("20s Timer HUD", config.timerHudEnabled)));
        this.buttonList.add(new GuiButton(6, rightX, topY + 52, bw, bh, EnumChatFormatting.GOLD + "Move Timer HUD"));

        this.buttonList.add(new GuiButton(7, leftX, topY + 78, bw, bh, labelToggle("Nucleus Beacon", config.nucleusEnabled)));
        this.buttonList.add(new GuiButton(8, rightX, topY + 78, bw, bh, labelToggle("Packet Debug", config.debugMode)));

        this.buttonList.add(new GuiButton(9, leftX, topY + 108, bw, bh, EnumChatFormatting.GREEN + "Spawn Test Beacon"));
        this.buttonList.add(new GuiButton(10, rightX, topY + 108, bw, bh, EnumChatFormatting.RED + "Clear All Beacons"));

        this.buttonList.add(new GuiButton(11, cx - 75, topY + 136, 150, bh, "Save & Close"));
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        switch (button.id) {
            case 1:
                config.beaconsEnabled = !config.beaconsEnabled;
                config.save();
                initGui();
                break;
            case 2:
                config.cycleColor();
                initGui();
                break;
            case 3:
                config.twoClickMode = !config.twoClickMode;
                config.save();
                initGui();
                break;
            case 4:
                config.autoHideNear = !config.autoHideNear;
                config.save();
                initGui();
                break;
            case 5:
                config.timerHudEnabled = !config.timerHudEnabled;
                config.save();
                initGui();
                break;
            case 6:
                this.mc.displayGuiScreen(new TimerMoveGui(this, config));
                break;
            case 7:
                config.nucleusEnabled = !config.nucleusEnabled;
                config.save();
                initGui();
                break;
            case 8:
                config.debugMode = !config.debugMode;
                config.save();
                initGui();
                break;
            case 9:
                tracker.spawnTestBeacon();
                this.mc.displayGuiScreen(null);
                break;
            case 10:
                tracker.clearAll(true);
                this.mc.displayGuiScreen(null);
                break;
            case 11:
                config.save();
                this.mc.displayGuiScreen(null);
                break;
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        int cx = this.width / 2;
        int topY = Math.max(46, this.height / 2 - 86);

        drawRect(cx - 170, topY - 40, cx + 170, topY + 168, 0xCC11131A);
        drawRect(cx - 170, topY - 40, cx + 170, topY - 38, 0xFF00E5FF);

        drawCenteredString(this.fontRendererObj,
                EnumChatFormatting.AQUA + "" + EnumChatFormatting.BOLD + "McQueen's mod [Fakepixel]",
                cx, topY - 30, 0xFFFFFF);
        drawCenteredString(this.fontRendererObj,
                EnumChatFormatting.GRAY + "by LightningMcQueen & AbyssEclipse",
                cx, topY - 17, 0xAAAAAA);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static String labelToggle(String name, boolean value) {
        return name + ": " + (value ? EnumChatFormatting.GREEN + "ON" : EnumChatFormatting.RED + "OFF");
    }

    public static class TimerMoveGui extends GuiScreen {
        private final GuiScreen parent;
        private final McQueenConfig config;
        private boolean dragging = false;
        private int dragOffsetX = 0;
        private int dragOffsetY = 0;

        public TimerMoveGui(GuiScreen parent, McQueenConfig config) {
            this.parent = parent;
            this.config = config;
        }

        @Override
        public void initGui() {
            this.buttonList.clear();
            int cx = this.width / 2;
            int by = this.height - 62;

            this.buttonList.add(new GuiButton(1, cx - 22, by - 24, 44, 20, "Up"));
            this.buttonList.add(new GuiButton(2, cx - 22, by, 44, 20, "Down"));
            this.buttonList.add(new GuiButton(3, cx - 72, by, 46, 20, "Left"));
            this.buttonList.add(new GuiButton(4, cx + 26, by, 46, 20, "Right"));

            this.buttonList.add(new GuiButton(5, cx - 80, by + 26, 76, 20, "Reset Pos"));
            this.buttonList.add(new GuiButton(6, cx + 4, by + 26, 76, 20, EnumChatFormatting.GREEN + "Save & Back"));
        }

        @Override
        protected void actionPerformed(GuiButton button) throws IOException {
            int step = 8;
            if (button.id == 1) config.timerY -= step;
            else if (button.id == 2) config.timerY += step;
            else if (button.id == 3) config.timerX -= step;
            else if (button.id == 4) config.timerX += step;
            else if (button.id == 5) {
                config.timerX = 10;
                config.timerY = 10;
            } else if (button.id == 6) {
                config.save();
                this.mc.displayGuiScreen(parent);
                return;
            }
            clampTimerPos();
            config.save();
        }

        @Override
        protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
            super.mouseClicked(mouseX, mouseY, mouseButton);
            if (mouseButton == 0) {
                String preview = "Compass: 14.5s";
                int w = this.fontRendererObj.getStringWidth(preview);
                if (mouseX >= config.timerX - 8 && mouseX <= config.timerX + w + 8
                        && mouseY >= config.timerY - 6 && mouseY <= config.timerY + 16) {
                    dragging = true;
                    dragOffsetX = mouseX - config.timerX;
                    dragOffsetY = mouseY - config.timerY;
                }
            }
        }

        @Override
        protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
            if (dragging) {
                config.timerX = mouseX - dragOffsetX;
                config.timerY = mouseY - dragOffsetY;
                clampTimerPos();
            }
        }

        @Override
        protected void mouseReleased(int mouseX, int mouseY, int state) {
            super.mouseReleased(mouseX, mouseY, state);
            if (dragging) {
                dragging = false;
                config.save();
            }
        }

        private void clampTimerPos() {
            ScaledResolution sr = new ScaledResolution(this.mc);
            config.timerX = Math.max(4, Math.min(config.timerX, sr.getScaledWidth() - 70));
            config.timerY = Math.max(4, Math.min(config.timerY, sr.getScaledHeight() - 16));
        }

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            drawRect(0, 0, this.width, this.height, 0x55000000);
            drawCenteredString(this.fontRendererObj,
                    EnumChatFormatting.AQUA + "Drag the Timer box anywhere (or tap buttons below)",
                    this.width / 2, 16, 0xFFFFFF);
            drawCenteredString(this.fontRendererObj,
                    EnumChatFormatting.GRAY + "Position: X=" + config.timerX + " Y=" + config.timerY,
                    this.width / 2, 28, 0xCCCCCC);

            String sample = EnumChatFormatting.AQUA + "Compass: " + EnumChatFormatting.YELLOW + "14.5s";
            BeaconRenderer.drawTimerBox(this.fontRendererObj, config.timerX, config.timerY, sample);

            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
