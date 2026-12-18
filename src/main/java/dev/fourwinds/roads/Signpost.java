package dev.fourwinds.roads;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StandingSignBlock;
import static dev.fourwinds.roads.RoadLayout.*;

/** A signpost where a road leaves a crossroads, a village or a structure. */
record Signpost(Point p,int y,Route route,boolean toLast) {
    private static final Set<String> NAMED=Set.of("village","pixies","crossing","pillager_outpost","temple","tavern",
            "desert_pyramid","jungle_pyramid","swamp_hut","igloo","mansion");

    /** Every signpost that stands in or just beside the chunk being decorated. */
    static List<Signpost> near(RoadTerrain terrain,List<Route> routes,Point middle) {
        return near(terrain,routes,middle,false);
    }

    /**
     * The signposts as 0.6.1 and older placed them. Their own road kept them off any row where its edge was not
     * worn a block wider, so most of them never stood. A crossroads well and notice board keep clear of these,
     * so a crossroads begun with an older release is finished with the same well and board.
     */
    static List<Signpost> asBefore(RoadTerrain terrain,List<Route> routes,Point middle) {
        return near(terrain,routes,middle,true);
    }

    private static List<Signpost> near(RoadTerrain terrain,List<Route> routes,Point middle,boolean asBefore) {
        var found=new ArrayList<Signpost>();
        for (Route route:routes) for (boolean first:new boolean[]{true,false}) {
            var kind=(first?route.first():route.last()).kind();
            if (kind==Route.End.LANDMARK || kind==Route.End.PIXIES || kind==Route.End.JUNCTION) continue;
            // A forgotten road (from ruins, routing package) is on no signpost.
            if (route.chain().head().kind()==Route.End.RUIN) continue;
            if (route.point(first?route.start():route.end(),0).distanceTo(middle)>48) continue;
            // Where an older release put a signpost, it stays there; the new rule only fills the road ends it left bare.
            var sign=site(terrain,route,first,routes,true);
            if (sign==null && !asBefore) sign=site(terrain,route,first,routes,false);
            // Keep the historical layout for wells and notice boards, even when the post itself is disabled.
            if (sign!=null && (asBefore || RoadConfig.ROAD_SIGNPOSTS.near(sign.p().x(),sign.p().z(),1))) found.add(sign);
        }
        return found;
    }

