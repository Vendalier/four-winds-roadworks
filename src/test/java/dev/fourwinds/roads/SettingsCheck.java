package dev.fourwinds.roads;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Checks the record of explored land and of the values of the settings "for new places" ({@link SettingsLedger}):
 * a change never reaches anything that may already stand in part, and what the ledger stores reads back the same.
 */
final class SettingsCheck {
    private SettingsCheck() {}

    static void check() {
        checkDestinations();
        dev.fourwinds.roads.client.SettingsEditsCheck.check();
        checkValuesByLand();
        checkStoredHistory();
        checkRoadEdits();
        checkRenames();
        checkThreads();
    }

    private static void checkDestinations() {
        var ids=java.util.Set.of("minecraft:village_plains","minecraft:igloo");
        var mods=java.util.Set.of("towns");
        for (boolean whitelist:new boolean[]{false,true}) {
            var filter=new Places.Choice(whitelist,ids,mods,List.of());
            assert filter.off("minecraft:village_plains")!=whitelist;
            assert filter.off("towns:castle")!=whitelist;
            assert filter.off("other:castle")==whitelist;
            assert filter.off("townships:castle")==whitelist;
            assert filter.off("minecraft:ruined_portal")==whitelist;
            assert filter.off(null)==whitelist;
            assert new Places.Choice(whitelist,java.util.Set.of(),java.util.Set.of(),List.of())
                    .off("minecraft:village_plains")==whitelist;
        }
    }

    private static void checkRoadEdits() {
        var path=PlanEdits.parse("path 1 2 to 90 110 via 30 35 via 45 78");
        assert path.samePath(PlanEdits.parse("path road 90 110 to road 1 2 via 45 78 via 30 35"));
        assert !path.samePath(PlanEdits.parse("path 90 110 to 1 2 via 30 35 via 45 78"));
        assert !path.samePath(PlanEdits.parse("path 1 2 to 90 110"));
        float[] bend={0,0, 0,0, 6,8, 10,8};
        assert PreviewRoads.distanceSquared(bend,3,4)==0;
        assert PreviewRoads.distanceSquared(bend,8,10)==4;
        assert PreviewRoads.distanceSquared(bend,13,12)==25;
        for (String s:List.of("path road 1 -3 to 42 80", "path 1 2 to road 500 -4 as lane",
                "path 0 0 to 512 64 via 96 16 via 180 -64 as trunk replaces link 0 0 512 64",
                "path 14 20 to 500 0 via 46 96 as track replaces onward 14 20")) {
            var edit=PlanEdits.parse(s);
            assert edit!=null && edit.text().equals(s):s;
            assert edit.equals(PlanEdits.parse(edit.text()));
        }
        for (String s:List.of("path 1 2 to 32 4 via", "path 1 2 to 32 4 via 125",
                "path 1 2 to 32 4 replaces link 1 2", "path 1 2 to 32 4 via 3 4 as road"))
            assert PlanEdits.parse(s)==null:s;
    }

    // A store that keeps the lines it is given, as WorldSettings writes them to explored.txt and changes.txt.
    private static final class Lines implements SettingsLedger.Store {
        final List<int[]> explored=new ArrayList<>();
        final List<String> changes=new ArrayList<>();
        @Override public synchronized void explored(int x,int z,int epoch) { explored.add(new int[]{x,z,epoch}); }
        @Override public synchronized void changed(int epoch,String key,String value) { changes.add(epoch+" "+key+"="+value); }
    }

