package dev.fourwinds.roads;

import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

/**
 * Where the answers of a settings change go: the chat of whoever typed {@code /fourwinds config}, or the settings
 * screen. The screen at the title screen has no server; the structures roads lead to cannot be listed there.
 */
interface Reply {
    /** A change made, or a list asked for; {@code broadcast} also tells the other operators, as the game's commands do. */
    void ok(Component text,boolean broadcast);

    /** A change refused. */
    void fail(Component text);

    /** Who made the change, for the log. */
    String name();

    /** The server of the open world, or null at the title screen. */
    MinecraftServer server();

    static Reply of(CommandSourceStack source) {
        return new Reply() {
            @Override public void ok(Component text,boolean broadcast) { ToolApi.reply(source,text,broadcast); }
            @Override public void fail(Component text) { ToolApi.fail(source,text); }
            @Override public String name() { return source.getTextName(); }
            @Override public MinecraftServer server() { return source.getServer(); }
        };
    }

    /** Answers kept by the screen: no chat to write to. */
    static Reply to(String name,MinecraftServer server,Consumer<Component> lines) {
        return new Reply() {
            @Override public void ok(Component text,boolean broadcast) { lines.accept(text); }
            @Override public void fail(Component text) { lines.accept(text); }
            @Override public String name() { return name; }
            @Override public MinecraftServer server() { return server; }
        };
    }
}
