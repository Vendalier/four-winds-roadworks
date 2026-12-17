package dev.fourwinds.roads.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

// The datapacks in use, for the biome and structure lists 1.16.5 does not load itself; see Tags116.
@Mixin(MinecraftServer.class)
public interface ServerResourcesAccess {
    @Accessor("resources")
    ServerResources fourwinds$resources();
}
