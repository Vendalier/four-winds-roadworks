package dev.fourwinds.roads.mixin.client;

import dev.fourwinds.roads.SettingsLink;
import dev.fourwinds.roads.client.SettingsScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A "Roads..." button in the lower left corner of the create-world screen: the settings of the world about to be made.
 * A new create-world screen forgets what an earlier one chose.
 */
@Mixin(CreateWorldScreen.class)
abstract class CreateWorldButtonMixin extends Screen {
    @Unique private AbstractWidget fourwinds$button;

    private CreateWorldButtonMixin(Component title) { super(title); }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fourwinds$forget(CallbackInfo ci) { SettingsLink.forNewWorld(null); }

    @Inject(method = "init", at = @At("TAIL"))
    private void fourwinds$addButton(CallbackInfo ci) {
        fourwinds$button = addRenderableWidget(SettingsScreen.createWorldButton(this, 5, height - 26, fourwinds$width()));
    }

    // The create-world screen lays out its widgets again when the window changes size, without init.
    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void fourwinds$moveButton(CallbackInfo ci) {
        if (fourwinds$button == null) return;
        fourwinds$button.setY(height - 26);
        fourwinds$button.setWidth(fourwinds$width());
    }

    // Left of the screen's own buttons at the bottom, which are 308 wide in the middle.
    @Unique private int fourwinds$width() { return Math.max(20, Math.min(100, width / 2 - 164)); }
}
