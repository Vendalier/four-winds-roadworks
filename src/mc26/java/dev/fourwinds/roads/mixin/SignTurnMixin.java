package dev.fourwinds.roads.mixin;

import dev.fourwinds.roads.PlayerSignposts;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A right click on a player's signpost turns it (see {@link PlayerSignposts#turn}). The click reaches here with an empty
 * hand, and with any item the sign does not take, such as a signpost.
 */
@Mixin(SignBlock.class)
public abstract class SignTurnMixin {
    @Inject(method = "useWithoutItem", at = @At("HEAD"), cancellable = true)
    private void fourwinds$turn(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> cir) {
        if (PlayerSignposts.turn(level, pos, player, player.getMainHandItem())) cir.setReturnValue(InteractionResult.SUCCESS);
    }
}
