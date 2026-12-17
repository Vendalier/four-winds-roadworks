package dev.fourwinds.roads.mixin;

import dev.fourwinds.roads.PlayerSignposts;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player's signpost, broken by a player, drops the signpost item and not the sign it stands as. On 26.1.2 and 26.2
 * {@code playerDestroy} still takes a Level and a Player; 26.3 narrowed them to the server ones.
 */
@Mixin(Block.class)
public abstract class SignpostDropMixin {
    @Inject(method = "playerDestroy", at = @At("HEAD"), cancellable = true)
    private void fourwinds$drop(Level level, Player player, BlockPos pos, BlockState state, BlockEntity entity, ItemStack tool, CallbackInfo ci) {
        if (PlayerSignposts.drop(level, pos, entity)) ci.cancel();
    }
}
