package dev.fourwinds.roads;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static dev.fourwinds.roads.RoadLayout.*;

/**
 * Where two roads would run side by side, one forks off the other instead ({@link RoadNetwork}, network 2). Plain
 * Java, worked out from the plans alone: a road keeps every block of its own line up to the fork, and a short
 * slanting branch joins it to the other road there, ending on it as a side road ends on a trunk road (a
 * {@link Route.End#TEE}). The other road is not changed.
 */
final class RoadForks {
    /** Two roads this close (blocks between centre lines) are side by side. */
    static final int SIDE_BY_SIDE=20;
    /** A road this long beside another shares it. */
    static final int SHARED=64;
    /** Near a village or crossroads the roads meet anyway, as {@code parallel.py} counts them. */
    static final int CLEAR_OF_PLACE=56;
    /** How far a branch may reach beyond the planned line of its road, for the tiles that must lay it. */
    static final int REACH=48;
    private static final int JOIN_RADIUS=SIDE_BY_SIDE+4, EXTRA_SLANT=16;
    // A branch starts on the old line, reaches a stem within JOIN_RADIUS and runs at
    // most JOIN_RADIUS + EXTRA_SLANT more rows along it. Each row moves at most one block per axis.
    static final int BRANCH_BOUNDS=2*JOIN_RADIUS+EXTRA_SLANT;
    private static final int TRIES=3, TRY_STEP=24, FIRST_SLANT=8, CLEAR_OF_BEND=6, CLEAR_OF_BRIDGE=12, CUT=6, BANK=5;

    private RoadForks() {}

    /** Development aid, with -Dfourwinds.timeLinks: why the last fork asked for on this thread did not fit. */
    static final ThreadLocal<String> WHY=new ThreadLocal<>();

    /** The ground a branch is laid on: true when a branch at grade {@code y} may pass this block. */
    interface Site { boolean fits(Point p,int y); }

    /** What the survey of a road says at one of its rows ({@link RouteSurvey}). */
    interface Lanes {
        boolean raised(Route road,int t);
        int grade(Route road,int t);
        int quality(Route road,int t);
    }

    /** A road's centre line in the order of travel: each block once, with the leg and row it lies on. */
    static final class Line {
        final RouteChain chain;
        final Point[] points;
        final int[] legs,rows;

        Line(RouteChain chain) {
            this.chain=chain;
            int n=chain.length();
            points=new Point[n];
            legs=new int[n];
            rows=new int[n];
            for (int i=0;i<chain.legCount();i++) {
                var leg=chain.leg(i);
                for (int s=chain.from(i);s<chain.from(i)+leg.length() && s<n;s++) {
                    int t=chain.row(i,s);
                    points[s]=leg.point(t,0);
                    legs[s]=i;
                    rows[s]=t;
                }
            }
        }

        int size() { return points.length; }
        Route leg(int i) { return chain.leg(legs[i]); }
        int elevation(int i) { return leg(i).elevation(rows[i]); }
    }

    /**
     * A road's fork: it keeps its line from {@code keep} on (at its head) or up to {@code keep} (at its tail), and
     * {@code branch} joins that end to {@code onto} at {@code junction}, row {@code row}, grade {@code grade}.
     * {@code branch} runs from the kept end to the junction, with the grade of each block in {@code heights}.
     */
    record Fork(boolean atHead,int keep,List<Point> branch,int[] heights,Route onto,int row,Point junction,int grade) {}

    // Every block of some roads, found by position.
    private static final class Index {
        private record Entry(Line line,int at) {}
        private final Map<Long,List<Entry>> cells=new HashMap<>();

        void add(Line line,int at) {
            Point p=line.points[at];
            cells.computeIfAbsent(cell(p.x()>>4,p.z()>>4),k->new ArrayList<>()).add(new Entry(line,at));
        }

        // The nearest block within reach, or null.
        Entry nearest(Point p,int reach) {
            Entry best=null;
            long bestDistance=(long)reach*reach;
            for (int cx=(p.x()-reach)>>4;cx<=(p.x()+reach)>>4;cx++)
                for (int cz=(p.z()-reach)>>4;cz<=(p.z()+reach)>>4;cz++)
                    for (Entry e:cells.getOrDefault(cell(cx,cz),List.of())) {
                        long d=distance2(p,e.line.points[e.at]);
                        if (d<bestDistance || d==bestDistance && best!=null && better(e,best)) { best=e; bestDistance=d; }
                    }
            return best;
        }

