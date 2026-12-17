package dev.fourwinds.roads;

import java.util.stream.Stream;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureFeatureManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.feature.StructureFeature;
import net.minecraft.world.level.levelgen.structure.StructureStart;

final class RoadVersion {
    static final String DEFAULT_SOIL = "loam";
    static final Block SHORT_GRASS = Blocks.GRASS;

    // TerraFirmaCraft has no release for 1.16.5.
    static String tfcMaterial(String path) { return path; }

    static boolean lit(ChunkAccess chunk) { return chunk.getStatus().isOrAfter(ChunkStatus.LIGHT); }
    static CompoundTag saveEntity(BlockEntity entity, WorldGenRegion level) { return entity.save(new CompoundTag()); }

    /** The height of the generator's noise cells, or 0 when the generator is not noise based. */
    // A scratch fill on 1.16.5 always starts at the bottom of the world.
    static int noiseCellHeight(ServerLevel level) { return 0; }

    /** Fills a scratch chunk with the generator's noise terrain. False for a generator that is not noise based. */
    static boolean fillNoise(ServerLevel level, ChunkAccess chunk) {
        if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator noise)) return false;
        // Lay the bare noise terrain, with no structure adapting it: that would read live chunks, and the server
        // waits for this fill before it can hand those chunks over. On 1.16.5 the fill runs on the calling thread.
        var noStructures = new StructureFeatureManager(level, level.getServer().getWorldData().worldGenSettings()) {
            @Override public Stream<? extends StructureStart<?>> startsForFeature(SectionPos pos, StructureFeature<?> wanted) {
                return Stream.empty();
            }
        };
        noise.fillFromNoise(level, noStructures, chunk);
        return true;
    }

    static int surfaceEstimate(ServerLevel level, int x, int z) { return Integer.MIN_VALUE; }
}
