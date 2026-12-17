package dev.fourwinds.roads;

import dev.fourwinds.roads.Places.Hub;
import dev.fourwinds.roads.RoadLayout.Point;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.*; // on demand: 1.16.5 has its own Logger, see ports/README.md

/**
 * The changes a player made to the road plan of a world before it had any land: crossroads put down, roads added
 * between two places, side roads from a place to a road, and roads taken out. Kept one to a line in
 * {@code data/fourwindsroadworks/edits.txt}, where a person can read them:
 *
 * <pre>
 * node 120 -340                      a crossroads, joined to its neighbours like any other
 * road 120 -340 to 900 210           a road between the places at these two centres
 * branch 512 64 to link 300 -100 700 -80   a side road from a place to the road of a link
 * cut link 300 -100 700 -80          the road between two places is not built
 * cut onward 300 -100                the added road of a place (climb, forgotten, onward, distant) is not built
 * path road 300 -90 to 512 140 as track   a road between two points, here from a spot on a road to open land: a track
 * </pre>
 *
 * Places are named by their centres, which come from the seed alone. A world with no file plans exactly as before.
 */
final class PlanEdits {
    static final String FILE="edits.txt";
    static final PlanEdits NONE=new PlanEdits(List.of());

    enum Type { NODE, ROAD, BRANCH, CUT, PATH }

    /** In {@link Edit#tees}: the end of a path at {@code at}, or at {@code to}, is a spot on a road it joins. */
    static final int AT_ROAD=1, TO_ROAD=2;

    /** The roads a branch or a cut can name: an ordinary link between two places, or a place's added road. */
    static final List<String> LINES=List.of("link","road","climb","forgotten","onward","distant");

    /**
     * One road of the plan, as the remove and branch tools name it: {@code line} and its places. A link or a road
     * added here has two places, an added road one ({@code b} null).
     */
    record RoadRef(String line,Point a,Point b) {
        String text() { return line+" "+a.x()+" "+a.z()+(b==null?"":" "+b.x()+" "+b.z()); }
        boolean names(String line,Point x,Point y) {
            if (!this.line.equals(line)) return false;
            if (b==null) return y==null && a.equals(x);
            return y!=null && (a.equals(x) && b.equals(y) || a.equals(y) && b.equals(x));
        }
    }

    /**
     * One change. {@code at} is the node, the road's first place, the branch's place or the path's first end; {@code to}
     * the road's other place or the path's other end. {@code tees} says which ends of a path join a road, and
     * {@code tier} what road it is: a track, a lane or a trunk road; null for a lane, as before there was a choice.
     */
    record Edit(Type type,Point at,Point to,RoadRef road,int tees,Route.Tier tier,List<Point> via) {
        Edit { via=List.copyOf(via); }
        Edit(Type type,Point at,Point to,RoadRef road,int tees,Route.Tier tier) { this(type,at,to,road,tees,tier,List.of()); }
        Edit(Type type,Point at,Point to,RoadRef road) { this(type,at,to,road,0,null); }

        // Tee flags can change just because the second click now hits the first road.
        boolean samePath(Edit other) {
            if (type!=Type.PATH || other.type!=Type.PATH) return equals(other);
            if (!java.util.Objects.equals(road,other.road) || via.size()!=other.via.size()) return false;
            if (at.equals(other.at) && to.equals(other.to)) return via.equals(other.via);
            if (!at.equals(other.to) || !to.equals(other.at)) return false;
            for (int i=0;i<via.size();i++) if (!via.get(i).equals(other.via.get(via.size()-i-1))) return false;
            return true;
        }

        boolean atRoad() { return (tees&AT_ROAD)!=0; }
        boolean toRoad() { return (tees&TO_ROAD)!=0; }

        private String waypoints() {
            var s=new StringBuilder();
            for (Point p:via) s.append(" via ").append(p.x()).append(' ').append(p.z());
            return s.toString();
        }

