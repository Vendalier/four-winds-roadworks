package dev.fourwinds.roads;

import java.util.ArrayList;
import java.util.List;
import static dev.fourwinds.roads.RoadLayout.Point;

/**
 * Roads that share their way (network 2, {@link RoadForks}): a road that would run beside a greater road into the same
 * crossroads forks off it instead, keeps its own blocks up to the fork, ends on the greater road clear of its bridge,
 * and comes out the same every time. A road that only meets the other at the crossroads is left alone.
 */
final class RoadForkCheck {
    private RoadForkCheck() {}

    private static final Point CROSSROADS=new Point(0,0), WEST=new Point(-800,-100), VILLAGE=new Point(-700,200);
    private static final RoadForks.Site DRY=(p,y)->true;

    static void check() {
        // The trunk road from the crossroads west, and a road from a village that comes alongside it, 12 blocks off,
        // for its last 300 blocks into the crossroads.
        var trunk=new RoadForks.Line(road(100,Route.Tier.TRUNK,place(Route.End.WAYPOINT,CROSSROADS),place(Route.End.WAYPOINT,WEST),
                CROSSROADS,WEST).get(0).chain());
        var lane=road(200,Route.Tier.LANE,place(Route.End.VILLAGE,VILLAGE),place(Route.End.WAYPOINT,CROSSROADS),
                VILLAGE,new Point(-360,-33),new Point(-60,4),CROSSROADS);
        var line=new RoadForks.Line(lane.get(0).chain());
        var fork=RoadForks.branch(line,false,CROSSROADS,VILLAGE,trunk,WEST,level(-1),DRY,false);
        assert fork!=null : "a road running beside the trunk road into the crossroads does not fork: "+RoadForks.WHY.get();
        assert !fork.atHead();
        assert trunk.chain.index(fork.onto())>=0 : "the fork does not end on the trunk road";
        assert fork.junction().distanceTo(CROSSROADS)>=RoadForks.CLEAR_OF_PLACE : "the fork is in the crossroads";
        // It leaves where the two first come side by side, not at the crossroads.
        assert line.points[fork.keep()].x()<-250 : "the road forks late, at "+line.points[fork.keep()].x();
        assert fork.branch().size()<=RoadForks.REACH : "the branch is "+fork.branch().size()+" blocks long";
        checkBounds(line,fork);
        var again=RoadForks.branch(new RoadForks.Line(lane.get(0).chain()),false,CROSSROADS,VILLAGE,trunk,WEST,level(-1),DRY,false);
        assert again!=null && again.keep()==fork.keep() && again.junction().equals(fork.junction()) && again.branch().equals(fork.branch())
                : "the fork is not always the same";

        var built=RoadForks.assemble(line,null,fork,7);
        var road=built.get(0).chain();
        assert road.head().equals(lane.get(0).chain().head()) : "the village end moved";
        assert road.tail().kind()==Route.End.TEE && road.tail().point().equals(fork.junction()) : "the road does not end on the trunk road";
        assert road.tail().target().equals(CROSSROADS) : "the signpost at the fork no longer names the crossroads";
        var kept=new RoadForks.Line(road);
        for (int i=0;i<=fork.keep();i++)
            assert kept.points[i].equals(line.points[i]) && kept.elevation(i)==line.elevation(i) : "the road moved before the fork, at "+i;
        assert kept.size()==fork.keep()+fork.branch().size() : "the branch is not joined to the road";
        for (int i=1;i<kept.size();i++) {
            Point a=kept.points[i-1],b=kept.points[i];
            assert Math.abs(a.x()-b.x())<=1 && Math.abs(a.z()-b.z())<=1 : "the forked road has a gap at "+i;
        }
        for (Route leg:built) assert leg.length()>=2;

        // A bridge on the trunk road where the fork would land: the fork lands clear of it, or not at all.
        int bridge=fork.junction().x();
        var bridged=RoadForks.branch(line,false,CROSSROADS,VILLAGE,trunk,WEST,level(bridge),DRY,false);
        assert bridged==null || Math.abs(bridged.junction().x()-bridge)>12 : "the fork lands on the bridge";

        // Over water there is no branch.
        assert RoadForks.branch(line,false,CROSSROADS,VILLAGE,trunk,WEST,level(-1),(p,y)->false,false)==null : "a branch across water";

        // A road that comes in from the north and meets the trunk road only at the crossroads keeps its way.
        var north=road(300,Route.Tier.LANE,place(Route.End.VILLAGE,new Point(-100,-700)),place(Route.End.WAYPOINT,CROSSROADS),
                new Point(-100,-700),CROSSROADS);
        assert RoadForks.branch(new RoadForks.Line(north.get(0).chain()),false,CROSSROADS,new Point(-100,-700),trunk,WEST,level(-1),DRY,false)==null
                : "a road that does not share the trunk road's way forks";

        // A track to a landmark that leaves the crossroads away from the trunk road and comes beside it only on its far
        // half. Nothing forks at a landmark, so it may fork there too: it ends on the trunk road, well out of the crossroads.
        var landmark=new Point(-560,-80);
        var track=road(500,Route.Tier.TRACK,place(Route.End.LANDMARK,landmark),place(Route.End.WAYPOINT,CROSSROADS),
                landmark,new Point(-500,-50),new Point(-250,-19),new Point(-150,60),CROSSROADS);
        var trackLine=new RoadForks.Line(track.get(0).chain());
        assert RoadForks.branch(trackLine,false,CROSSROADS,landmark,trunk,WEST,level(-1),DRY,false)==null
                : "a road forks on the half away from its place";
        var far=RoadForks.branch(trackLine,false,CROSSROADS,landmark,trunk,WEST,level(-1),DRY,true);
        assert far!=null : "a track beside the trunk road on its far half does not fork: "+RoadForks.WHY.get();
        assert trunk.chain.index(far.onto())>=0 && far.junction().x()<-250 : "the track's fork is not out on the trunk road";
        assert far.junction().x()>-400 : "the track's fork lands on the trunk road's far half";
        checkBounds(trackLine,far);

        // An added road heading east beside the trunk road ends on it, at a slant, ahead of where it came alongside.
        var added=road(400,Route.Tier.TRACK,place(Route.End.WAYPOINT,new Point(-760,-40)),place(Route.End.WAYPOINT,CROSSROADS),
                new Point(-760,-40),new Point(-600,-60),new Point(-200,-13),CROSSROADS);
        var addedLine=new RoadForks.Line(added.get(0).chain());
        var side=RoadForks.alongside(addedLine,List.of(trunk),level(-1),DRY);
        assert side!=null : "an added road running beside the trunk road does not end on it";
        assert side.junction().x()>addedLine.points[side.keep()].x() : "the added road joins the trunk road backwards";
        checkBounds(addedLine,side);
    }

