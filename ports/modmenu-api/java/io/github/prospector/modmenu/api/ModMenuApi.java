package io.github.prospector.modmenu.api;

/** Stub of Mod Menu's interface, for compiling only; see ports/modmenu-api/README.md. */
public interface ModMenuApi {
    default ConfigScreenFactory<?> getModConfigScreenFactory() { return parent -> null; }
}
