package dev.fourwinds.roads;

import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.SerializationTags;
import net.minecraft.tags.Tag;
import net.minecraft.tags.TagCollection;

/**
 * Minecraft 1.16.5 has no {@code TagKey}: this stands in for it, so the shared code names a tag the same way on every
 * version. It is a tag of 1.16.5 itself, looked up by name when asked, so it follows a reload of the datapacks.
 * Biomes and structures have no tags on 1.16.5; {@link Tags116} reads those from the same datapack folders.
 */
public final class TagKey<T> implements Tag<T> {
    private final ResourceKey<? extends Registry<T>> registry;
    private final ResourceLocation id;
    private volatile TagCollection<T> seen;
    private volatile Tag<T> tag;

    private TagKey(ResourceKey<? extends Registry<T>> registry, ResourceLocation id) {
        this.registry = registry;
        this.id = id;
    }

    public static <T> TagKey<T> create(ResourceKey<? extends Registry<T>> registry, ResourceLocation id) { return new TagKey<>(registry, id); }

    public ResourceKey<? extends Registry<T>> registry() { return registry; }
    public ResourceLocation location() { return id; }

    @SuppressWarnings("unchecked")
    private Tag<T> live() {
        var tags = SerializationTags.getInstance();
        TagCollection<T> all = (TagCollection<T>) (registry == (Object) Registry.BLOCK_REGISTRY ? tags.getBlocks()
                : registry == (Object) Registry.FLUID_REGISTRY ? tags.getFluids()
                : registry == (Object) Registry.ITEM_REGISTRY ? tags.getItems() : null);
        if (all == null) return null;
        if (all != seen) {
            tag = all.getTag(id);
            seen = all;
        }
        return tag;
    }

    @Override public boolean contains(T value) {
        Tag<T> live = live();
        return live != null && live.contains(value);
    }

    @Override public List<T> getValues() {
        Tag<T> live = live();
        return live == null ? List.of() : live.getValues();
    }

    @Override public String toString() { return "#" + id; }
}
