package dev.fourwinds.roads.client;

import net.minecraft.client.Minecraft;

/** Sends a command to the server as if typed in the chat: on 1.18.2 a chat line that starts with a slash. */
final class SettingsSend {
    private SettingsSend() {}

    static void command(Minecraft mc,String command) { mc.player.chat("/"+command); }
}