        // Ties fall to the same road and row whatever order the blocks were added in.
        private static boolean better(Entry a,Entry b) {
            int ra=a.line.chain.leg(0).route(),rb=b.line.chain.leg(0).route();
            return ra!=rb?ra<rb:a.at<b.at;
        }

        private static long cell(int x,int z) { return (long)x<<32^(z&0xffffffffL); }
    }

    /**
     * The fork of road {@code j} at the place it serves at its head ({@code atHead}) or tail: where, on its half nearest
     * the place, it runs beside {@code stem} for {@link #SHARED} blocks or more. With {@code whole}, for a road whose
     * other end never forks (a track to a landmark), on all of it but the last blocks before that end. Only the stem's
     * own half nearest the place is read. Null when the roads do not share their way or no branch fits.
     */
    static Fork branch(Line j,boolean atHead,Point place,Point other,Line stem,Point stemOther,
            Lanes lanes,Site site,boolean whole) {
        var index=new Index();
        for (int s=0;s<stem.size();s++) {
            Point p=stem.points[s];
            if (distance2(p,place)<distance2(p,stemOther) && p.distanceTo(place)>=CLEAR_OF_PLACE) index.add(stem,s);
        }
        int n=j.size(),shared=0,last=-1;
        for (int i=0;i<n;i++) {
            Point p=j.points[atHead?i:n-1-i];
            if (whole?p.distanceTo(other)<CLEAR_OF_PLACE:distance2(p,place)>=distance2(p,other)) break;
            if (p.distanceTo(place)<CLEAR_OF_PLACE) continue;
            if (index.nearest(p,SIDE_BY_SIDE)!=null) { shared++; last=i; }
        }
        if (shared<SHARED) { WHY.set(shared==0?null:"shared "+shared); return null; }
        WHY.set("shared "+shared+" no branch");
        // Toward the place along the stem: the way the two roads run together.
        int toward=stem.chain.head().target().equals(place)?-1:1;
        for (int k=0;k<TRIES;k++) {
            int i=last-k*TRY_STEP;
            if (i<0) break;
            int at=atHead?i:n-1-i;
            Point p=j.points[at];
            if (p.distanceTo(place)<CLEAR_OF_PLACE) break;
            var fork=join(j,at,!atHead,index.nearest(p,JOIN_RADIUS),toward,place,lanes,site,false);
            if (fork!=null) return new Fork(atHead,at,fork.branch,fork.heights,fork.onto,fork.row,fork.junction,fork.grade);
        }
        return null;
    }

    /**
     * The fork of an added road that comes alongside one of {@code roads} on its way: at the first block from which it
     * runs beside that road for {@link #SHARED} blocks. It keeps its line to there and ends on that road. Null when it
     * never runs beside one or no branch fits.
     */
    static Fork alongside(Line j,List<Line> roads,Lanes lanes,Site site) {
        var index=new Index();
        for (Line road:roads) for (int s=0;s<road.size();s++) index.add(road,s);
        int n=j.size();
        Point start=j.points[0];
        Line runRoad=null;
        int runStart=-1,gap=0;
        for (int i=0;i<n;i++) {
            Point p=j.points[i];
            var near=p.distanceTo(start)<CLEAR_OF_PLACE?null:index.nearest(p,SIDE_BY_SIDE);
            Line road=near==null?null:near.line;
            if (road!=null && runRoad!=null && road!=runRoad && passesNear(runRoad,p)) road=runRoad;
            if (road!=null && road==runRoad) gap=0;
            else if (road==null && runRoad!=null && ++gap<=8) continue;
            else { runRoad=road; runStart=i; gap=0; }
            if (runRoad!=null && i-runStart+1>=SHARED) {
                for (int k=0;k<TRIES;k++) {
                    int at=runStart+k*TRY_STEP;
                    if (at>=n-1) break;
                    var e=nearestOn(runRoad,j.points[at],JOIN_RADIUS);
                    if (e<0) continue;
                    var ahead=nearestOn(runRoad,j.points[Math.min(n-1,at+16)],SIDE_BY_SIDE+24);
                    int toward=ahead<0 || ahead>=e?1:-1;
                    var entry=new Index.Entry(runRoad,e);
                    var fork=join(j,at,true,entry,toward,null,lanes,site,true);
                    if (fork!=null) return fork;
                }
                return null;
            }
        }
        return null;
    }

