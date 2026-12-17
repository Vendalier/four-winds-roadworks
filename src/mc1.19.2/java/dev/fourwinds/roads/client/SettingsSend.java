package dev.fourwinds.roads.client;

import net.minecraft.client.Minecraft;

/** Sends a command to the server as if typed in the chat: on 1.19.2 a command packet, unsigned (it has no message). */
final class SettingsSend {
    private SettingsSend() {}

    static void command(Minecraft mc,String command) { mc.player.commandUnsigned(command); }
}
