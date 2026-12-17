package dev.fourwinds.roads.mixin.client;

import dev.fourwinds.roads.WorldPreview;
import net.minecraft.client.Minecraft;
import net.minecraft.util.thread.ReentrantBlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SPIKE (preview), 1.16.5-1.21.1: while the client waits for its new world's server, {@code runTick(false)} renders
 * the screen but runs neither the queued tasks nor the input, which the mouse and keyboard callbacks queue too. While
 * the preview is open, the queue is run here, so its screen opens and its buttons answer. 26.x runs the queue in that
 * loop itself.
 * The first full tick after a "Back" is where the client leaves: inside the loop it must not, as the loop reads the
 * server that leaving drops. A mixin on the world-load method itself fails on Forge 1.18.2, which adds a parameter
 * to it and so leaves it without an SRG name.
 */
@Mixin(Minecraft.class)
abstract class PreviewWaitMixin extends ReentrantBlockableEventLoop<Runnable> {
    PreviewWaitMixin(String name) { super(name); }

    @Inject(method="runTick",at=@At("HEAD"))
    private void fourwinds$previewTasks(boolean renderLevel,CallbackInfo ci) {
        if (renderLevel) WorldPreview.worldLoadReturned();
        else if (WorldPreview.shown!=null) runAllTasks();
    }

    @Inject(method="stop",at=@At("HEAD"))
    private void fourwinds$stopPreview(CallbackInfo ci) { WorldPreview.clientStopping(); }

    @Inject(method="close",at=@At("HEAD"),remap=false)
    private void fourwinds$closePreview(CallbackInfo ci) { WorldPreview.clientClosing(); }
}
