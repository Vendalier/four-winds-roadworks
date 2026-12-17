package io.github.prospector.modmenu.api;

import net.minecraft.client.gui.screens.Screen;

/** Stub of Mod Menu's interface, for compiling only; see ports/modmenu-api/README.md. */
@FunctionalInterface
public interface ConfigScreenFactory<S extends Screen> {
    S create(Screen parent);
}
