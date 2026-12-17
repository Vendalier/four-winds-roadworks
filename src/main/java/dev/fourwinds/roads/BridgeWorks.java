package dev.fourwinds.roads;

import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import static dev.fourwinds.roads.RoadLayout.*;

/** Builds bridges and viaducts: decks, arches, piers and cutwaters. */
final class BridgeWorks {
    private BridgeWorks() {}

    /** The pointed nose on the upstream and downstream side of a river pier. */
    static void cutwater(RoadTerrain terrain,List<Route> routes,Point p) {
        for (Route route:routes) {
            if (!route.mayReach(p,4)) continue;
            int t=route.along(p);
            var survey=terrain.survey(route);
            var span=survey.span(t);
            if (span==null || span.timber() || !span.bay().support(t) || !survey.reachesLand(t)) continue;
            int offset=p.across(route.eastWest())-span.center();
            if (survey.deckDepth(t,offset)!=-1) continue;
            var bed=terrain.column(p);
            if (!bed.water() || bed.sea() || span.y()-bed.y()<4) continue;
            for (int y=span.y()-3;y>=RoadGame.minY(terrain.level);y--) {
                var pos=new BlockPos(p.x(),y,p.z());
                var old=terrain.level.getBlockState(pos);
                if (RoadCompat.hasBlockEntity(old) || !(old.isAir() || RoadBlocks.water(old) || RoadBlocks.canClear(old))
                        || terrain.protectedAt(p,y,y,false)) break;
                var nose=y==span.y()-3?Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING,RoadBlocks.direction(!route.eastWest(),-Integer.signum(offset)))
                        : (y<=bed.y()?Blocks.MOSSY_STONE_BRICKS:Blocks.STONE_BRICKS).defaultBlockState();
                terrain.put(p,y,nose,span.palette());
            }
        }
    }

    /**
     * The building guide's refuge (newBuildings): on a main road, over each stone pier, a buttress of stone bricks rises
     * from the riverbed beside the parapet to the deck, and the parapet steps out over it.
     */
    private static void refuge(RoadTerrain terrain,RoadCell c,RoadMaterials palette) {
        if (!RoadConfig.NEW_BUILDINGS.get() || !RoadConfig.styles() || terrain.character(c.route()).importance()!=RouteImportance.MAIN) return;
        var survey=terrain.survey(c.route());
        int t=c.t(),side=survey.deckDepth(t,c.offset()+1)<0?1:-1,out=c.offset()+side;
        if (survey.deckDepth(t,out)>=0) return;
        // Where the deck steps sideways the column may be the carriageway of the next row: no refuge there.
        for (int d=-1;d<=1;d+=2)
            if (survey.raised(t+d) && survey.deckDepth(t+d,out+survey.center(t)-survey.center(t+d))>=1) return;
        Point p=survey.point(t,out);
        if (!terrain.owns(p)) return;
        // The column must be open from the parapet down to firm ground within the height of the pier.
        int ground=Integer.MIN_VALUE;
        for (int y=c.y()+1;y>=c.y()-24;y--) {
            var old=terrain.level.getBlockState(new BlockPos(p.x(),y,p.z()));
            boolean open=!RoadCompat.hasBlockEntity(old) && (old.isAir() || RoadBlocks.water(old) || RoadBlocks.canClear(old)) && !terrain.protectedAt(p,y,y,false);
            if (open) continue;
            if (y>=c.y()) return;
            ground=y;
            break;
        }
        if (ground==Integer.MIN_VALUE) return;
        for (int y=ground+1;y<=c.y();y++) {
            boolean wet=RoadBlocks.water(terrain.level.getBlockState(new BlockPos(p.x(),y,p.z())));
            Block course=wet?Blocks.MOSSY_STONE_BRICKS:y==c.y()-1?Blocks.CHISELED_STONE_BRICKS:Blocks.STONE_BRICKS;
            terrain.put(p,y,course.defaultBlockState(),palette);
        }
        terrain.put(p,c.y()+1,Blocks.STONE_BRICK_SLAB.defaultBlockState(),palette);
    }

    /** One tile of deck with everything that carries it. */
    static void build(RoadTerrain terrain,RoadCell c) {
        BridgeDress dress=c.bridge()?c.span().dress():null;
        if (dress!=null && dress.kind==BridgeDress.Kind.FORD) { dress.ford(terrain,c); return; }
        BridgeBay bay=c.bridge()?c.span().bay():terrain.survey(c.route()).viaduct(c.t());
        RoadMaterials palette=c.bridge()?c.span().palette():terrain.materials.construction("andesite");
        boolean timber=c.bridge()?c.span().timber():c.route().width()<5;
        if (dress!=null && dress.kind==BridgeDress.Kind.TRESTLE || !c.bridge() && timber && trestleGully(terrain,c.route())) {
            BridgeDress.trestle(terrain,c,bay,palette,dress);
            return;
        }
        boolean covered=dress!=null && dress.covers(c.t());
        boolean bent=timber?bay.support(c.t()):bay.masonryPier(c.t());
        Block crown=!timber && !bent && c.bridge() && bay.soffit(c.t())==1?crown(terrain,c,bay):null;
        Block tread=timber?(c.rise()==0?Blocks.SPRUCE_PLANKS:Blocks.SPRUCE_STAIRS)
                :(c.rise()==0?Blocks.STONE_BRICKS:Blocks.STONE_BRICK_STAIRS);
        boolean bearing=bay.support(c.t()) && bay.right()-bay.left()>=5;
        BlockState surface=RoadPaving.floorState(c,tread);
        if (bearing && c.rise()==0) {
            // A transverse sill marks each pile bent. Masonry has a dressed course over each pier.
            surface=timber?RoadBlocks.timber(RoadBlocks.axis(!c.route().eastWest()))
                    :Blocks.POLISHED_ANDESITE.defaultBlockState();
        }
        terrain.put(c.p(),c.y(),surface,palette);
        if (c.parapet() && (dress==null || !dress.clearApproach(c.t()))) {
            Block cap=timber?Blocks.SPRUCE_SLAB:bearing?Blocks.CHISELED_STONE_BRICKS:Blocks.STONE_BRICK_SLAB;
            if (RoadConfig.NEW_BUILDINGS.get() && RoadConfig.styles()) {
                // Pile ends punctuate the timber rail. A lower sill of local stone separates masonry piers.
                if (timber && bearing) cap=Blocks.STRIPPED_SPRUCE_LOG;
                else if (!timber && !bearing && c.bridge() && bay.soffit(c.t())==1) cap=Blocks.COBBLESTONE_SLAB;
            }
            terrain.put(c.p(),c.y()+1,cap.defaultBlockState(),palette);
            if (!timber && c.bridge() && bay.masonryPier(c.t())) refuge(terrain,c,palette);
        }
        int depth=timber?(bent && c.edgeTile()?c.y()-RoadGame.minY(terrain.level):bent || c.edgeTile()?1:0)
                :bent?c.y()-RoadGame.minY(terrain.level):bay.soffit(c.t());
        if (terrain.crossesAboveStreet(c.p(),c.ground().y(),c.y())) depth=Math.min(depth,1);
        for (int d=1;d<=depth;d++) {
            var pos=new BlockPos(c.p().x(),c.y()-d,c.p().z());
            var original=terrain.level.getBlockState(pos);
            boolean wet=RoadBlocks.water(original);
            if (RoadCompat.hasBlockEntity(original) || !(original.isAir() || wet || original.is(RoadBlocks.ICE) || RoadBlocks.canClear(original))
                    || terrain.protectedAt(c.p(),pos.getY(),pos.getY(),c.route().entersStreet(c.t()),c.streetVerge())) break;
            BlockState state;
            if (timber) {
                // A cap beam lies across each pile bent and stringers run along the deck between them.
                state=RoadBlocks.timber(d>1?Direction.Axis.Y:RoadBlocks.axis(bent!=c.route().eastWest()));
            } else if (crown!=null && d==1) {
                // The crown of an arch on a main road: a slab, or a stair at each shoulder, so the soffit curves.
                var shoulder=RoadBlocks.direction(c.route().eastWest(),bay.soffit(c.t()-1)>1 || bay.masonryPier(c.t()-1)?-1:1);
                state=(crown==Blocks.STONE_BRICK_SLAB?crown.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP)
                        .setValue(SlabBlock.WATERLOGGED,wet)
                        :crown.defaultBlockState().setValue(StairBlock.HALF,Half.TOP).setValue(StairBlock.FACING,shoulder)
                        .setValue(StairBlock.WATERLOGGED,wet));
            } else if (!bent && d==depth && bay.bevel(c.t())) {
                var spring=RoadBlocks.direction(c.route().eastWest(),c.t()-bay.left()<bay.right()-c.t()?-1:1);
                state=Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.HALF,Half.TOP)
                        .setValue(StairBlock.FACING,spring).setValue(StairBlock.WATERLOGGED,wet);
            } else if (dressedFace(c,palette) && !bent && d==depth && depth>1) {
                // The building guide's arch ring: the voussoirs along the face of each arch in a lighter dressed stone.
                state=Blocks.POLISHED_ANDESITE.defaultBlockState();
            } else if (dressedFace(c,palette) && d==1 && palette.supports(Blocks.SMOOTH_STONE)) {
                // And a string course under the parapet the length of the bridge, in smooth stone.
                state=Blocks.SMOOTH_STONE.defaultBlockState();
            } else {
                state=ashlar(c,pos,wet).defaultBlockState();
            }
            terrain.put(c.p(),pos.getY(),state,palette);
        }
        if (covered) dress.cover(terrain,c,palette);
    }

    /**
     * With road styles, the block under the deck at the crown of a stone arch on a main road: a top slab where the crown
     * runs on, an upside-down stair at a shoulder where the arch steps down toward a pier, and null (the dressed block of
     * 0.3) for a crown too short to curve or a bay with no step at all.
     */
    private static Block crown(RoadTerrain terrain,RoadCell c,BridgeBay bay) {
        if (!RoadConfig.styles() || terrain.character(c.route()).importance()!=RouteImportance.MAIN) return null;
        int t=c.t();
        boolean lowBack=bay.soffit(t-1)>1 || bay.masonryPier(t-1),lowAhead=bay.soffit(t+1)>1 || bay.masonryPier(t+1);
        if (lowBack && lowAhead) return null;
        if (lowBack || lowAhead) {
            // A shoulder only where the crown beyond it is at least two blocks long.
            int dir=lowBack?1:-1;
            return bay.soffit(t+dir)==1 && !bay.masonryPier(t+dir) && bay.soffit(t+2*dir)==1 && !bay.masonryPier(t+2*dir)
                    ?Blocks.STONE_BRICK_STAIRS:null;
        }
        // A crown slab needs a stepped arch around it, not a flat bay between close piers.
        return bay.soffit(bay.left()+2)>1 || bay.soffit(bay.right()-1)>1?Blocks.STONE_BRICK_SLAB:null;
    }

    // The face of a stone bridge (newBuildings): its outer columns, where the arch ring and string course show.
    private static boolean dressedFace(RoadCell c,RoadMaterials palette) {
        return RoadConfig.NEW_BUILDINGS.get() && c.bridge() && c.edgeTile() && palette.supports(Blocks.POLISHED_ANDESITE);
    }

    // With road styles, a timber viaduct over a dry gully on a lesser road is a trestle.
    private static boolean trestleGully(RoadTerrain terrain,Route route) {
        if (!RoadConfig.styles()) return false;
        var importance=terrain.character(route).importance();
        return importance==RouteImportance.ORDINARY || importance==RouteImportance.MINOR;
    }

    /**
     * With road styles, what stands off the decks of this chunk's crossings once the road is laid: the eaves of a
     * covered bridge, a ford's stepping stones and a keeper's booth. Each crossing is found from its own survey, so
     * every chunk it touches builds its share. Returns true when anything was placed.
     */
    static boolean fittings(RoadTerrain terrain,List<Route> routes) {
        if (!RoadConfig.styles()) return false;
        var chunk=RoadCompat.center(terrain.level);
        var done=new HashSet<BridgeDress>();
        boolean placed=false;
        for (Route route:routes) {
            int lo=route.eastWest()?chunk.getMinBlockX():chunk.getMinBlockZ();
            var survey=terrain.survey(route);
            // A booth stands at most a few rows beyond the abutment it belongs to.
            for (int t=Math.max(route.start(),lo-FITTING_REACH);t<=Math.min(route.end(),lo+15+FITTING_REACH);t++) {
                var span=survey.span(t);
                if (span==null || span.dress()==null || !done.add(span.dress())) continue;
                placed|=span.dress().fittings(terrain,route,routes,span.palette());
            }
        }
        return placed;
    }

    private static final int FITTING_REACH=8;

    // Every face of a pier shows in an arch, so it is dressed stone right through rather than a rubble core.
    // The courses standing in the river are green with moss, the footing on dry ground is a smooth plinth,
    // and here and there a block above has cracked or gathered moss.
    private static Block ashlar(RoadCell c,BlockPos pos,boolean wet) {
        int weather=roll(c.route().route()*0x9e3779b97f4a7c15L^pos.getY(),c.p().x(),c.p().z(),100);
        if (wet) return weather<75?Blocks.MOSSY_STONE_BRICKS:Blocks.STONE_BRICKS;
        if (!c.ground().water() && pos.getY()==c.ground().y()+1) return Blocks.POLISHED_ANDESITE;
        boolean splash=pos.getY()<=c.ground().y()+3;
        if (weather<(splash?30:6)) return Blocks.MOSSY_STONE_BRICKS;
        return weather>=95?Blocks.CRACKED_STONE_BRICKS:Blocks.STONE_BRICKS;
    }
}
