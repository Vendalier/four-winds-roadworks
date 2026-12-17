package dev.fourwinds.roads;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static dev.fourwinds.roads.RoadLayout.*;

/** Finds the cheapest line between two points: an A* search over a lattice of undecorated ground heights. */
final class RouteSearch {
    static final int LATTICE=16, COARSE=64;
    private static final int MAX_EXPANSIONS=40000;
    static final int DETOUR=512;
    private static final double DETOUR_WATER=24;
    // The cost of a block of road: one on the level, growing with the square of the grade and steeply beyond one in
    // four. Water costs WATER a block, and every bridge begins with BRIDGE, so a road goes round a lake when it can.
    private static final double GRADE=60, STEEP_GRADE=0.25, STEEP=400, WATER=9, BRIDGE=180, SHORE=4, TURN=3;
    // The search is told the way is a little dearer than a level road. It then settles on a good line far sooner, at
    // the price of now and then missing a slightly better one.
    private static final double HASTE=1.5, BUDGET=8, BUDGET_BASE=900, STRAY=256;
    static final int[][] MOVES={{1,0},{0,1},{-1,0},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1},
            {2,1},{2,-1},{-2,1},{-2,-1},{1,2},{1,-2},{-1,2},{-1,-2}};
    static final int FREE=MOVES.length;
    private static final double[] HEADING=new double[MOVES.length];
    private static final double[] LENGTH=new double[FREE];
    private static final int[][] EXITS=new int[FREE+1][];
    private static final double[][] TURN_COST=new double[FREE+1][FREE];
    static {
        for (int m=0;m<FREE;m++) {
            HEADING[m]=Math.toDegrees(Math.atan2(MOVES[m][1],MOVES[m][0]));
            LENGTH[m]=Math.hypot(MOVES[m][0],MOVES[m][1]);
        }
        // Keep MOVES order: equal-cost heap entries must break ties just as in older worlds.
        for (int h=0;h<=FREE;h++) {
            int[] exits=new int[FREE];
            int n=0;
            for (int m=0;m<FREE;m++) {
                double angle=h==FREE?0:turn(h,m);
                if (angle>50) continue;
                exits[n++]=m;
                TURN_COST[h][m]=TURN*angle/22.5;
            }
            EXITS[h]=Arrays.copyOf(exits,n);
        }
    }

    private RouteSearch() {}

    /**
     * The search keeps within an ellipse round the two ends: the sum of distances to them stays below this. A short
     * link may wander well off the straight line; a long one at most STRAY blocks, which keeps the search cheap.
     */
    static double reach(double direct) {
        double half=direct/2,stray=Math.min(STRAY,direct*0.45+96);
        return 2*Math.sqrt(half*half+stray*stray);
    }

    /** How far a route between two points this far apart can stray from the straight line between them. */
    static int wander(double direct) {
        double r=reach(direct)/2,c=direct/2;
        return (int)Math.ceil(Math.sqrt(r*r-c*c))+3*LATTICE;
    }

    /** The cost of a block of road on a given grade. */
    static double gradeCost(double grade) {
        return 1+GRADE*grade*grade+(grade>STEEP_GRADE?STEEP*(grade-STEEP_GRADE):0);
    }

    // The cost of a straight stretch between any two points, sampled every eight blocks from the lattice arrays.
    static double stretch(Point p,Point q,SearchGround land) {
        double length=Math.hypot(q.x()-p.x(),q.z()-p.z());
        int pieces=Math.max(1,(int)Math.ceil(length/8));
        double cost=0,piece=length/pieces;
        boolean wasWet=land.wetAt(p.x(),p.z());
        int lastHeight=land.height(p.x(),p.z());
        for (int i=1;i<=pieces;i++) {
            double x=p.x()+(q.x()-p.x())*i/(double)pieces,z=p.z()+(q.z()-p.z())*i/(double)pieces;
            if (land.seaCell(x,z)) return Double.POSITIVE_INFINITY;
            boolean wet=land.wetAt(x,z);
            int h=land.height(x,z);
            if (wet) cost+=piece*(land.detour?DETOUR_WATER:WATER)+(wasWet?0:BRIDGE);
            else cost+=piece*(land.grade(Math.abs(h-lastHeight)/Math.max(piece,1))+(land.shoreCell(x,z)?SHORE:0))
                    +land.occupiedCell(x,z)*piece/8.0;
            wasWet=wet;
            lastHeight=h;
        }
        return cost;
    }

    // One lattice step, priced from the two ends and the point halfway, which may fall between lattice points.
    private static double step(SearchGround land,int from,int to,int i,int j,int m) {
        int g=land.spacing;
        double half=g*LENGTH[m]/2;
        double mx=(i+MOVES[m][0]/2.0)*g,mz=(j+MOVES[m][1]/2.0)*g;
        boolean wetFrom=land.is(from,SearchGround.WET),wetMid=land.wetAt(mx,mz),wetTo=land.is(to,SearchGround.WET);
        int hFrom=land.heightOf(from),hMid=land.height(mx,mz),hTo=land.heightOf(to);
        return half(land,half,wetFrom,wetMid,hFrom,hMid,land.shoreCell(mx,mz),land.occupiedCell(mx,mz))
                +half(land,half,wetMid,wetTo,hMid,hTo,land.is(to,SearchGround.SHORE),land.occupiedOf(to));
    }

    private static double half(SearchGround land,double length,boolean wasWet,boolean wet,int h0,int h1,boolean shore,int occupied) {
        if (wet) return length*(land.detour?DETOUR_WATER:WATER)+(wasWet?0:BRIDGE);
        return length*(land.grade(Math.abs(h1-h0)/length)+(shore?SHORE:0))+occupied*length/8.0;
    }

    // A long search usually touches only a narrow strip of the grid. Only those cells need
    // separate costs and parents for each incoming heading. Never share them between searches.
    private static final class Visit {
        final double remaining;
        final double[] cost=new double[FREE+1];
        final int[] parent=new int[FREE+1];
        final double[] incoming=new double[FREE];

        Visit(int x,int z,Point goal) {
            remaining=Math.hypot(goal.x()-x,goal.z()-z);
            Arrays.fill(cost,Double.POSITIVE_INFINITY);
        }
    }

    // A* over the lattice between two points that need not lie on it. The search keeps to an ellipse round the two
    // ends, so a road may wander well off the direct line, but not without limit. It remembers which way the road is
    // heading: a turn costs a little, and no step turns by more than about forty-five degrees, so a road climbing a
    // valley side doubles back in a wide hairpin rather than folding onto itself.
    static List<Point> search(Point a,Point b,SearchGround land) {
        int L=land.spacing;
        var visits=new Visit[land.w*land.h];
        var open=new Heap();
        int limit=land.detour?3*MAX_EXPANSIONS:MAX_EXPANSIONS;
        int ai=Math.floorDiv(a.x(),L),aj=Math.floorDiv(a.z(),L);
        int bi=Math.floorDiv(b.x(),L),bj=Math.floorDiv(b.z(),L);
        // Set out from whichever of the four lattice points round the start suits the way ahead.
        for (int di=0;di<=1;di++) for (int dj=0;dj<=1;dj++) {
            int c=land.cell(ai+di,aj+dj);
            if (c<0) continue;
            Point q=new Point((ai+di)*L,(aj+dj)*L);
            double g=stretch(a,q,land);
            if (g==Double.POSITIVE_INFINITY) continue;
            int s=c*(FREE+1)+FREE;
            var start=new Visit(q.x(),q.z(),b);
            visits[c]=start;
            start.cost[FREE]=g;
            start.parent[FREE]=-1;
            open.add(g+HASTE*start.remaining,s);
        }
        // A road dearer than a few times the direct distance is not worth building, so the search gives up there.
        double budget=Math.hypot(b.x()-a.x(),b.z()-a.z())*BUDGET+BUDGET_BASE;
        if (land.detour) budget=budget*2+1200;
        double best=budget;
        int arrival=-1,expansions=0;
        boolean overBudget=false;
        double closest=Double.POSITIVE_INFINITY,spent=0;
        while (open.size()>0) {
            double f=open.topKey();
            int s=open.pop();
            if (f>=best) { overBudget=true; break; }
            int c=s/(FREE+1),h=s%(FREE+1);
            int i=land.i0+c%land.w,j=land.j0+c/land.w;
            var current=visits[c];
            double g=current.cost[h],left=current.remaining;
            if (f>g+HASTE*left+1e-6) continue;
            if (++expansions>limit) {
                if (land.detour && arrival>=0) break;
                return RoutePlanner.fail("search limit");
            }
            if (left<closest) { closest=left; spent=g; }
            // Arrive from whichever of the four lattice points round the end is cheapest.
            if ((i==bi || i==bi+1) && (j==bj || j==bj+1)) {
                double total=g+stretch(new Point(i*L,j*L),b,land);
                if (total<best) { best=total; arrival=s; }
            }
            for (int m:EXITS[h]) {
                int ni=i+MOVES[m][0],nj=j+MOVES[m][1];
                int to=land.cell(ni,nj);
                if (to<0 || land.is(to,SearchGround.SEA)) continue;
                var next=visits[to];
                if (next==null) visits[to]=next=new Visit(ni*L,nj*L,b);
                // A destination and a move identify one directed edge. Its terrain price
                // stays the same when we reach the source with a different heading.
                if (next.cost[m]==Double.POSITIVE_INFINITY)
                    next.incoming[m]=step(land,c,to,i,j,m);
                double through=g+next.incoming[m]+TURN_COST[h][m];
                if (through>=next.cost[m]) continue;
                next.cost[m]=through;
                next.parent[m]=s;
                open.add(through+HASTE*next.remaining,to*(FREE+1)+m);
            }
        }
        if (arrival<0) {
            String reason=overBudget?"search budget":land.sawSea?"search none at sea":"search none";
            return RoutePlanner.fail((L>LATTICE?"coarse ":"fine ")+reason
                    +" closest "+(int)closest+" at cost "+(int)spent+" of "+(int)budget+" after "+expansions);
        }
        var line=new ArrayList<Point>();
        line.add(b);
        for (int s=arrival;s>=0;) {
            int c=s/(FREE+1);
            var p=new Point((land.i0+c%land.w)*L,(land.j0+c/land.w)*L);
            if (!p.equals(line.get(line.size()-1))) line.add(p);
            s=visits[c].parent[s%(FREE+1)];
        }
        line.add(a);
        Collections.reverse(line);
        return line;
    }

    /** A binary min-heap of search states keyed by their estimated total cost. */
    static final class Heap {
        private double[] keys=new double[1024];
        private int[] values=new int[1024];
        private int size;
        int size() { return size; }
        double topKey() { return keys[0]; }
        void add(double key,int value) {
            if (size==keys.length) { keys=Arrays.copyOf(keys,size*2); values=Arrays.copyOf(values,size*2); }
            int i=size++;
            while (i>0) {
                int up=(i-1)/2;
                if (keys[up]<=key) break;
                keys[i]=keys[up]; values[i]=values[up]; i=up;
            }
            keys[i]=key; values[i]=value;
        }
        int pop() {
            int top=values[0];
            double key=keys[--size];
            int value=values[size],i=0;
            while (true) {
                int child=2*i+1;
                if (child>=size) break;
                if (child+1<size && keys[child+1]<keys[child]) child++;
                if (keys[child]>=key) break;
                keys[i]=keys[child]; values[i]=values[child]; i=child;
            }
            keys[i]=key; values[i]=value;
            return top;
        }
    }

    static double turn(int from,int to) {
        double d=Math.abs(HEADING[from]-HEADING[to])%360;
        return Math.min(d,360-d);
    }
}
