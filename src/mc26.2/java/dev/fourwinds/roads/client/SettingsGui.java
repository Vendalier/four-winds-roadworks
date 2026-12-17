package dev.fourwinds.roads.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The screen the game shows: kept by {@code Minecraft} up to 26.1.2, by {@code Minecraft.gui} from 26.2 on. */
public final class SettingsGui {
    private SettingsGui() {}

    static void openFolder(java.nio.file.Path folder) { net.minecraft.util.Util.getPlatform().openPath(folder); }

    public static Screen current(Minecraft mc) { return mc.gui.screen(); }
    public static void show(Minecraft mc,Screen screen) { mc.gui.setScreen(screen); }
    /** The picture of the game, for the screenshots of the unattended checks. */
    static RenderTarget target(Minecraft mc) { return mc.gameRenderer.mainRenderTarget(); }
}
