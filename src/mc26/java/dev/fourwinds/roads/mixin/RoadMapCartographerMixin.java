package dev.fourwinds.roads.mixin;

import dev.fourwinds.roads.RoadMaps;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// A cartographer adds a road map to the trades of one level. On 26.x the profession is a holder and the level a
// record field.
@Mixin(Villager.class)
abstract class RoadMapCartographerMixin {
    @Inject(method = "updateTrades", at = @At("RETURN"))
    private void fourwinds$roadMap(CallbackInfo ci) {
        var self = (Villager) (Object) this;
        var data = self.getVillagerData();
        if (data.profession().is(VillagerProfession.CARTOGRAPHER)) RoadMaps.cartographer(self, data.level(), self.getOffers());
    }
}
