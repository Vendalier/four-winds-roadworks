package dev.fourwinds.roads;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * The land a world has explored, and every value its settings "for new places" ({@link RoadConfig.Kind#PLACES}) have
 * had. No game class is used here, so {@code SettingsCheck} runs it without Minecraft.
 *
 * <p>The land is cut into squares of {@link #CELL} blocks. A square counts as explored the first time the road feature
 * decorates a chunk in it, whether or not a road is built there, and it remembers the count of changes made so far
 * (its epoch). Each setting keeps its values, each with the epoch it took effect at; the first is epoch 0.
 *
 * <p>Anything on the land (an inn, a light, a row of trees) covers a box and asks for the value inside that box. It
 * gets the newest value whose epoch is not after the epoch of the earliest explored square in the box. So anything
 * that may already stand in part keeps the value it was built with, and only land not yet explored gets a new value:
 * a change never leaves half an inn.
 *
 * <p>Threads: the road feature runs on many worker threads while a command changes a value on the server thread. A
 * square is marked under the read lock and a change is made under the write lock, so a square marked before a change
 * keeps the older epoch, and every square marked after it gets the new one. Reading a value takes no lock: it reads
 * the values first and the squares after, so any square marked before a value it sees is seen too.
 */
final class SettingsLedger {
    /** The side of a square of land, in blocks: one tile of the road plan. */
    static final int CELL=256;
    private static final int SHIFT=8;
    // No box spans more squares than this each way. A bigger one is a mistake, and gets the oldest value.
    private static final int MAX_CELLS=16;

    record Change(int epoch,String value) {}

    /** Where the ledger writes what it learns. Called on the thread that marks the square or makes the change. */
    interface Store {
        void explored(int cellX,int cellZ,int epoch);
        void changed(int epoch,String key,String value);
    }

    private final ConcurrentHashMap<Long,Integer> explored=new ConcurrentHashMap<>();
    // Each list is replaced, never changed in place, so a reader holding one sees a consistent history.
    private final ConcurrentHashMap<String,List<Change>> history=new ConcurrentHashMap<>();
    private final ReentrantReadWriteLock lock=new ReentrantReadWriteLock();
    private final Store store;
    private volatile int epoch;

    SettingsLedger(Store store) { this.store=store; }

    private static long key(int cellX,int cellZ) { return (long)cellX<<32 | cellZ&0xffffffffL; }

    // ---- reading back what was stored ------------------------------------------------------------------

    /** A square read from the store. */
    void loadExplored(int cellX,int cellZ,int at) {
        explored.merge(key(cellX,cellZ),at,Math::min);
        if (at>epoch) epoch=at;
    }

    /** A change read from the store. Changes may come in any order; the same epoch twice keeps the later one. */
    void loadChange(int at,String setting,String value) {
        history.compute(setting,(k,list)->{
            var out=new ArrayList<Change>(list==null?List.of():list);
            out.removeIf(c->c.epoch()==at);
            int i=0;
            while (i<out.size() && out.get(i).epoch()<at) i++;
            out.add(i,new Change(at,value));
            return List.copyOf(out);
        });
        if (at>epoch) epoch=at;
    }

    // ---- the land ----------------------------------------------------------------------------------------

    /** Marks the square holding this block as explored. True the first time, when the store has been told. */
    boolean explore(int blockX,int blockZ) {
        int cx=blockX>>SHIFT,cz=blockZ>>SHIFT;
        long k=key(cx,cz);
        if (explored.containsKey(k)) return false;
        int at;
        lock.readLock().lock();
        try {
            at=epoch;
            if (explored.putIfAbsent(k,at)!=null) return false;
        } finally {
            lock.readLock().unlock();
        }
        store.explored(cx,cz,at);
        return true;
    }

    boolean anyExplored() { return !explored.isEmpty(); }

    int exploredCount() { return explored.size(); }

    /** True when the square holding this block has been explored. */
    boolean explored(int blockX,int blockZ) { return explored.containsKey(key(blockX>>SHIFT,blockZ>>SHIFT)); }

    // ---- the values ------------------------------------------------------------------------------------

    /** Starts the history of a setting that has none, at epoch 0. False when it has one already. */
    boolean begin(String setting,String value) {
        lock.writeLock().lock();
        try {
            if (history.containsKey(setting)) return false;
            history.put(setting,List.of(new Change(0,value)));
            store.changed(0,setting,value);
            return true;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Gives a setting a new value for the land not yet explored and returns its epoch, or -1 when the value is the one
     * it has already.
     */
    int change(String setting,String value) {
        lock.writeLock().lock();
        try {
            var list=history.get(setting);
            if (list!=null && !list.isEmpty() && list.get(list.size()-1).value().equals(value)) return -1;
            int at=++epoch;
            var out=new ArrayList<Change>(list==null?List.of():list);
            out.add(new Change(at,value));
            history.put(setting,List.copyOf(out));
            store.changed(at,setting,value);
            return at;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** The newest value of a setting, or null when it has no history. */
    String latest(String setting) {
        var list=history.get(setting);
        return list==null || list.isEmpty()?null:list.get(list.size()-1).value();
    }

    /** Every value a setting has had, oldest first. */
    List<Change> history(String setting) {
        var list=history.get(setting);
        return list==null?List.of():list;
    }

    int epoch() { return epoch; }

    /** The value of a setting for something that covers this box of blocks, or null when it has no history. */
    String valueAt(String setting,int minX,int minZ,int maxX,int maxZ) {
        var list=history.get(setting);
        if (list==null || list.isEmpty()) return null;
        if (list.size()==1) return list.get(0).value();
        int x0=minX>>SHIFT,z0=minZ>>SHIFT,x1=maxX>>SHIFT,z1=maxZ>>SHIFT;
        int oldest=Integer.MAX_VALUE;
        if (x1-x0>MAX_CELLS || z1-z0>MAX_CELLS) oldest=0;
        else for (int x=x0;x<=x1;x++) for (int z=z0;z<=z1;z++) {
            Integer at=explored.get(key(x,z));
            if (at!=null && at<oldest) oldest=at;
        }
        for (int i=list.size()-1;i>0;i--) if (list.get(i).epoch()<=oldest) return list.get(i).value();
        return list.get(0).value();
    }

    /** The settings that have a history. */
    Map<String,List<Change>> histories() { return Map.copyOf(history); }

    /**
     * Moves the values of renamed keys to their new names, old name first in {@code renamed}, and returns the new names
     * that were filled. A file that has both keeps the new one. A chain of renames (a to b, then b to c) is followed to
     * its end.
     */
    static java.util.Set<String> rename(Map<String,String> read,Map<String,String> renamed) {
        var filled=new java.util.HashSet<String>();
        for (int pass=0;pass<renamed.size();pass++) {
            boolean more=false;
            for (var e:renamed.entrySet())
                if (read.containsKey(e.getKey()) && !read.containsKey(e.getValue())) {
                    read.put(e.getValue(),read.get(e.getKey()));
                    filled.add(e.getValue());
                    more=true;
                }
            if (!more) break;
        }
        return filled;
    }
}
