package dev.fourwinds.roads;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CauldronBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.structures.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * What Minecraft 1.16.5 does differently from every later version: blocks it lacks and calls it spells another way.
 * This file takes the place of the one of the same name in {@code src/main} in the 1.16.5 projects.
 */
final class RoadCompat {
    private RoadCompat() {}

    // ---- blocks ---------------------------------------------------------------------------------------------

    // The blocks of 1.17 and later, each with the block of 1.16.5 nearest to it in colour and in use.
    static final Block DIRT_PATH = Blocks.GRASS_PATH, ROOTED_DIRT = Blocks.COARSE_DIRT, MOSS_BLOCK = Blocks.MOSSY_COBBLESTONE,
            MOSS_CARPET = Blocks.AIR, TUFF = Blocks.ANDESITE, COBBLED_DEEPSLATE = Blocks.COBBLESTONE,
            COBBLED_DEEPSLATE_SLAB = Blocks.COBBLESTONE_SLAB, COBBLED_DEEPSLATE_STAIRS = Blocks.COBBLESTONE_STAIRS,
            POLISHED_DEEPSLATE = Blocks.POLISHED_ANDESITE;

    /** A cauldron full of water. */
    static BlockState fullCauldron() { return Blocks.CAULDRON.defaultBlockState().setValue(CauldronBlock.LEVEL, 3); }

    /** A lantern hanging from the block above it: the class is {@code Lantern} on 1.16.5. */
    static BlockState hangingLantern() { return Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.Lantern.HANGING, true); }

    /** A cluster of lit candles: 1.16.5 has no candles, so a torch burns in their place. */
    static BlockState candles(int count) { return Blocks.TORCH.defaultBlockState(); }

    static boolean hasBlockEntity(BlockState state) { return state.getBlock().isEntityBlock(); }
    @SuppressWarnings({"unchecked", "rawtypes"})
    static BlockState withPropertiesOf(Block block, BlockState template) {
        BlockState state = block.defaultBlockState();
        for (Property property : template.getProperties()) if (state.hasProperty(property)) state = state.setValue(property, template.getValue(property));
        return state;
    }
    // A block entity of 1.16.5 is made without its place and saves the place it was given.
    static BlockEntity newBlockEntity(BlockState state, BlockPos pos) {
        BlockEntity entity = ((EntityBlock) state.getBlock()).newBlockEntity(null);
        entity.setPosition(pos);
        return entity;
    }

    // ---- positions ------------------------------------------------------------------------------------------

    /** Moves the position to this height and returns it. */
    static BlockPos.MutableBlockPos atY(BlockPos.MutableBlockPos pos, int y) { pos.setY(y); return pos; }
    static BlockPos atY(BlockPos pos, int y) { return new BlockPos(pos.getX(), y, pos.getZ()); }
    /** The chunk being decorated. */
    static ChunkPos center(WorldGenRegion region) { return new ChunkPos(region.getCenterX(), region.getCenterZ()); }
    static int midX(ChunkPos pos) { return pos.getMinBlockX() + 8; }
    static int midZ(ChunkPos pos) { return pos.getMinBlockZ() + 8; }
    static int blockX(ChunkPos pos, int offset) { return pos.getMinBlockX() + offset; }
    static int blockZ(ChunkPos pos, int offset) { return pos.getMinBlockZ() + offset; }

    // ---- structures -----------------------------------------------------------------------------------------

    static int minX(BoundingBox box) { return box.x0; }
    static int minY(BoundingBox box) { return box.y0; }
    static int minZ(BoundingBox box) { return box.z0; }
    static int maxX(BoundingBox box) { return box.x1; }
    static int maxY(BoundingBox box) { return box.y1; }
    static int maxZ(BoundingBox box) { return box.z1; }
    // A piece comes as an Object where the shared code holds a StructureStart without the type 1.16.5 gives it.
    static BoundingBox box(Object piece) { return ((StructurePiece) piece).getBoundingBox(); }
    /** The box round every piece of a structure that has pieces. */
    static BoundingBox bounds(StructureStart<?> start) {
        BoundingBox all = BoundingBox.getUnknownBox();
        for (StructurePiece piece : start.getPieces()) all.expand(piece.getBoundingBox());
        return all;
    }
    /** A village street: a piece that follows the ground instead of standing on it. */
    static boolean street(Object piece) {
        return piece instanceof PoolElementStructurePiece pool
                && pool.getElement().getProjection() == StructureTemplatePool.Projection.TERRAIN_MATCHING;
    }
    /** How far apart, in chunks, a placement spreads its structures. */
    static int spacing(Object placement) { return ((VillageAccess.Spread) placement).config().spacing(); }
    /** The chunk of a spread placement's grid cell where a structure may start. */
    static ChunkPos potential(Object placement, long seed, int x, int z) {
        var spread = (VillageAccess.Spread) placement;
        return spread.feature().getPotentialFeatureChunk(spread.config(), seed, new WorldgenRandom(), x, z);
    }

    // ---- biomes ---------------------------------------------------------------------------------------------

    static Holder<Biome> biome(BiomeManager biomes, BlockPos pos) { return RoadGame.holder(biomes.getBiome(pos)); }
    static Holder<Biome> noiseBiome(WorldGenRegion level, int x, int y, int z) { return RoadGame.holder(level.getNoiseBiome(x, y, z)); }
    /** The region's biomes, with the generator's own answer beyond the chunks next to the one being decorated. */
    static BiomeManager shoreBiomes(WorldGenRegion level, ChunkPos chunk, ServerChunkCache source) {
        // The biome source answers for any place from the seed alone, and a region's own biomes are a copy of its answers.
        return level.getBiomeManager().withDifferentSource(source.getGenerator().getBiomeSource());
    }

    // ---- players and items ----------------------------------------------------------------------------------

    static boolean is(ItemStack stack, TagKey<Item> tag) { return tag.contains(stack.getItem()); }
    static boolean removed(ServerPlayer player) { return player.removed; }
    static float yaw(ServerPlayer player) { return player.yRot; }
    static boolean flying(Player player) { return player.abilities.flying; }
    static float walkingSpeed(Player player) { return player.abilities.getWalkingSpeed(); }
    static boolean scoping(Player player) { return false; }
    /** Puts the stack in the player's inventory; false when it does not all fit. */
    static boolean give(ServerPlayer player, ItemStack stack) { return player.inventory.add(stack); }
}
