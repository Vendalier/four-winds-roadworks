package dev.fourwinds.roads.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * The key that opens the settings screen in a world. It has no key until the player sets one under Controls, so it
 * takes none from other mods; the mods list (and Mod Menu on Fabric) opens the screen too. On 26.x a key belongs to a
 * category each loader registers its own way, so the loader makes the key with {@link #create}.
 */
public final class SettingsKeys {
    public static final Identifier CATEGORY=Identifier.fromNamespaceAndPath("fourwindsroadworks","settings");
    private static KeyMapping open;

    private SettingsKeys() {}

    public static KeyMapping create(KeyMapping.Category category) {
        // SDL and GLFW use different codes for an unbound key.
        return open=new KeyMapping("key.fourwindsroadworks.settings",InputConstants.UNKNOWN.getValue(),category);
    }

    /** Called once a client tick by the mod loader's tick event. */
    public static void tick() {
        Minecraft mc=Minecraft.getInstance();
        if (open!=null) while (open.consumeClick()) if (SettingsGui.current(mc)==null && mc.level!=null) SettingsGui.show(mc,SettingsCore.open(null));
        if (!SettingsTest.MODE.isEmpty()) SettingsTest.tick(mc);
    }
}