        String text() {
            return switch (type) {
                case NODE -> "node "+at.x()+" "+at.z();
                case ROAD -> "road "+at.x()+" "+at.z()+" to "+to.x()+" "+to.z();
                case BRANCH -> "branch "+at.x()+" "+at.z()+" to "+road.text();
                case CUT -> "cut "+road.text();
                case PATH -> "path "+(atRoad()?"road ":"")+at.x()+" "+at.z()+" to "+(toRoad()?"road ":"")+to.x()+" "+to.z()
                        +waypoints()+(tier==null?"":" as "+tier.name().toLowerCase(Locale.ROOT))
                        +(road==null?"":" replaces "+road.text());
            };
        }
    }

    final List<Edit> list;

    PlanEdits(List<Edit> list) { this.list=List.copyOf(list); }

    boolean isEmpty() { return list.isEmpty(); }

    /** The crossroads put down. */
    List<Point> nodes() {
        var out=new ArrayList<Point>();
        for (Edit e:list) if (e.type()==Type.NODE) out.add(e.at());
        return out;
    }

    /** Every change but the roads drawn between two points. */
    List<Edit> besidesPaths() {
        var out=new ArrayList<Edit>();
        for (Edit e:list) if (e.type()!=Type.PATH) out.add(e);
        return out;
    }

    /** The changes that shape the network itself: all but the roads drawn between two points and the roads taken out. */
    List<Edit> besidesPathsAndCuts() {
        var out=new ArrayList<Edit>();
        for (Edit e:list) if (e.type()!=Type.PATH && e.type()!=Type.CUT) out.add(e);
        return out;
    }

    List<Edit> of(Type type) {
        var out=new ArrayList<Edit>();
        for (Edit e:list) if (e.type()==type) out.add(e);
        return out;
    }

    /** Both a cut and a replacement suppress the original generated connection. */
    List<RoadRef> suppressed() {
        var out=new ArrayList<RoadRef>();
        for (Edit e:list) if (e.type()==Type.CUT || e.type()==Type.PATH && e.road()!=null) out.add(e.road());
        return out;
    }

    /** True when the road of {@code line} between these places, or of this place ({@code b} null), is taken out. */
    boolean cut(String line,Hub a,Hub b) {
        if (list.isEmpty()) return false;
        Point x=a.center(),y=b==null?null:b.center();
        for (Edit e:list) if ((e.type()==Type.CUT || e.type()==Type.PATH && e.road()!=null) && e.road().names(line,x,y)) return true;
        return false;
    }

    /** True when a road between these two places was added here. */
    boolean forced(Hub a,Hub b) {
        if (list.isEmpty()) return false;
        for (Edit e:list)
            if (e.type()==Type.ROAD && (e.at().equals(a.center()) && e.to().equals(b.center())
                    || e.at().equals(b.center()) && e.to().equals(a.center()))) return true;
        return false;
    }

    // ---- the file ------------------------------------------------------------------------------------------

    static PlanEdits read(Path folder) {
        if (folder==null) return NONE;
        Path file=folder.resolve(FILE);
        if (!Files.isRegularFile(file)) return NONE;
        try {
            var edits=new ArrayList<Edit>();
            int number=0;
            for (String line:Files.readAllLines(file,StandardCharsets.UTF_8)) {
                number++;
                String text=line.strip();
                if (text.isEmpty() || text.startsWith("#")) continue;
                Edit e=parse(text);
                if (e==null) LoggerFactory.getLogger("Four Winds Roadworks").warn("{} line {}: not understood, left out: {}",file,number,text);
                else edits.add(e);
            }
            return edits.isEmpty()?NONE:new PlanEdits(edits);
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("Four Winds Roadworks").error("Could not read {}; the road plan is made without its changes",file,e);
            return NONE;
        }
    }

