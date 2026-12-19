package dev.fourwinds.roads;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;

/**
 * Optional Streams Reflowing river survey for the road planner.
 *
 * <p>All Streams types are accessed reflectively so Four Winds remains usable without Streams. The
 * generator-only column remains the fallback whenever Streams is absent, its engine is not ready, or a
 * river plan cannot be read. Streams' lean plan supplies the water surface and the planned river bed;
 * it does not generate or modify terrain by itself.
 */
final class StreamsCompat {
    private static final String WORLDGEN="dev.streamsreflowing.worldgen.StreamsWorldgen";
    private static final String ENGINE="dev.streamsreflowing.core.RiverEngine";
    private static final String PLAN="dev.streamsreflowing.core.compose.ColumnPlan";
    private static final long RETRY_NANOS=5_000_000_000L;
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
        private Method engineIfPresent,planLean,inChannel,waterSurfaceY,bedY;
        private long lastLookup;
        private boolean lookupAttempted,activeLogged;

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
                return planLean.invoke(current,x,z);
            } catch (InvocationTargetException e) {
                RoadLog.failed("Reading Streams Reflowing river plan",e.getCause()==null?e:e.getCause());
                return null;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                RoadLog.failed("Reading Streams Reflowing river plan",e);
                return null;
            }
        }

        private synchronized Object engine(ServerLevel level) {
            if (engine!=null) return engine;
            long now=System.nanoTime();
            if (lookupAttempted && now-lastLookup<RETRY_NANOS) return null;
            lookupAttempted=true;
            lastLookup=now;
            try {
                if (engineIfPresent==null) {
                    Class<?> worldgen=load(WORLDGEN);
                    engineIfPresent=worldgen.getMethod("engineIfPresent",ServerLevel.class);
                    Class<?> engineClass=load(ENGINE);
                    planLean=engineClass.getMethod("planLean",int.class,int.class);
                    Class<?> planClass=load(PLAN);
                    inChannel=planClass.getMethod("inChannel");
                    waterSurfaceY=planClass.getMethod("waterSurfaceY");
                    bedY=planClass.getMethod("bedY");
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
                // Streams is optional. A later survey will retry after the retry delay.
            }
            return engine;
        }

        private static Class<?> load(String name) throws ClassNotFoundException {
            try {
                return Class.forName(name);
            } catch (ClassNotFoundException notFound) {
                ClassLoader loader=Thread.currentThread().getContextClassLoader();
                return loader==null?Class.forName(name):Class.forName(name,true,loader);
            }
        }
    }
}