    // True when the road still passes within side-by-side reach of a point.
    private static boolean passesNear(Line road,Point p) { return nearestOn(road,p,SIDE_BY_SIDE)>=0; }

    private static int nearestOn(Line road,Point p,int reach) {
        int best=-1;
        long bestDistance=(long)reach*reach;
        for (int s=0;s<road.size();s++) {
            long d=distance2(p,road.points[s]);
            if (d<bestDistance) { best=s; bestDistance=d; }
        }
        return best;
    }

    /**
     * The branch from block {@code at} of road j to the road of {@code near}, which it reaches a little further along
     * in direction {@code toward}, so the two meet at a slant. {@code keepsHead}: the road keeps its blocks up to
     * {@code at}, so the branch leaves from its tail end.
     */
    private static Fork join(Line j,int at,boolean keepsHead,Index.Entry near,int toward,Point place,
            Lanes lanes,Site site,boolean added) {
        if (near==null) return null;
        Point from=j.points[at];
        Line stem=near.line;
        double across=Math.sqrt(distance2(from,stem.points[near.at]));
        int slant=Math.max(FIRST_SLANT,(int)Math.round(across));
        int fromGrade=j.elevation(at);
        int steep=j.leg(at).width()>=5?3:4;
        for (int extra=0;extra<=EXTRA_SLANT;extra+=8) {
            int s=near.at+toward*(slant+extra);
            if (s<0 || s>=stem.size()) { why("off the road"); break; }
            Point to=stem.points[s];
            if (place!=null && to.distanceTo(place)<CLEAR_OF_PLACE) { why("at the place"); continue; }
            var onto=stem.leg(s);
            int row=stem.rows[s];
            if (onto.fromEnd(row)<CLEAR_OF_BEND) { why("bend"); continue; }
            boolean clear=true;
            for (int d=-CLEAR_OF_BRIDGE;d<=CLEAR_OF_BRIDGE && clear;d+=4) clear=!lanes.raised(onto,row+d);
            // An added road keeps its trodden mouth off dressed stone, as where it ends on a road it crosses.
            for (int d=-8;d<=8 && clear && added;d++) clear=lanes.quality(onto,row+d)<(DRESSED_STONE-1)*FADE;
            if (!clear) { why("bridge"); continue; }
            int grade=lanes.grade(onto,row);
            var branch=RouteLine.raster(List.of(from,to));
            int n=branch.size();
            if (n<3 || Math.abs(grade-fromGrade)>((n-1)*steep+4)/8+1) { why("climb "+(grade-fromGrade)+" in "+n); continue; }
            int[] heights=new int[n];
            boolean fits=true;
            for (int k=0;k<n && fits;k++) {
                heights[k]=(int)Math.round(fromGrade+(grade-fromGrade)*k/(double)(n-1));
                fits=k<2 || k>n-3 || site.fits(branch.get(k),heights[k]);
            }
            if (fits) return new Fork(!keepsHead,at,List.copyOf(branch),heights,onto,row,to,grade);
            why("ground");
        }
        return null;
    }

    private static void why(String reason) {
        String was=WHY.get();
        WHY.set(was==null?reason:was+","+reason);
    }

    /** True when the ground suits a branch at grade y: dry, and no deeper cutting or higher bank than a few blocks. */
    static boolean ground(int surface,int y) {
        return !Column.wet(surface) && Column.top(surface)-y<=CUT && y-Column.top(surface)<=BANK;
    }

