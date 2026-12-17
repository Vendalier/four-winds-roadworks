package dev.fourwinds.roads.mixin;

import dev.fourwinds.roads.ServerHooks;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Opens the settings of a world when the server starts making its levels, and closes them when it stops. The handlers
 * take none of the target's arguments, so the same class fits every version: {@code createLevels} takes a progress
 * listener up to 1.21.1 and nothing on 26.x.
 */
@Mixin(MinecraftServer.class)
abstract class WorldSettingsMixin {
    @Inject(method="createLevels",at=@At("HEAD"))
    private void fourwinds$openSettings(CallbackInfo ci) {
        ServerHooks.creatingLevels((MinecraftServer)(Object)this);
    }

    @Inject(method="stopServer",at=@At("TAIL"))
    private void fourwinds$closeSettings(CallbackInfo ci) {
        ServerHooks.stopped((MinecraftServer)(Object)this);
    }
}
