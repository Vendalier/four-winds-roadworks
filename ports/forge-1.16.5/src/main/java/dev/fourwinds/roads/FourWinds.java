package dev.fourwinds.roads;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(FourWinds.ID)
public final class FourWinds {
    public static final String ID = "fourwindsroadworks";
    public static ResourceLocation id(String path) { return new ResourceLocation(ID, path); }

    // The roads themselves need no registering on 1.16.5: a mixin builds them after the game's own decoration.
    public FourWinds() {
        ToolLoader.register(FMLJavaModLoadingContext.get().getModEventBus());
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getWorld() instanceof ServerLevel) RoadClearance.discardLegacy(event.getChunk());
        });
    }
}
