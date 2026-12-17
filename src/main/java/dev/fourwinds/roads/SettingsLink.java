package dev.fourwinds.roads;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the settings screen (in the client package) may call: the sheet of the settings and the changes it makes. On a
 * dedicated server the screen sends the same changes as commands ({@link #COMMAND}) and reads the sheet through their
 * suggestions; in a single player world and at the title screen it calls these directly.
 */
public final class SettingsLink {
    /** The command the screen's lines follow, without its slash. */
    public static final String COMMAND="fourwinds config ";
    /** The argument of {@code sheet} that asks for the sheet. */
    public static final String SHEET_ASK=RoadConfigCommand.SHEET_ASK;

    private SettingsLink() {}

    /**
     * The sheet of the open world's settings, or of the file new worlds start with when {@code server} is null. Call it
     * on the server's thread.
     */
    public static String sheet(MinecraftServer server) {
        return SettingsSheet.write(Reply.to("",server,line -> {}));
    }

    /**
     * Makes the changes of the screen, each a line in the words of {@code /fourwinds config}: in the open world, on the
     * server's thread, with the answers in the player's chat as if typed; at the title screen ({@code server} null), in
     * the file new worlds start with.
     */
    public static void run(MinecraftServer server,UUID player,List<String> lines) {
        ServerPlayer who=server==null || player==null?null:server.getPlayerList().getPlayer(player);
        Reply out=who!=null?Reply.of(who.createCommandSourceStack())
                :Reply.to("the settings screen",server,line -> RoadConfig.info("Settings: "+line.getString()));
        for (String line:lines) RoadConfigCommand.line(out,line);
    }

    /** Writes a line in the game's log under the mod's name. */
    public static void log(String message) { RoadConfig.info(message); }

    /** The settings the create-world screen chose for the next world made in this game; null for none. */
    public static void forNewWorld(Map<String,String> texts) { WorldSettings.forNewWorld(texts); }

    /** What {@link #forNewWorld} chose and no world has taken yet; null for none. */
    public static Map<String,String> chosenForNewWorld() { return WorldSettings.forNewWorld(); }
}
