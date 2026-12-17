package dev.fourwinds.roads.client;

import io.github.prospector.modmenu.api.ConfigScreenFactory;
import io.github.prospector.modmenu.api.ModMenuApi;

/** The Config button of Mod Menu's list (the "modmenu" entry point); loaded only when Mod Menu is there. */
public final class SettingsModMenu implements ModMenuApi {
    @Override public ConfigScreenFactory<?> getModConfigScreenFactory() { return SettingsCore::open; }
}
