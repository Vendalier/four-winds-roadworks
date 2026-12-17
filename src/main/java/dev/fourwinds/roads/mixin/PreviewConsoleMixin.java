package dev.fourwinds.roads.mixin;

import dev.fourwinds.roads.WorldPreview;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.dedicated.DedicatedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The console of a dedicated server whose new world waits on its preview ({@link WorldPreview}, {@code previewOnServer}):
 * the server thread is stopped, so it runs no command; a line for the preview is answered here, on the console's own
 * thread, as it is typed. Every other line is queued as usual and runs once the world is made.
 */
@Mixin(DedicatedServer.class)
abstract class PreviewConsoleMixin {
    @Inject(method="handleConsoleInput",at=@At("HEAD"),cancellable=true)
    private void fourwinds$previewLine(String line,CommandSourceStack source,CallbackInfo ci) {
        if (WorldPreview.consoleLine(line,source)) ci.cancel();
    }
}
