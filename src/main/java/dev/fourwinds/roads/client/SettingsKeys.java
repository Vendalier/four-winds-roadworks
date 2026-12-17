package dev.fourwinds.roads.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * The key that opens the settings screen in a world. It has no key until the player sets one under Controls, so it
 * takes none from other mods; the mods list (and Mod Menu on Fabric) opens the screen too.
 */
public final class SettingsKeys {
    public static final KeyMapping OPEN=new KeyMapping("key.fourwindsroadworks.settings",-1,"key.categories.fourwindsroadworks");

    private SettingsKeys() {}

    /** Called once a client tick by the mod loader's tick event. */
    public static void tick() {
        Minecraft mc=Minecraft.getInstance();
        while (OPEN.consumeClick()) if (SettingsGui.current(mc)==null && mc.level!=null) SettingsGui.show(mc,SettingsCore.open(null));
        if (!SettingsTest.MODE.isEmpty()) SettingsTest.tick(mc);
    }
}
