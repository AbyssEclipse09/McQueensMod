package com.mcqueen.mod;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.S05PacketSpawnPosition;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumChatFormatting;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;

@Mod(
        modid = McQueensMod.MODID,
        name = McQueensMod.NAME,
        version = McQueensMod.VERSION,
        clientSideOnly = true
)
public class McQueensMod {

    public static final String MODID = "mcqueensmod";
    public static final String NAME = "McQueen's mod [Fakepixel]";
    public static final String VERSION = "6.0";

    public static class NpcWaypoint {
        public final String name;
        public final String island;
        public final int x, y, z;

        public NpcWaypoint(String name, String island, int x, int y, int z) {
            this.name = name;
            this.island = island;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final String PIPELINE_HANDLER_NAME = "mcqueen_spawn_handler";

    public static boolean openGuiNextTick = false;
    public static boolean openInvEditorNextTick = false;
    public static boolean openCustomizerNextTick = false;
    public static RecipeDatabase.RecipeEntry pendingRecipeToOpen = null;
    public static boolean pendingRecipeUsesMode = false;
    public static NpcWaypoint activeNpcWaypoint = null;

    private McQueenConfig config;
    private CrystalState crystalState;
    private CompassTracker tracker;
    private HollowsUtilities utilities;
    private RouteManager routeManager;
    private RecipeDatabase recipeDb;
    private InventoryOverlay inventoryOverlay;
    private SlotLockManager slotLockManager;
    private ItemCustomizer itemCustomizer;
    private BeaconRenderer beaconRenderer;
    private HudRenderer hudRenderer;

    public static void setNpcWaypoint(String name, String island, int x, int y, int z) {
        activeNpcWaypoint = new NpcWaypoint(name, island, x, y, z);
        CompassTracker.sendChat(EnumChatFormatting.GREEN + "NPC Waypoint set: " + EnumChatFormatting.AQUA + name
                + EnumChatFormatting.GRAY + " (" + island + " @ " + x + ", " + y + ", " + z + ")");
    }

    public static void clearNpcWaypoint(boolean arrived) {
        if (activeNpcWaypoint != null) {
            if (arrived) {
                CompassTracker.sendChat(EnumChatFormatting.GREEN + "Arrived at NPC: " + EnumChatFormatting.AQUA + activeNpcWaypoint.name);
            }
            activeNpcWaypoint = null;
        }
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        IconLibrary.init();
        config = new McQueenConfig();
        crystalState = new CrystalState();
        tracker = new CompassTracker(config, crystalState);
        utilities = new HollowsUtilities(config, crystalState, tracker);
        routeManager = new RouteManager(config, crystalState);
        recipeDb = new RecipeDatabase();
        inventoryOverlay = new InventoryOverlay(config, recipeDb);
        slotLockManager = new SlotLockManager(config);
        itemCustomizer = new ItemCustomizer(config, recipeDb);
        beaconRenderer = new BeaconRenderer(config, crystalState, tracker, utilities, routeManager);
        hudRenderer = new HudRenderer(config, crystalState, tracker, utilities, routeManager, recipeDb);

        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(tracker);
        MinecraftForge.EVENT_BUS.register(utilities);
        MinecraftForge.EVENT_BUS.register(beaconRenderer);
        MinecraftForge.EVENT_BUS.register(hudRenderer);
        MinecraftForge.EVENT_BUS.register(inventoryOverlay);
        MinecraftForge.EVENT_BUS.register(slotLockManager);
        MinecraftForge.EVENT_BUS.register(itemCustomizer);

        ClientCommandHandler.instance.registerCommand(
                new MqCommand(config, tracker, routeManager, recipeDb, slotLockManager)
        );
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return;

        if (openGuiNextTick) {
            openGuiNextTick = false;
            mc.displayGuiScreen(new McQueenGui(config, tracker, routeManager, recipeDb));
        } else if (openInvEditorNextTick) {
            openInvEditorNextTick = false;
            mc.displayGuiScreen(new InvButtonEditorGui(null, config, recipeDb));
        } else if (openCustomizerNextTick) {
            openCustomizerNextTick = false;
            ItemStack held = (mc.thePlayer != null) ? mc.thePlayer.getHeldItem() : null;
            mc.displayGuiScreen(new ItemCustomizer.CustomizerGui(null, config, recipeDb, held));
        } else if (pendingRecipeToOpen != null) {
            RecipeDatabase.RecipeEntry target = pendingRecipeToOpen;
            boolean uses = pendingRecipeUsesMode;
            pendingRecipeToOpen = null;
            pendingRecipeUsesMode = false;
            mc.displayGuiScreen(new RecipePopupGui(null, config, recipeDb, target, uses));
        }

        if (mc.theWorld == null || mc.thePlayer == null) return;

        ensurePacketHandler(mc);
        tracker.onClientTick(mc);
        utilities.onClientTick(mc);
        routeManager.onClientTick(mc);
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (event.world != null && event.world.isRemote) {
            tracker.onWorldUnload();
            utilities.onWorldUnload();
            routeManager.onWorldUnload();
        }
    }

    @SubscribeEvent
    public void onConnected(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        if (event.manager != null) injectPipeline(event.manager);
    }

    private void ensurePacketHandler(Minecraft mc) {
        if (mc.getNetHandler() == null) return;
        NetworkManager nm = mc.getNetHandler().getNetworkManager();
        if (nm != null) injectPipeline(nm);
    }

    private void injectPipeline(NetworkManager manager) {
        try {
            if (manager.channel() == null) return;
            ChannelPipeline pipeline = manager.channel().pipeline();
            if (pipeline == null || pipeline.get(PIPELINE_HANDLER_NAME) != null) return;
            if (pipeline.get("packet_handler") != null) {
                pipeline.addBefore("packet_handler", PIPELINE_HANDLER_NAME, new SpawnPacketHandler(tracker));
            }
        } catch (Throwable ignored) {}
    }

    private static class SpawnPacketHandler extends ChannelInboundHandlerAdapter {
        private final CompassTracker tracker;
        SpawnPacketHandler(CompassTracker tracker) { this.tracker = tracker; }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            if (msg instanceof S05PacketSpawnPosition) {
                final BlockPos pos = ((S05PacketSpawnPosition) msg).getSpawnPos();
                if (pos != null) {
                    Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                        @Override
                        public void run() {
                            tracker.onSpawnPacket(pos.getX(), pos.getY(), pos.getZ(), "S05Packet");
                        }
                    });
                }
            }
            super.channelRead(ctx, msg);
        }
    }
}
