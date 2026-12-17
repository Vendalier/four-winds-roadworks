package dev.fourwinds.roads.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;

/** The settings screen on Fabric: the key (unbound until the player sets one) and, with Mod Menu, its Config button. */
public final class SettingsFabric implements ClientModInitializer {
    @Override public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(SettingsKeys.OPEN);
        ClientTickEvents.END_CLIENT_TICK.register(client -> SettingsKeys.tick());
    }
}
