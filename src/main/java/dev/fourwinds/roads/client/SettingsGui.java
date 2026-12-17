package dev.fourwinds.roads.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The screen the game shows: kept by {@code Minecraft} up to 26.1.2, by {@code Minecraft.gui} from 26.2 on. */
public final class SettingsGui {
    private SettingsGui() {}

    static void openFolder(java.nio.file.Path folder) { net.minecraft.Util.getPlatform().openFile(folder.toFile()); }

    public static Screen current(Minecraft mc) { return mc.screen; }
    public static void show(Minecraft mc,Screen screen) { mc.setScreen(screen); }
}
