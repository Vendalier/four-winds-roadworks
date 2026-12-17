package dev.fourwinds.roads;

import net.minecraft.world.entity.EntityType;

/** The wandering trader and his llama. On 26.2 and later the game keeps its entity types in another class. */
final class TraderTypes {
    static final EntityType<net.minecraft.world.entity.npc.WanderingTrader> WANDERING_TRADER=EntityType.WANDERING_TRADER;
    static final EntityType<net.minecraft.world.entity.animal.horse.TraderLlama> TRADER_LLAMA=EntityType.TRADER_LLAMA;

    private TraderTypes() {}
}