    /**
     * The road j becomes with its forks: its own legs between them, cut where a fork leaves, and the branches. Each
     * branch ends on the other road at a TEE that keeps the place the road was planned to as its target. Legs get new
     * numbers from {@code salt}.
     */
    static List<Route> assemble(Line j,Fork head,Fork tail,long salt) {
        var old=j.chain;
        int n=j.size(),lo=head==null?0:head.keep(),hi=tail==null?n-1:tail.keep();
        var headEnd=head==null?old.head():new Route.Terminal(Route.End.TEE,head.junction(),head.grade(),old.head().target(),old.head().label());
        var tailEnd=tail==null?old.tail():new Route.Terminal(Route.End.TEE,tail.junction(),tail.grade(),old.tail().target(),old.tail().label());
        var road=new RouteChain(headEnd,tailEnd,old.tier()).plan(old.plan()+"+fork");
        var out=new ArrayList<Route>();
        long[] next={salt};
        if (head!=null)
            branch(reversed(head.branch()),reversed(head.heights()),headEnd,junction(j,lo,tailEnd),old.tier(),road,next,out);
        for (int i=0;i<old.legCount();i++) {
            var leg=old.leg(i);
            boolean turned=old.reversed(i);
            int a=Math.max(lo,old.from(i)),b=Math.min(hi,old.from(i)+leg.length()-1);
            if (b<=a) continue;
            var enter=a==lo && head!=null?junction(j,a,headEnd):a==old.from(i)?(turned?leg.last():leg.first()):junction(j,a,headEnd);
            var leave=b==hi && tail!=null?junction(j,b,tailEnd):b==old.from(i)+leg.length()-1?(turned?leg.first():leg.last()):junction(j,b,tailEnd);
            int ra=old.row(i,a),rb=old.row(i,b);
            var cut=leg.cut(Math.min(ra,rb),Math.max(ra,rb),id(next),turned?leave:enter,turned?enter:leave,road);
            road.add(cut,turned);
            out.add(cut);
        }
        if (tail!=null) branch(tail.branch(),tail.heights(),junction(j,hi,headEnd),tailEnd,old.tier(),road,next,out);
        return List.copyOf(out);
    }

    private static Route.Terminal junction(Line j,int at,Route.Terminal toward) {
        return new Route.Terminal(Route.End.JUNCTION,j.points[at],j.elevation(at),toward.target(),toward.label());
    }

    // Lays a branch's blocks as legs, from enter to leave, as the planner lays a road's line.
    private static void branch(List<Point> blocks,int[] heights,Route.Terminal enter,Route.Terminal leave,Route.Tier tier,
            RouteChain road,long[] next,List<Route> out) {
        int n=blocks.size(),count=(n-1+RoutePlanner.STEP-1)/RoutePlanner.STEP+1;
        int[] stations=new int[count],elevations=new int[count];
        for (int i=0;i<count;i++) {
            int k=Math.min(i*RoutePlanner.STEP,n-1);
            stations[i]=k;
            elevations[i]=heights[k];
        }
        var legs=RoutePlanner.legs(blocks,stations,elevations);
        for (int i=0;i<legs.size();i++) {
            var leg=legs.get(i);
            var in=i==0?enter:new Route.Terminal(Route.End.JUNCTION,leg.near(),leg.height(leg.near()),enter.target(),enter.label());
            var to=i==legs.size()-1?leave:new Route.Terminal(Route.End.JUNCTION,leg.far(),leg.height(leg.far()),leave.target(),leave.label());
            var route=new Route(id(next),tier,leg.eastWest(),leg.start(),leg.centers(),leg.stations(),leg.elevations(),
                    leg.reversed()?to:in,leg.reversed()?in:to,road);
            road.add(route,leg.reversed());
            out.add(route);
        }
    }

    // As Places does it; Places itself needs the game.
    private static long distance2(Point a,Point b) {
        long dx=a.x()-b.x(),dz=a.z()-b.z();
        return dx*dx+dz*dz;
    }

    private static long mix(long z) {
        z=(z^(z>>>30))*0xbf58476d1ce4e5b9L;
        z=(z^(z>>>27))*0x94d049bb133111ebL;
        return z^(z>>>31);
    }

    private static int id(long[] next) { return (int)mix(next[0]++); }

    private static List<Point> reversed(List<Point> list) {
        var out=new ArrayList<>(list);
        java.util.Collections.reverse(out);
        return out;
    }

    private static int[] reversed(int[] a) {
        int[] out=new int[a.length];
        for (int i=0;i<a.length;i++) out[i]=a[a.length-1-i];
        return out;
    }
}
