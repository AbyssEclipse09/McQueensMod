package com.mcqueen.mod;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.network.play.server.S05PacketSpawnPosition;
import net.minecraft.util.BlockPos;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

@Mod(
        modid = McQueensMod.MOD_ID,
        name = "McQueen's mod [Fakepixel]",
        version = "1.0",
        useMetadata = true
)
public class McQueensMod {
    public static final String MOD_ID = "mcqueensmod";

    public static McQueenConfig config;
    public static CompassTracker tracker;
    private static GuiScreen pendingGui = null;

    public static void openGui(GuiScreen gui) {
        pendingGui = gui;
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        config = new McQueenConfig();
        config.load();

        tracker = new CompassTracker(config);
        BeaconRenderer renderer = new BeaconRenderer(config, tracker);

        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(tracker);
        MinecraftForge.EVENT_BUS.register(renderer);
        ClientCommandHandler.instance.registerCommand(new MqCommand(config, tracker));
    }

    @SubscribeEvent
    public void onServerConnect(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        if (event.manager == null || event.manager.channel() == null) return;
        ChannelPipeline pipeline = event.manager.channel().pipeline();
        if (pipeline.get("mcqueen_compass_listener") == null) {
            pipeline.addBefore("packet_handler", "mcqueen_compass_listener", new SpawnPacketHandler(tracker));
        }
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();

        if (pendingGui != null) {
            GuiScreen guiToOpen = pendingGui;
            pendingGui = null;
            mc.displayGuiScreen(guiToOpen);
        }

        if (tracker != null) {
            tracker.onClientTick(mc);
        }
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (tracker != null) {
            tracker.onWorldUnload();
        }
    }

    private static class SpawnPacketHandler extends ChannelInboundHandlerAdapter {
        private final CompassTracker tracker;

        public SpawnPacketHandler(CompassTracker tracker) {
            this.tracker = tracker;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            try {
                if (msg instanceof S05PacketSpawnPosition) {
                    S05PacketSpawnPosition packet = (S05PacketSpawnPosition) msg;
                    final BlockPos pos = packet.getSpawnPos();
                    if (pos != null) {
                        Minecraft mc = Minecraft.getMinecraft();
                        if (mc != null) {
                            mc.addScheduledTask(new Runnable() {
                                @Override
                                public void run() {
                                    tracker.onSpawnPacket(pos.getX(), pos.getY(), pos.getZ(), "Packet");
                                }
                            });
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            super.channelRead(ctx, msg);
        }
    }
}
