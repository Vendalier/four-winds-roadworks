package dev.fourwinds.roads.mixin.client;

import dev.fourwinds.roads.WorldPreview;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SPIKE (preview), 26.x: the player went back from the preview. The client must not leave the world while it still
 * waits for its server, as that wait reads the server it would drop; so it leaves here, once the wait is over.
 */
@Mixin(Minecraft.class)
abstract class PreviewLoadedMixin {
    @Inject(method="doWorldLoad",at=@At("TAIL"))
    private void fourwinds$worldLoaded(CallbackInfo ci) { WorldPreview.worldLoadReturned(); }

    @Inject(method="stop",at=@At("HEAD"))
    private void fourwinds$stopPreview(CallbackInfo ci) { WorldPreview.clientStopping(); }

    @Inject(method="close",at=@At("HEAD"),remap=false)
    private void fourwinds$closePreview(CallbackInfo ci) { WorldPreview.clientClosing(); }
}
