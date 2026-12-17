package dev.fourwinds.roads;

import com.mojang.brigadier.CommandDispatcher;
import dev.fourwinds.roads.Places.Hub;
import dev.fourwinds.roads.Places.Kind;
import dev.fourwinds.roads.RoadLayout.Point;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * {@code /fourwinds locate road|crossroads|village}: the nearest planned road, crossroads or village on the network,
 * answered as the game's own {@code /locate} is, with coordinates that put a teleport in the chat box when clicked.
 * It reads the plan, not the world, so it also finds roads in land nobody has explored, and loads no chunk.
 *
 * <p>Planning the roads round a spot nobody has been near takes a few seconds, so the search runs on a thread of its
 * own and the answer comes back on the server thread. Operators only, as {@code /locate}, unless the settings file
 * opens it to everyone.
 */
final class RoadLocate {
    private static final String KEY="commands.fourwindsroadworks.locate.";
    /** How far the search looks: a road or crossroads further away than this is not reported. */
    private static final int ROAD_REACH=3*RoadNetwork.TILE, PLACE_REACH=4096;
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(task -> {
        var thread=new Thread(task,"Four Winds locate");
        thread.setDaemon(true);
        return thread;
    });

    private RoadLocate() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("fourwinds").then(Commands.literal("locate")
                .requires(source -> RoadConfig.LOCATE_FOR_EVERYONE.get() || ToolApi.operator(source))
                .then(Commands.literal("road").executes(context -> locate(context.getSource(),"road")))
                .then(Commands.literal("crossroads").executes(context -> locate(context.getSource(),"crossroads")))
                .then(Commands.literal("village").executes(context -> locate(context.getSource(),"village")))));
    }

    private static int locate(CommandSourceStack source,String what) {
        ServerLevel level=source.getLevel();
        if (level.dimension()!=Level.OVERWORLD || !RoadConfig.ROADS.get()) {
            ToolApi.fail(source,RoadGame.translated(KEY+"none"));
            return 0;
        }
        var position=source.getPosition();
        Point from=new Point((int)Math.floor(position.x),(int)Math.floor(position.z));
        var server=source.getServer();
        WORKER.execute(() -> {
            Point found;
            try {
                var network=RoadNetwork.of(level);
                found=switch (what) {
                    case "road" -> nearestRoad(network,from);
                    case "crossroads" -> nearestPlace(network,from,Kind.WAYPOINT);
                    default -> nearestPlace(network,from,Kind.VILLAGE);
                };
            } catch (RuntimeException e) {
                found=null;
            }
            Point answer=found;
            server.execute(() -> reply(source,what,from,answer));
        });
        return 1;
    }

    /** For QA runs, where the answer goes to a console that has already returned: also print it to the server log. */
    private static final boolean LOG=Boolean.getBoolean("fourwinds.logLocate");

    private static void reply(CommandSourceStack source,String what,Point from,Point found) {
        if (LOG) System.out.println("Four Winds locate "+what+" from "+from.x()+" "+from.z()+": "
                +(found==null?"none":found.x()+" "+found.z()));
        if (found==null) {
            ToolApi.fail(source,RoadGame.translated(KEY+"not_found",RoadGame.translated(KEY+what)));
            return;
        }
        int distance=(int)Math.round(Math.sqrt(Places.distance2(from,found)));
        Component where=ToolApi.click(RoadGame.translated("chat.coordinates",found.x(),"~",found.z()),
                "/tp @s "+found.x()+" ~ "+found.z(),false,RoadGame.translated("chat.coordinates.tooltip"));
        ToolApi.reply(source,RoadGame.translated(KEY+"found",RoadGame.translated(KEY+what),where,distance),false);
    }

    // The point on a planned road nearest to p, searching the tiles round p ring by ring.
    private static Point nearestRoad(RoadNetwork network,Point p) {
        int tileX=Math.floorDiv(p.x(),RoadNetwork.TILE),tileZ=Math.floorDiv(p.z(),RoadNetwork.TILE);
        Point best=null;
        long bestDistance=Long.MAX_VALUE;
        int rings=ROAD_REACH/RoadNetwork.TILE;
        for (int ring=0;ring<=rings;ring++) {
            for (int dx=-ring;dx<=ring;dx++) for (int dz=-ring;dz<=ring;dz++) {
                if (Math.max(Math.abs(dx),Math.abs(dz))!=ring) continue;
                for (Route route:network.routesFor(tileX+dx,tileZ+dz)) {
                    for (int t=route.start();t<=route.end();t++) {
                        int c=route.center(t);
                        Point q=route.eastWest()?new Point(t,c):new Point(c,t);
                        long d=Places.distance2(p,q);
                        if (d<bestDistance) { bestDistance=d; best=q; }
                    }
                }
            }
            // A road in a later ring lies at least (ring)*TILE away; stop when the best is nearer than that.
            if (best!=null && bestDistance<=(long)ring*RoadNetwork.TILE*ring*RoadNetwork.TILE) break;
        }
        return best!=null && bestDistance<=(long)ROAD_REACH*ROAD_REACH?best:null;
    }

    private static Point nearestPlace(RoadNetwork network,Point p,Kind kind) {
        for (int radius=512;radius<=PLACE_REACH;radius*=2) {
            Hub best=null;
            long bestDistance=Long.MAX_VALUE;
            for (Hub hub:network.places.hubs(p,radius)) {
                if (hub.kind()!=kind) continue;
                long d=Places.distance2(p,hub.center());
                if (d<bestDistance) { bestDistance=d; best=hub; }
            }
            if (best!=null) return best.center();
        }
        return null;
    }
}
