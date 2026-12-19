package dev.fourwinds.roads;

import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.server.level.ServerLevel;

/**
 * Optional Streams Reflowing river survey for the road planner.
 *
 * <p>All Streams types are accessed reflectively so Four Winds remains usable without Streams. The
 * generator-only column remains the fallback whenever Streams is absent, its engine is not ready, or a
 * river plan cannot be read. Only already ready plates are read. Missing plates are requested through
 * the asynchronous prefetch queue, never built or awaited by a road planning thread.
 */
final class StreamsCompat {
    private static final String WORLDGEN="dev.streamsreflowing.worldgen.StreamsWorldgen";
    private static final String ENGINE="dev.streamsreflowing.core.RiverEngine";
    private static final String PLATE="dev.streamsreflowing.core.plate.PlateKey";
    private static final String PLAN="dev.streamsreflowing.core.compose.ColumnPlan";
    private static final long RETRY_NANOS=30_000_000_000L;
    private static final long PREFETCH_INTERVAL_NANOS=2_000_000_000L;
    private static final boolean ENABLED=!"false".equals(System.getProperty("fourwinds.streamsCompat"));
    private static final Map<ServerLevel,Access> WORLDS=Collections.synchronizedMap(new WeakHashMap<>());

    private StreamsCompat() {}

    static int surface(ServerLevel level,int x,int z,int fallback) {
        return ENABLED?access(level).surface(level,x,z,fallback):fallback;
    }

    static int bed(ServerLevel level,int x,int z,int fallback) {
        return ENABLED?access(level).bed(level,x,z,fallback):fallback;
    }

    private static Access access(ServerLevel level) {
        synchronized (WORLDS) {
            return WORLDS.computeIfAbsent(level,ignored->new Access());
        }
    }

    private static final class Access {
        private volatile Object engine;
        private Method engineIfPresent,platesNear,planWithin,whenPlatesReadyNear;
        private Method inChannel,waterSurfaceY,bedY,distance;
        private long lastLookup;
        private boolean lookupAttempted,activeLogged,methodsReady;
        private final AtomicLong lastPrefetch=new AtomicLong();

        int surface(ServerLevel level,int x,int z,int fallback) {
            Object plan=plan(level,x,z);
            if (!channel(plan)) return fallback;
            try {
                int water=(Integer)waterSurfaceY.invoke(plan);
                if (water<=level.getMinBuildHeight() || water>=level.getMaxBuildHeight()) return fallback;
                return Column.pack(water,true);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                RoadLog.failed("Reading Streams Reflowing water surface",e);
                return fallback;
            }
        }

        int bed(ServerLevel level,int x,int z,int fallback) {
            Object plan=plan(level,x,z);
            if (!channel(plan)) return fallback;
            try {
                int water=(Integer)waterSurfaceY.invoke(plan);
                int bed=(Integer)bedY.invoke(plan);
                if (water<=level.getMinBuildHeight() || water>=level.getMaxBuildHeight() || bed>=water) return fallback;
                return Math.max(level.getMinBuildHeight(),bed);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                RoadLog.failed("Reading Streams Reflowing river bed",e);
                return fallback;
            }
        }

        private boolean channel(Object plan) {
            if (plan==null) return false;
            try {
                return (Boolean)inChannel.invoke(plan);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                RoadLog.failed("Reading Streams Reflowing channel plan",e);
                return false;
            }
        }

        private Object plan(ServerLevel level,int x,int z) {
            Object current=engine;
            if (current==null) current=engine(level);
            if (current==null) return null;
            try {
                prefetch(current,x,z);
                Object plates=platesNear.invoke(current,(double)x+0.5,(double)z+0.5,0.0);
                int count=Array.getLength(plates);
                Object best=null;
                double bestDistance=Double.MAX_VALUE;
                for (int i=0;i<count;i++) {
                    Object plate=Array.get(plates,i);
                    Object candidate=planWithin.invoke(current,plate,x,z);
                    if (!channel(candidate)) continue;
                    double candidateDistance=((Number)distance.invoke(candidate)).doubleValue();
                    if (best==null || candidateDistance<bestDistance) {
                        best=candidate;
                        bestDistance=candidateDistance;
                    }
                }
                return best;
            } catch (InvocationTargetException e) {
                RoadLog.failed("Reading Streams Reflowing river plan",e.getCause()==null?e:e.getCause());
                return null;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                RoadLog.failed("Reading Streams Reflowing river plan",e);
                return null;
            }
        }

        private void prefetch(Object current,int x,int z) {
            if (whenPlatesReadyNear==null) return;
            long now=System.nanoTime();
            long previous=lastPrefetch.get();
            if (now-previous<PREFETCH_INTERVAL_NANOS) return;
            if (!lastPrefetch.compareAndSet(previous,now)) return;
            try {
                whenPlatesReadyNear.invoke(current,(double)x+0.5,(double)z+0.5,0.0);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // Prefetch is optional. The next survey can request it again.
            }
        }

        private synchronized Object engine(ServerLevel level) {
            if (engine!=null) return engine;
            long now=System.nanoTime();
            if (lookupAttempted && now-lastLookup<RETRY_NANOS) return null;
            lookupAttempted=true;
            lastLookup=now;
            try {
                if (!methodsReady) {
                    Class<?> worldgen=load(WORLDGEN);
                    Method engineMethod=worldgen.getMethod("engineIfPresent",ServerLevel.class);
                    Class<?> engineClass=load(ENGINE);
                    Method platesMethod=engineClass.getMethod("platesNear",double.class,double.class,double.class);
                    Method withinMethod=engineClass.getMethod("planWithin",load(PLATE),int.class,int.class);
                    Method readyMethod=null;
                    try {
                        readyMethod=engineClass.getMethod("whenPlatesReadyNear",double.class,double.class,double.class);
                    } catch (NoSuchMethodException ignored) {
                        // Prefetch is optional on older Streams builds.
                    }
                    Class<?> planClass=load(PLAN);
                    Method channelMethod=planClass.getMethod("inChannel");
                    Method waterMethod=planClass.getMethod("waterSurfaceY");
                    Method bedMethod=planClass.getMethod("bedY");
                    Method distanceMethod=planClass.getMethod("distance");
                    engineIfPresent=engineMethod;
                    platesNear=platesMethod;
                    planWithin=withinMethod;
                    whenPlatesReadyNear=readyMethod;
                    inChannel=channelMethod;
                    waterSurfaceY=waterMethod;
                    bedY=bedMethod;
                    distance=distanceMethod;
                    methodsReady=true;
                }
                Object found=engineIfPresent.invoke(null,level);
                if (found!=null) {
                    engine=found;
                    if (!activeLogged) {
                        activeLogged=true;
                        System.out.println("[Four Winds Roadworks] Streams Reflowing river survey enabled");
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                // Streams is optional. Retry later without keeping partial method lookups.
            }
            return engine;
        }

        private static Class<?> load(String name) throws ClassNotFoundException {
            try {
                return Class.forName(name);
            } catch (ClassNotFoundException notFound) {
                ClassLoader loader=Thread.currentThread().getContextClassLoader();
                if (loader==null) throw notFound;
                return Class.forName(name,true,loader);
            }
        }
    }
}
