package dev.fourwinds.roads;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.ToolType;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.world.BlockEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.event.server.FMLServerStartedEvent;
import net.minecraftforge.fml.event.server.FMLServerStoppedEvent;
import net.minecraftforge.fml.server.ServerLifecycleHooks;

/** The rammers' side of Forge 1.16.5: registering, the server's events, and asking the claim mods. */
final class ToolLoader {
    /** What {@link #place} did. */
    static final int PLACED = 0, NOT_SET = 1, REFUSED = 2;
    private static final Map<String,GameRules.Key<GameRules.BooleanValue>> RULES = new HashMap<>();

    private ToolLoader() {}

    static void register(IEventBus modBus) {
        RoadTools.init();
        ToolApi.tab = new CreativeModeTab(FourWinds.ID) {
            @Override public ItemStack makeIcon() { return new ItemStack(RoadTools.rammer(RoadGrade.ROAD)); }
            @Override public void fillItemList(NonNullList<ItemStack> items) { ToolApi.fillTab(items); }
        };
        modBus.addGenericListener(Block.class, (RegistryEvent.Register<Block> event) -> RoadTools.register(RoadApi.BLOCK,
                (name, value) -> event.getRegistry().register(((Block)value).setRegistryName(FourWinds.id(name)))));
        modBus.addGenericListener(Item.class, (RegistryEvent.Register<Item> event) -> RoadTools.register(ToolApi.ITEM,
                (name, value) -> event.getRegistry().register(((Item)value).setRegistryName(FourWinds.id(name)))));
        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) RoadTools.serverTick(ServerLifecycleHooks.getCurrentServer());
        });
        bus.addListener((RegisterCommandsEvent event) -> RammerSwitch.register(event.getDispatcher()));
        bus.addListener((FMLServerStartedEvent event) -> RoadTools.serverStarted(event.getServer()));
        bus.addListener((FMLServerStoppedEvent event) -> RoadTools.serverStopped());
    }

    /** Earth roads dig as earth does, by shovel; paved ones need a pickaxe, as stone does. */
    static BlockBehaviour.Properties roadProperties(boolean stoneColour, float strength, boolean paved) {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of(paved ? Material.STONE : Material.DIRT,
                stoneColour ? MaterialColor.STONE : MaterialColor.DIRT).strength(strength)
                .sound(paved ? SoundType.STONE : SoundType.GRAVEL).harvestTool(paved ? ToolType.PICKAXE : ToolType.SHOVEL)
                .harvestLevel(0);
        return paved ? properties.requiresCorrectToolForDrops() : properties;
    }

    /** Forge makes {@code GameRules.register} public; the boolean rule's factory is still private. */
    @SuppressWarnings("unchecked")
    static void gameRule(String name, boolean value) {
        try {
            Method create = ObfuscationReflectionHelper.findMethod(GameRules.BooleanValue.class, "func_223568_b", boolean.class);
            GameRules.Type<GameRules.BooleanValue> type = (GameRules.Type<GameRules.BooleanValue>)create.invoke(null, value);
            RULES.put(name, GameRules.register(name, GameRules.Category.MISC, type));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Four Winds Roadworks: cannot make the game rule " + name, e);
        }
    }

    static boolean gameRuleOn(ServerLevel level, String name) { return level.getGameRules().getBoolean(RULES.get(name)); }

    /** The player may break this block by hand here: Forge's {@code BreakEvent}, which claim mods cancel. */
    static boolean mayBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player));
    }

    /** Sets a block as the player placing it would: an {@code EntityPlaceEvent}; a cancelled one puts the old block back. */
    static int place(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, int flags) {
        // What is there is asked as a break first, as on Fabric: a claim mod may guard only placings into air (Open Parties
        // and Claims does), and the road replaces the ground.
        BlockState was = level.getBlockState(pos);
        if (!was.isAir() && !mayBreak(level, player, pos, was)) return REFUSED;
        BlockSnapshot before = BlockSnapshot.create(level.dimension(), level, pos, flags);
        if (!level.setBlock(pos, state, flags)) return NOT_SET;
        if (ForgeEventFactory.onBlockPlace(player, before, Direction.UP)) {
            before.restore(true, false);
            return REFUSED;
        }
        return PLACED;
    }

    // ---- for RammerCheck -------------------------------------------------------------------------------------

    static boolean modLoaded(String id) { return ModList.get().isLoaded(id); }

    /** Counts the walker's breaks and placings, and refuses a placing where {@code claimed} says so. */
    static void watch(ServerPlayer walker, Runnable onBreak, Runnable onPlace, Predicate<BlockPos> claimed) {
        MinecraftForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> { if (event.getPlayer() == walker) onBreak.run(); });
        MinecraftForge.EVENT_BUS.addListener((BlockEvent.EntityPlaceEvent event) -> {
            if (event.getEntity() != walker) return;
            onPlace.run();
            if (claimed.test(event.getPos())) event.setCanceled(true);
        });
    }
}
