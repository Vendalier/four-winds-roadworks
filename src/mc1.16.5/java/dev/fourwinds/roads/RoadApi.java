package dev.fourwinds.roads;

import java.util.List;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.StructureFeature;
import net.minecraft.world.level.material.Fluid;

public final class RoadApi {
    static final Registry<Block> BLOCKS = Registry.BLOCK;
    static final Registry<Feature<?>> FEATURES = Registry.FEATURE;
    static final ResourceKey<Registry<Block>> BLOCK = Registry.BLOCK_REGISTRY;
    static final ResourceKey<Registry<Fluid>> FLUID = Registry.FLUID_REGISTRY;
    static final ResourceKey<Registry<Biome>> BIOME = Registry.BIOME_REGISTRY;
    // 1.16.5 knows a structure by its type alone: a village, whatever the biome it is built for.
    static final ResourceKey<Registry<StructureFeature<?>>> STRUCTURE = Registry.STRUCTURE_FEATURE_REGISTRY;

    public static ResourceLocation blockId(Block block) { return BLOCKS.getKey(block); }
    static boolean replaceable(BlockState state) { return state.getMaterial().isReplaceable(); }
    static boolean solid(BlockState state) { return state.getMaterial().isSolid(); }
    static boolean liquid(BlockState state) { return state.getMaterial().isLiquid(); }
    static BlockState readBlock(ServerLevel level, CompoundTag tag) { return NbtUtils.readBlockState(tag); }
    static void writeSign(WorldGenRegion level, CompoundTag tag, List<Component> front, List<Component> back) {
        for (int i = 0; i < 4; i++) {
            Component line = i < front.size() ? front.get(i) : TextComponent.EMPTY;
            tag.putString("Text" + (i + 1), Component.Serializer.toJson(line));
        }
    }
    @SuppressWarnings("unchecked")
    static <T> Registry<T> registry(RegistryAccess access, ResourceKey<Registry<T>> key) {
        // The structure types are not among the registries a world carries.
        if (key == (Object) STRUCTURE) return (Registry<T>) Registry.STRUCTURE_FEATURE;
        return access.registryOrThrow(key);
    }
    static <T> Optional<List<Holder<T>>> tag(Registry<T> registry, TagKey<T> key) { return Tags116.holders(registry, key); }
    static <T> Holder<T> holder(Registry<T> registry, ResourceKey<T> key) { return new Holder<>(registry.get(key), key); }
    /** The key of a registered value. Forge 1.16.5 keeps its registries behind a wrapper whose getResourceKey always answers
     *  empty, so the key is made from the name, which the wrapper does know. */
    static <T> Optional<ResourceKey<T>> key(Registry<T> registry, T value) {
        return Optional.ofNullable(registry.getKey(value)).map(id -> ResourceKey.create(registry.key(), id));
    }
    /** A small plant: a flower, sapling, grass or bush that stands on the ground. */
    static boolean plant(BlockState state) { return state.getBlock() instanceof BushBlock; }
}