    private static void checkValuesByLand() {
        var lines=new Lines();
        var ledger=new SettingsLedger(lines);
        int cell=SettingsLedger.CELL;
        assert ledger.begin("inns","true");
        assert !ledger.begin("inns","false");
        assert ledger.valueAt("inns",0,0,10,10).equals("true");
        assert ledger.valueAt("other",0,0,10,10)==null;
        // An inn whose land is explored keeps true; one on new land takes false.
        assert ledger.explore(5,5);
        assert !ledger.explore(6,7);
        assert ledger.change("inns","false")==1;
        assert ledger.change("inns","false")==-1;
        assert ledger.valueAt("inns",0,0,10,10).equals("true");
        assert ledger.valueAt("inns",cell*3,cell*3,cell*3+20,cell*3+20).equals("false");
        // A site reaching back into the explored square keeps the old value too: no half inn.
        assert ledger.valueAt("inns",cell-20,0,cell+40,40).equals("true");
        // Land explored after the change takes the new value; a third change applies beyond both.
        assert ledger.explore(cell*3+1,cell*3+1);
        assert ledger.change("inns","true")==2;
        assert ledger.valueAt("inns",cell*3,cell*3,cell*3+20,cell*3+20).equals("false");
        assert ledger.valueAt("inns",cell*6,cell*6,cell*6+20,cell*6+20).equals("true");
        assert ledger.valueAt("inns",cell*3,cell*3,cell*6+20,cell*6+20).equals("false");
        assert ledger.valueAt("inns",0,0,cell*6+20,cell*6+20).equals("true");
        // Negative coordinates fall in their own squares.
        assert ledger.explore(-1,-1);
        assert ledger.valueAt("inns",-30,-30,-2,-2).equals("true");
        assert ledger.latest("inns").equals("true") && ledger.epoch()==2 && ledger.exploredCount()==3;
        assert lines.changes.equals(List.of("0 inns=true","1 inns=false","2 inns=true"));
        assert lines.explored.size()==3 && lines.explored.get(1)[2]==1 && lines.explored.get(2)[2]==2;
        // A box far too big for one site gets the oldest value rather than a guess.
        assert ledger.valueAt("inns",cell*6,cell*6,cell*40,cell*40).equals("true");
    }

    private static void checkStoredHistory() {
        var lines=new Lines();
        var ledger=new SettingsLedger(lines);
        int cell=SettingsLedger.CELL;
        ledger.begin("lights","1.0");
        ledger.explore(0,0);
        ledger.change("lights","0.5");
        ledger.explore(cell*2,0);
        ledger.change("lights","2.0");
        // Read back from the lines, in another order, it answers the same for every box.
        var read=new SettingsLedger(new Lines());
        for (int i=lines.explored.size()-1;i>=0;i--) { var e=lines.explored.get(i); read.loadExplored(e[0],e[1],e[2]); }
        for (int i=lines.changes.size()-1;i>=0;i--) {
            String line=lines.changes.get(i);
            int space=line.indexOf(' '),equals=line.indexOf('=');
            read.loadChange(Integer.parseInt(line.substring(0,space)),line.substring(space+1,equals),line.substring(equals+1));
        }
        for (int x=-2;x<5;x++) for (int z=-1;z<2;z++) {
            int bx=x*cell+3,bz=z*cell+3;
            assert ledger.valueAt("lights",bx,bz,bx+40,bz+40).equals(read.valueAt("lights",bx,bz,bx+40,bz+40));
        }
        assert read.epoch()==2 && read.latest("lights").equals("2.0") && read.history("lights").size()==3;
        // Loading the same square twice keeps the earlier epoch.
        read.loadExplored(9,9,5);
        read.loadExplored(9,9,1);
        assert read.valueAt("lights",9*cell,9*cell,9*cell+1,9*cell+1).equals("0.5");
    }

    private static void checkRenames() {
        var read=new HashMap<>(Map.of("a","1","keep","2","new2","x"));
        var filled=SettingsLedger.rename(read,Map.of("a","b","b","c","keep","new2"));
        assert read.get("b").equals("1") && read.get("c").equals("1") && read.get("new2").equals("x");
        assert filled.contains("b") && filled.contains("c") && !filled.contains("new2");
    }

    // Workers mark squares and read values while changes are made: every site whose squares were all marked before a
    // change must keep the value from before it, whichever thread reads it.
    private static void checkThreads() {
        int cell=SettingsLedger.CELL;
        for (int round=0;round<20;round++) {
            var ledger=new SettingsLedger(new Lines());
            ledger.begin("wells","true");
            var start=new CountDownLatch(1);
            var wrong=new AtomicBoolean();
            var workers=new ArrayList<Thread>();
            for (int w=0;w<4;w++) {
                int id=w;
                var t=new Thread(()->{
                    try { start.await(); } catch (InterruptedException e) { return; }
                    for (int i=0;i<400;i++) {
                        int x=(id*1000+i)*cell;
                        // Each site spans two squares: both are marked, then the site asks for its value twice.
                        ledger.explore(x,0);
                        ledger.explore(x+cell,0);
                        String first=ledger.valueAt("wells",x,0,x+cell+10,10);
                        String again=ledger.valueAt("wells",x,0,x+cell+10,10);
                        if (!first.equals(again)) wrong.set(true);
                    }
                });
                t.start();
                workers.add(t);
            }
            start.countDown();
            for (int c=0;c<50;c++) ledger.change("wells",c%2==0?"false":"true");
            for (var t:workers) try { t.join(); } catch (InterruptedException e) { throw new AssertionError(e); }
            assert !wrong.get();
        }
    }
}
