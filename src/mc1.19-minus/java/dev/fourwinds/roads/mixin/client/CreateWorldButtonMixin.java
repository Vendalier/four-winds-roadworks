package dev.fourwinds.roads.mixin.client;

import dev.fourwinds.roads.SettingsLink;
import dev.fourwinds.roads.client.SettingsScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A "Roads..." button in the lower left corner of the create-world screen: the settings of the world about to be made.
 * A new create-world screen forgets what an earlier one chose.
 */
@Mixin(CreateWorldScreen.class)
abstract class CreateWorldButtonMixin extends Screen {
    private CreateWorldButtonMixin(Component title) { super(title); }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fourwinds$forget(CallbackInfo ci) { SettingsLink.forNewWorld(null); }

    // Left of the screen's own buttons at the bottom, which are 310 wide in the middle.
    @Inject(method = "init", at = @At("TAIL"))
    private void fourwinds$addButton(CallbackInfo ci) {
        addRenderableWidget(SettingsScreen.createWorldButton(this, 5, height - 28, Math.max(20, Math.min(100, width / 2 - 165))));
    }
}
