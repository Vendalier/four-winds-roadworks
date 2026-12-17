package dev.fourwinds.roads.mixin;

import dev.fourwinds.roads.RoadMaps;
import net.minecraft.world.entity.npc.WanderingTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// The wandering trader adds a road map to the trades he makes up. Server side: trades are only made up there.
@Mixin(WanderingTrader.class)
abstract class RoadMapTraderMixin {
    @Inject(method = "updateTrades", at = @At("RETURN"))
    private void fourwinds$roadMap(CallbackInfo ci) {
        var self = (WanderingTrader) (Object) this;
        RoadMaps.trader(self, self.getOffers());
    }
}