    /**
     * A signpost stands a few blocks along the road from where it leaves a crossroads or a village, on a flat
     * patch beside the verge, and points back along the road to wherever it leads. It stands next to the edge of
     * its own road and at least a block clear of any other.
     */
    private static Signpost site(RoadTerrain terrain,Route route,boolean first,List<Route> routes,boolean asBefore) {
        var lane=terrain.survey(route);
        int origin=first?route.start():route.end(),inward=first?1:-1;
        var end=first?route.first():route.last();
        Signpost plinth=null;
        for (int reach:new int[]{9,11,13,16,20}) {
            int t=origin+reach*inward;
            if (!route.contains(t) || lane.raised(t)) continue;
            int grade=lane.grade(t);
            for (int side:new int[]{-1,1}) {
                Point p=lane.point(t,terrain.finish.edge(route,t,side)+side);
                // 0.6.1 and older also held the post a block off its own road, so it stood only where the edge was
                // worn a block wider.
                if (routes.stream().anyMatch(other->terrain.onRoad(other,p,asBefore || !other.equals(route)?1:0))) continue;
                if (!asBefore && end.kind()==Route.End.WAYPOINT && RoadSites.nearCrossroadsSite(terrain,end.point(),p)) continue;
                int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
                for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
                    int observed=terrain.surveyed(new Point(p.x()+dx,p.z()+dz));
                    if (Column.wet(observed)) { low=Integer.MIN_VALUE;continue; }
                    low=Math.min(low,Column.top(observed));high=Math.max(high,Column.top(observed));
                }
                int base=Column.top(terrain.surveyed(p));
                if (low>=grade-1 && high<=grade+1 && high-low<=1) return new Signpost(p,base,route,first);
                // A flat, dry shelf below the road can carry one extra course under the post.
                if (plinth==null && low==grade-2 && high<=grade-1 && base==low) plinth=new Signpost(p,base+1,route,first);
            }
        }
        return plinth;
    }

    /** Clears the ground around the post in the chunk being decorated, so it can be read from the road. */
    void clearSpace(RoadTerrain terrain,List<Route> routes) {
        for (int x=p.x()-1;x<=p.x()+1;x++) for (int z=p.z()-1;z<=p.z()+1;z++) {
            Point at=new Point(x,z);
            if (!terrain.owns(at)) continue;
            terrain.clearance.signSpace(terrain.level,new BlockPos(x,y+2,z));
            if (at.equals(p) || routes.stream().anyMatch(route->terrain.onRoad(route,at,0))) continue;
            var ground=terrain.column(at);
            if (ground.valid() && Math.abs(ground.y()-y)<=1 && !terrain.protectedAt(at,ground.y(),ground.y()+4,true)
                    && terrain.clear(at,ground.y(),ground.y(),3))
                terrain.clearance.record(terrain.level,new BlockPos(x,ground.y(),z),3,false);
        }
    }

    void build(RoadTerrain terrain) {
        var ground=terrain.column(p);
        if (!ground.valid() || ground.water() || ground.sea() || Math.abs(ground.y()-y)>1 || terrain.protectedAt(p,y-1,y+4,true)) return;
        if (!terrain.clear(p, y, ground.y())) return;
        if (ground.y()<y) terrain.put(p,y-1,Blocks.COBBLESTONE);
        terrain.put(p, y, Blocks.MOSSY_COBBLESTONE);
        // The board's own post is a round log. It is set in a stone stub, as a plank fence under it would not match.
        terrain.put(p, y + 1, Blocks.MOSSY_COBBLESTONE_WALL);
        var pos = new BlockPos(p.x(), y + 2, p.z());
        Direction frontNormal = route.eastWest() ? Direction.NORTH : Direction.WEST;
        terrain.put(p, pos.getY(), Blocks.OAK_SIGN.defaultBlockState()
                .setValue(StandingSignBlock.ROTATION,frontNormal.get2DDataValue()*4));
        // The board names the far end of the road and how far it is as the crow flies.
        var end=toLast?route.last():route.first();
        int remaining=(toLast?route.end():route.start())-route.along(p);
        int dx=end.target().x()-p.x(), dz=end.target().z()-p.z();
        Direction to = Math.abs(remaining) >= 3 ? RoadBlocks.direction(route.eastWest(), remaining)
                : Math.abs(dx) >= Math.abs(dz) ? RoadBlocks.direction(true, dx) : RoadBlocks.direction(false, dz);
        long distance = Math.round(Math.hypot(dx,dz));
        List<Component> front = turnSign(end,to,frontNormal.getOpposite(),distance);
        List<Component> back = turnSign(end,to,frontNormal,distance);
        // A protochunk's sign has no Level yet. Store its vanilla NBT for promotion to a live block entity.
        var tag = RoadMaterials.entityTag(pos,terrain.level.getBlockState(pos),terrain.level);
        RoadApi.writeSign(terrain.level, tag, front, back);
        terrain.level.getChunk(pos).setBlockEntityNbt(tag);
    }

    private static List<Component> turnSign(Route.Terminal end, Direction to, Direction viewer, long distance) {
        String arrow = to == viewer ? "\u2191" : to == viewer.getOpposite() ? "\u2193" : to == viewer.getClockWise() ? "\u2192" : "\u2190";
        Component line = arrow.equals("\u2192") ? words(to.getName()).copy().append(" \u2192")
                : RoadGame.literal(arrow+" ").append(words(to.getName()));
        String place=NAMED.contains(end.label())?end.label():"landmark";
        return List.of(words(place), line, words("distance",distance));
    }

    private static Component words(String key, Object... args) {
        return RoadGame.translated("sign.fourwindsroadworks." + key, args);
    }
}
