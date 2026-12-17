package dev.fourwinds.roads;

import dev.fourwinds.roads.RoadLayout.Point;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** A village's path blocks as runs along X. No structure pieces or world references survive the survey. */
final class VillageStreets {
    record Row(int x1,int x2,int z) {}
    private final int west,north,east,south;
    final List<Row> rows;

    VillageStreets(ArrayList<Point> blocks) {
        var occupied=new HashSet<>(blocks);
        blocks.sort(Comparator.comparingInt(Point::z).thenComparingInt(Point::x));
        int left=Integer.MAX_VALUE,right=Integer.MIN_VALUE;
        var runs=new ArrayList<Row>();
        for (int i=0;i<blocks.size();) {
            Point p=blocks.get(i++);
            int end=p.x();
            while (i<blocks.size() && blocks.get(i).z()==p.z()) {
                int next=blocks.get(i).x();
                // Hide an isolated dirt fleck surrounded on all four sides. Keep gaps between separate paths.
                if (next>end+1 && !(next==end+2 && occupied.contains(new Point(end+1,p.z()-1))
                        && occupied.contains(new Point(end+1,p.z()+1)))) break;
                end=next;
                i++;
            }
            runs.add(new Row(p.x(),end,p.z()));
            left=Math.min(left,p.x());
            right=Math.max(right,end);
        }
        rows=List.copyOf(runs);
        west=left;
        east=right;
        north=rows.isEmpty()?0:rows.get(0).z();
        south=rows.isEmpty()?0:rows.get(rows.size()-1).z();
    }

    boolean intersects(int x1,int z1,int x2,int z2) {
        return west<=x2 && east>=x1 && north<=z2 && south>=z1;
    }

    boolean contains(int x,int z) {
        if (!intersects(x,z,x,z)) return false;
        for (Row row:rows) {
            if (row.z()>z) break;
            if (row.z()==z && x>=row.x1() && x<=row.x2()) return true;
        }
        return false;
    }
}
