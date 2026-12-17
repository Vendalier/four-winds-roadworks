package dev.fourwinds.roads.client;

import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** The settings screen on Forge: the Config button of the mods list, and the key. Called on the client only. */
public final class SettingsEvents {
    private SettingsEvents() {}

    public static void register(FMLJavaModLoadingContext context) {
        context.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> SettingsCore.open(parent)));
        var key = SettingsKeys.create(KeyMapping.Category.register(SettingsKeys.CATEGORY));
        RegisterKeyMappingsEvent.BUS.addListener(event -> event.register(key));
        TickEvent.ClientTickEvent.Post.BUS.addListener(event -> SettingsKeys.tick());
    }
}
