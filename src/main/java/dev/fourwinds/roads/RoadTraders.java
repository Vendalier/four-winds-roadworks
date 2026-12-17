package dev.fourwinds.roads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/**
 * A wandering trader comes along the roads more often. Once a minute this looks for players near a road tile this mod
 * laid; after a game day's worth of such minutes it rolls once, and on a hit a trader with his two llamas walks up the
 * road some way off from one of those players. The game's own trader keeps coming as before: this one is extra, about
 * as often again with the default {@code roadTraderBoost} of 2.
 *
 * <p>Nothing comes when the game rule for wandering traders is off, outside the Overworld, or when a wandering trader
 * is already within 128 blocks. Server side only, so it works for players without the mod.
 */
final class RoadTraders {
    private static final int MINUTE=1200, DAY_MINUTES=20;
    /** About how many traders a day the game's own spawner sends: one every two and a quarter days on average. */
    private static final double GAME_RATE=0.44;
    private static final int NEAR_ROAD=24, CLOSEST=12, FURTHEST=40, NO_OTHER=128;
    private static int roadMinutes;

    private RoadTraders() {}

    /** When the server stops: the next world starts its count afresh. */
    static void clear() { roadMinutes=0; }

    static void tick(MinecraftServer server) {
        if (!RoadConfig.ROAD_TRADERS.get()) return;
        ServerLevel level=server.overworld();
        if (level.getGameTime()%MINUTE!=0 || !ToolApi.traderSpawning(level)) return;
        var near=new ArrayList<ServerPlayer>();
        for (ServerPlayer player:level.players())
            if (!player.isSpectator() && !floors(level,player.blockPosition(),0,NEAR_ROAD).isEmpty()) near.add(player);
        if (near.isEmpty() || ++roadMinutes<DAY_MINUTES) return;
        roadMinutes=0;
        var random=ThreadLocalRandom.current();
        if (random.nextDouble()>=Math.min(1,GAME_RATE*(RoadConfig.ROAD_TRADER_BOOST.get()-1))) return;
        ServerPlayer player=near.get(random.nextInt(near.size()));
        var spots=floors(level,player.blockPosition(),CLOSEST,FURTHEST);
        // A spot with room to stand, never inside a wall or under water.
        spots.removeIf(p -> !level.getBlockState(p.above()).isAir() || !level.getBlockState(p.above(2)).isAir());
        if (spots.isEmpty()) return;
        BlockPos at=spots.get(random.nextInt(spots.size())).above();
        int x=at.getX(),y=at.getY(),z=at.getZ();
        var box=new AABB(x-NO_OTHER,y-NO_OTHER,z-NO_OTHER,x+NO_OTHER,y+NO_OTHER,z+NO_OTHER);
        if (!level.getEntities((Entity)null,box,e -> e.getType()==TraderTypes.WANDERING_TRADER).isEmpty()) return;
        ToolApi.spawnTrader(level,at,player.blockPosition());
    }

    // The road floors in loaded chunks between min and max blocks across from p, within 16 blocks up or down.
    private static List<BlockPos> floors(ServerLevel level,BlockPos p,int min,int max) {
        var out=new ArrayList<BlockPos>();
        long min2=(long)min*min,max2=(long)max*max;
        for (int cx=(p.getX()-max)>>4;cx<=(p.getX()+max)>>4;cx++) for (int cz=(p.getZ()-max)>>4;cz<=(p.getZ()+max)>>4;cz++)
            for (long packed:RoadPace.floors(level,cx,cz)) {
                var floor=BlockPos.of(packed);
                long dx=floor.getX()-p.getX(),dz=floor.getZ()-p.getZ(),d2=dx*dx+dz*dz;
                if (d2>=min2 && d2<=max2 && Math.abs(floor.getY()-p.getY())<=16) out.add(floor);
            }
        return out;
    }
}