    static void write(Path folder,List<Edit> edits) throws IOException {
        Path file=folder.resolve(FILE);
        if (edits.isEmpty()) { Files.deleteIfExists(file); return; }
        var lines=new ArrayList<String>();
        lines.add("# Four Winds Roadworks: changes to the road plan of this world, made in the preview before it had any land.");
        lines.add("# node X Z: a crossroads. road X Z to X Z: a road between the places at these centres.");
        lines.add("# branch X Z to <road>: a side road from a place to a road. cut <road>: that road is not built.");
        lines.add("# <road> is link X Z X Z (between two places) or climb, forgotten, onward or distant X Z (the added road of a place).");
        lines.add("# path [road] X Z to [road] X Z [via X Z ...] [as track|lane|trunk] [replaces <road>]: a road between two points; \"road\" marks an end on a road it joins.");
        lines.add("# Changed once the world has land, the roads of new land would no longer meet the roads already built.");
        for (Edit e:edits) lines.add(e.text());
        Files.createDirectories(folder);
        Path temp=folder.resolve(FILE+".tmp");
        Files.write(temp,lines,StandardCharsets.UTF_8);
        replace(temp,file);
    }

    static void replace(Path temp,Path file) throws IOException {
        try {
            Files.move(temp,file,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(temp,file,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** One line of the file, or null when it is not understood. */
    static Edit parse(String text) {
        String[] w=text.trim().toLowerCase(Locale.ROOT).split("\\s+");
        try {
            switch (w[0]) {
                case "node":
                    if (w.length!=3) return null;
                    return new Edit(Type.NODE,point(w,1),null,null);
                case "road":
                    if (w.length!=6 || !w[3].equals("to")) return null;
                    return new Edit(Type.ROAD,point(w,1),point(w,4),null);
                case "branch": {
                    if (w.length<5 || !w[3].equals("to")) return null;
                    RoadRef road=ref(w,4);
                    return road==null?null:new Edit(Type.BRANCH,point(w,1),null,road);
                }
                case "cut": {
                    RoadRef road=ref(w,1);
                    return road==null?null:new Edit(Type.CUT,null,null,road);
                }
                case "path": {
                    int i=1,tees=0;
                    if (w[i].equals("road")) { tees|=AT_ROAD; i++; }
                    Point a=point(w,i);
                    i+=2;
                    if (!w[i].equals("to")) return null;
                    i++;
                    if (w[i].equals("road")) { tees|=TO_ROAD; i++; }
                    Point b=point(w,i);
                    i+=2;
                    var via=new ArrayList<Point>();
                    while (i<w.length && w[i].equals("via")) {
                        via.add(point(w,i+1));
                        i+=3;
                    }
                    Route.Tier tier=null;
                    if (w.length>=i+2 && w[i].equals("as")) { tier=Route.Tier.valueOf(w[i+1].toUpperCase(Locale.ROOT)); i+=2; }
                    RoadRef replaces=null;
                    if (i<w.length && w[i].equals("replaces")) {
                        replaces=ref(w,i+1);
                        if (replaces==null) return null;
                        i=w.length;
                    }
                    if (w.length!=i || a.equals(b)) return null;
                    return new Edit(Type.PATH,a,b,replaces,tees,tier,via);
                }
                default: return null;
            }
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
            return null;
        }
    }

    private static RoadRef ref(String[] w,int i) {
        String line=w[i];
        if (!LINES.contains(line)) return null;
        boolean pair=line.equals("link") || line.equals("road");
        if (w.length!=i+(pair?5:3)) return null;
        return new RoadRef(line.equals("road")?"link":line,point(w,i+1),pair?point(w,i+3):null);
    }

    static Point point(String[] w,int i) {
        int x=Integer.parseInt(w[i]),z=Integer.parseInt(w[i+1]);
        if (Math.abs((long)x)>29999984 || Math.abs((long)z)>29999984)
            throw new IllegalArgumentException("outside world bounds");
        return new Point(x,z);
    }
}
