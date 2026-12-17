package dev.fourwinds.roads;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.ServerLevelData;

/**
 * Which of the two generators builds the roads of a 1.16.5 world. A world made with 0.6.1 or older keeps the four
 * roads it has: the road network would cross and cut them. A new world gets the network. The choice is made once,
 * when the Overworld is first opened with this version, and kept in the world's data as
 * {@code data/fourwindsroadworks_generator.dat}.
 */
public final class Generation116 {
    private static final String NAME = FourWinds.ID + "_generator";
    private static final Logger LOG = LoggerFactory.getLogger("Four Winds Roadworks");
    private static volatile MinecraftServer server;
    private static volatile boolean classic;

    private Generation116() {}

    private static final class Choice extends SavedData {
        boolean classic;
        Choice() { super(NAME); }
        @Override public void load(CompoundTag tag) { classic = tag.getBoolean("classic"); }
        @Override public CompoundTag save(CompoundTag tag) { tag.putBoolean("classic", classic); return tag; }
    }

    /** The Overworld was opened. Its data says whether it is new: the game has not yet looked for its spawn point. */
    public static void opened(ServerLevel overworld) {
        RoadGame.attach(overworld.getServer());
        var storage = overworld.getDataStorage();
        var choice = storage.get(Choice::new, NAME);
        if (choice == null) {
            choice = new Choice();
            choice.classic = !(overworld.getLevelData() instanceof ServerLevelData data) || data.isInitialized();
            choice.setDirty();
            storage.set(choice);
        }
        classic = choice.classic;
        server = overworld.getServer();
        LOG.info(classic ? "This world keeps the four roads of 0.6.1 and older" : "This world gets the road network");
    }

    /** True for a world that keeps the roads of 0.6.1 and older. */
    public static boolean classic(ServerLevel level) { return level.getServer() != server || classic; }
}
