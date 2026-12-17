package dev.fourwinds.roads;

import java.util.Map;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;

/** A chunk that keeps road data. On 1.16.5 a chunk is one of two classes, and the mixins add this to both. */
public interface RoadChunkStorage {
    Map<String, Object> fourwinds$fields();

    static Map<String, Object> fields(ChunkAccess chunk) {
        if (chunk instanceof ImposterProtoChunk view) chunk = view.getWrapped();
        return ((RoadChunkStorage)chunk).fourwinds$fields();
    }
}
