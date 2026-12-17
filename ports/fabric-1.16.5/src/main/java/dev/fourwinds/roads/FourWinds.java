package dev.fourwinds.roads;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.resources.ResourceLocation;

public final class FourWinds implements ModInitializer {
    public static final String ID = "fourwindsroadworks";
    public static ResourceLocation id(String path) { return new ResourceLocation(ID, path); }

    // The roads themselves need no registering on 1.16.5: a mixin builds them after the game's own decoration.
    @Override public void onInitialize() {
        ToolLoader.register();
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> RoadClearance.discardLegacy(chunk));
    }
}
