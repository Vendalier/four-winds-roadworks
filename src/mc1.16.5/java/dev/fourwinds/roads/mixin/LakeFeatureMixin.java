package dev.fourwinds.roads.mixin;

import dev.fourwinds.roads.Generation116;
import dev.fourwinds.roads.RoadClearance;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.LakeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.BlockStateConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// No lake across a planned road, so the road never depends on which of the two was built first.
@Mixin(LakeFeature.class)
abstract class LakeFeatureMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true, require = 0)
    private void fourwinds$clearOfRoads(WorldGenLevel level, ChunkGenerator generator, Random random, BlockPos origin,
            BlockStateConfiguration config, CallbackInfoReturnable<Boolean> callback) {
        // A world on the old generator has no planned roads to keep clear.
        if (!Generation116.classic(level.getLevel()) && RoadClearance.keepsLakeOff(level, origin)) callback.setReturnValue(false);
    }
}