    // A tile containing just the new branch must still find its uncut road in the initial search.
    private static void checkBounds(RoadForks.Line line,RoadForks.Fork fork) {
        var leg=line.leg(fork.keep());
        for (Point point:fork.branch())
            assert leg.near(point.x(),point.z(),RoadForks.BRANCH_BOUNDS) : "fork outside the search at "+point;
    }

    // A road along the corners given, level at 70, in legs as the planner lays them.
    private static List<Route> road(int id,Route.Tier tier,Route.Terminal head,Route.Terminal tail,Point... corners) {
        var blocks=RouteLine.raster(List.of(corners));
        int n=blocks.size(),count=(n-1+RoutePlanner.STEP-1)/RoutePlanner.STEP+1;
        int[] stations=new int[count],elevations=new int[count];
        for (int i=0;i<count;i++) { stations[i]=Math.min(i*RoutePlanner.STEP,n-1); elevations[i]=70; }
        var plans=RoutePlanner.legs(blocks,stations,elevations);
        var chain=new RouteChain(head,tail,tier);
        var out=new ArrayList<Route>();
        for (int i=0;i<plans.size();i++) {
            var leg=plans.get(i);
            var in=i==0?head:new Route.Terminal(Route.End.JUNCTION,leg.near(),70,head.target(),head.label());
            var to=i==plans.size()-1?tail:new Route.Terminal(Route.End.JUNCTION,leg.far(),70,tail.target(),tail.label());
            var route=new Route(id+i,tier,leg.eastWest(),leg.start(),leg.centers(),leg.stations(),leg.elevations(),
                    leg.reversed()?to:in,leg.reversed()?in:to,chain);
            chain.add(route,leg.reversed());
            out.add(route);
        }
        return out;
    }

    private static Route.Terminal place(Route.End kind,Point at) { return new Route.Terminal(kind,at,70,at,kind.name().toLowerCase()); }

    // Level roads at 70, with a bridge round x when x is not -1.
    private static RoadForks.Lanes level(int bridge) {
        return new RoadForks.Lanes() {
            @Override public boolean raised(Route road,int t) {
                if (bridge==-1) return false;
                Point p=road.point(t,0);
                return Math.abs(p.x()-bridge)<=10;
            }
            @Override public int grade(Route road,int t) { return 70; }
            @Override public int quality(Route road,int t) { return 0; }
        };
    }
}
