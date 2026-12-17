package dev.fourwinds.roads;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The drawings of the roadside sites: what stands where, in the site's own frame. {@code u} runs along the road (or
 * along the site's long side), {@code v} away from the road, {@code h} up from the site's level ({@code h=0} is the
 * floor course, which replaces the ground). Each part names what it is, not which block: the builder picks the wood,
 * the stone and the colours. Plain Java, so the checks can read every drawing without the game.
 */
final class SiteDrawing {
    private SiteDrawing() {}

    /** A direction in the site's frame. */
    enum Facing { NONE, U_POS, U_NEG, V_POS, V_NEG }

    enum Piece {
        // ---- stone ----
        /** Rough stone course or block: cobble, sandstone. */
        STONE,
        /** Squared stone: stone bricks, cut sandstone. */
        DRESSED,
        /** A stone wall block: the rim of a well, the posts of a shrine, the cap of a cairn. */
        STONE_WALL,
        STONE_SLAB,
        /** Stone stairs, facing their tall side. */
        STONE_STAIRS,
        /** Squared stone stairs, facing their tall side: the little roof of a shrine. */
        DRESSED_STAIRS,
        DRESSED_SLAB,
        /** The masonry stack of a chimney. */
        CHIMNEY,
        // ---- timber ----
        /** Floor boards, laid on the floor course. */
        FLOOR,
        PLANKS,
        /** An upright log: a corner post. */
        POST,
        /** A log lying along u (facing U_POS) or along v (facing V_POS). */
        BEAM,
        FENCE,
        /** Roof stairs, facing their tall side, toward the ridge. */
        ROOF,
        /** Inset courses of the inn roof, in the colour of its frame. */
        ROOF_FIELD,
        ROOF_SLAB,
        /** A bench seat: timber stairs facing their back rest. */
        SEAT,
        WINDOW,
        DOOR_LOW, DOOR_HIGH,
        // ---- furnishings ----
        BED_FOOT, BED_HEAD,
        TABLE, BARREL, LANTERN, HANGING_LANTERN, CAMPFIRE, HAY, CANDLE,
        /** Cloth of an awning. */
        CLOTH,
        // ---- ground ----
        /** Trodden earth under a lean-to. */
        STABLE_FLOOR,
        /** Gravel and stones round a campfire. */
        HEARTH,
        WATER,
        /** A wall sign, facing the way its text is read from. */
        SIGN,
        // ---- the framed buildings of the building guide (newBuildings) ----
        /** Roof stairs turned upside down, facing their tall side: the soffit under an eave. */
        ROOF_UNDER,
        /** A full block of the roof's wood: a ridge under its cap. */
        ROOF_PLANKS,
        /** Frame stairs turned upside down, facing the wall they stand against: a sill, a bracket or a knee brace. */
        SILL,
        /** An open trapdoor of the frame's wood lying flat on the wall beside a window, facing away from it. */
        SHUTTER,
        /** A chain hanging from what is above it, with a lantern under it. */
        CHAIN,
        /** A pot of flowers on a sill. */
        POT,
        /** The second colour of an awning's stripes. */
        CLOTH_STRIPE,
        // ---- yard: placed on the natural ground of its own column, h=1 standing on it ----
        PATH, YARD_FENCE, FLOWER, DOORSTEP,
        /**
         * The path's last steps across the verge to the road, laid only where grass grows: where the road's own
         * surface begins they are not needed. Not part of the site's footprint.
         */
        LEAD
    }

    record Part(int u,int v,int h,Piece piece,Facing facing) {
        Part(int u,int v,int h,Piece piece) { this(u,v,h,piece,Facing.NONE); }
        /** True for a part placed on the natural ground of its own column rather than at the site's level. */
        boolean yard() { return piece==Piece.PATH || piece==Piece.YARD_FENCE || piece==Piece.FLOWER || piece==Piece.DOORSTEP || piece==Piece.LEAD; }
        /**
         * True for a part that lies flat on the ground: a path, its lead to the road or a flower. Only these may lie in
         * the next chunk, so a chunk never builds a step or a rail for a building its neighbour had to skip.
         */
        boolean loose() { return piece==Piece.PATH || piece==Piece.FLOWER || piece==Piece.LEAD; }
    }

    /** Pieces that take fire or burn. An open flame may not stand next to any of them. */
    static boolean flammable(Piece piece) {
        return switch (piece) {
            case FLOOR, PLANKS, POST, BEAM, FENCE, ROOF, ROOF_FIELD, ROOF_SLAB, SEAT, DOOR_LOW, DOOR_HIGH, BED_FOOT, BED_HEAD, TABLE,
                 BARREL, HAY, CLOTH, SIGN, YARD_FENCE, ROOF_UNDER, ROOF_PLANKS, SILL, SHUTTER, CLOTH_STRIPE -> true;
            default -> false;
        };
    }

    /** Pieces that fill their whole block, so a pane, a rim or the inside of a room can rest against them. */
    static boolean full(Piece piece) {
        return switch (piece) {
            case STONE, DRESSED, CHIMNEY, FLOOR, PLANKS, POST, BEAM, TABLE, BARREL, HAY, CLOTH, STABLE_FLOOR, HEARTH, ROOF_PLANKS, CLOTH_STRIPE -> true;
            default -> false;
        };
    }

    // ---- the inn ---------------------------------------------------------------------------------------

    /** The house's front wall stands this many rows from the road side of the site. */
    static final int INN_MIN_SETBACK=2, INN_MAX_SETBACK=11;
    /** The roof line of the inn, by row away from the road, from the porch eave to the back eave. */
    private static final int[] INN_ROOF={3,4,5,6,6,5,4,3};

    /** The height of the inn's roof above row v, or -1 outside it. {@code a} is the row of the front wall. */
    static int innRoof(int a,int v) {
        int i=v-(a-1);
        return i<0 || i>=INN_ROOF.length?-1:INN_ROOF[i];
    }

    /**
     * A small timber-framed inn: a stone footing, corner posts and a beam round the top of planked walls, a door
     * facing the road under a porch, a pitched roof with a chimney that carries a campfire, a bed, a crafting table,
     * barrels and a lantern inside, and a lean-to stable with hay at its side. The front wall stands at row
     * {@code a}; the stable lies toward negative u, the gable overhang toward positive u. Hitching rail and path in
     * the yard at row 0.
     */
    static List<Part> inn(int a) {
        var out=new ArrayList<Part>();
        int back=a+5;
        // Floor course: stone under the walls and the porch, boards inside.
        for (int u=-3;u<=3;u++) for (int v=a-1;v<=back;v++) {
            boolean wall=Math.abs(u)==3 || v==a || v==back;
            boolean chimney=u==2 && v==back-1;
            out.add(new Part(u,v,0,v==a-1 || wall || chimney?Piece.STONE:Piece.FLOOR));
        }
        // Walls: corner posts, a beam round the top, planks between, windows and the door.
        for (int u=-3;u<=3;u++) for (int v=a;v<=back;v++) {
            boolean side=Math.abs(u)==3,frontBack=v==a || v==back;
            if (!side && !frontBack) continue;
            if (side && frontBack) {
                for (int h=1;h<=3;h++) out.add(new Part(u,v,h,Piece.POST));
                continue;
            }
            out.add(new Part(u,v,3,Piece.BEAM,frontBack?Facing.U_POS:Facing.V_POS));
            if (v==a && u==0) {
                out.add(new Part(u,v,1,Piece.DOOR_LOW,Facing.V_POS));
                out.add(new Part(u,v,2,Piece.DOOR_HIGH,Facing.V_POS));
                continue;
            }
            boolean window=v==a && Math.abs(u)==2 || v==back && u==0 || u==3 && v==a+2;
            out.add(new Part(u,v,1,Piece.PLANKS));
            out.add(new Part(u,v,2,window?Piece.WINDOW:Piece.PLANKS));
        }
        // Gables under the roof at both ends.
        for (int u=-3;u<=3;u+=6) for (int v=a+1;v<=back-1;v++)
            for (int h=4;h<innRoof(a,v);h++) out.add(new Part(u,v,h,Piece.PLANKS));
        // The roof, with an overhang over the porch, the back and the gable away from the stable.
        for (int u=-3;u<=4;u++) for (int v=a-1;v<=back+1;v++) {
            int h=innRoof(a,v);
            if (u==2 && v==back-1) continue;
            out.add(new Part(u,v,h,Piece.ROOF,v<=a+2?Facing.V_POS:Facing.V_NEG));
        }
        // The chimney rises through the back slope; its campfire stands clear of the roof.
        for (int h=1;h<=innRoof(a,back-1)+1;h++) out.add(new Part(2,back-1,h,Piece.CHIMNEY));
        out.add(new Part(2,back-1,innRoof(a,back-1)+2,Piece.CAMPFIRE));
        // Inside: a bed in the far corner, a crafting table by the door, barrels by the hearth, a lantern.
        out.add(new Part(-2,a+3,1,Piece.BED_FOOT,Facing.V_POS));
        out.add(new Part(-2,a+4,1,Piece.BED_HEAD,Facing.V_POS));
        out.add(new Part(-2,a+1,1,Piece.TABLE));
        out.add(new Part(0,a+4,1,Piece.BARREL));
        out.add(new Part(1,a+4,1,Piece.BARREL));
        out.add(new Part(0,a+4,2,Piece.LANTERN));
        // The porch: two posts under the eave and a lantern by the door.
        for (int u=-3;u<=3;u+=6) for (int h=1;h<=2;h++) out.add(new Part(u,a-1,h,Piece.FENCE));
        out.add(new Part(1,a-1,2,Piece.HANGING_LANTERN));
        // The lean-to stable against the gable at negative u.
        for (int u=-6;u<=-4;u++) for (int v=a;v<=a+4;v++) {
            out.add(new Part(u,v,0,Piece.STABLE_FLOOR));
            out.add(new Part(u,v,3,u==-4?Piece.ROOF:Piece.ROOF_SLAB,u==-4?Facing.U_POS:Facing.NONE));
        }
        for (int v=a;v<=a+4;v++) {
            boolean corner=v==a || v==a+4;
            out.add(new Part(-6,v,1,Piece.FENCE));
            if (corner) out.add(new Part(-6,v,2,Piece.FENCE));
        }
        out.add(new Part(-5,a+4,1,Piece.HAY));
        out.add(new Part(-4,a+4,1,Piece.HAY));
        out.add(new Part(-4,a+4,2,Piece.HAY));
        out.add(new Part(-4,a+3,1,Piece.HAY));
        // The yard: a hitching rail by the road in front of the stable, and a path to the door.
        out.add(new Part(-5,0,1,Piece.YARD_FENCE));
        out.add(new Part(-4,0,1,Piece.YARD_FENCE));
        for (int v=0;v<a-2;v++) out.add(new Part(0,v,0,Piece.PATH));
        for (int v=-3;v<0;v++) out.add(new Part(0,v,0,Piece.LEAD));
        out.add(new Part(0,a-2,0,Piece.DOORSTEP,Facing.V_POS));
        return out;
    }

    /**
     * A drawing in progress where a later part replaces an earlier one at the same block, so a wall can be drawn whole
     * and then opened for its windows and door.
     */
    private static final class Sketch {
        private final Map<Long,Part> parts=new java.util.LinkedHashMap<>();
        void put(int u,int v,int h,Piece piece) { put(u,v,h,piece,Facing.NONE); }
        void put(int u,int v,int h,Piece piece,Facing facing) { parts.put(key(u,v,h),new Part(u,v,h,piece,facing)); }
        void remove(int u,int v,int h) { parts.remove(key(u,v,h)); }
        List<Part> list() { return new ArrayList<>(parts.values()); }
    }

    /**
     * The framed inn of the building guide: a timber frame on a stone plinth, with planks one wood lighter between
     * the posts, windows with sills and shutters, a door under a porch lit by two lanterns on chains, and a roof of a
     * third, darker wood that overhangs every wall and both gables, with a soffit under its eaves and a capped ridge.
     * The gables stand a block behind the verge and the tie beam, with a small window. A lean-to stable stands
     * against the gable at negative u. {@code shape} varies the outline between copies: bit 0 a long or a short
     * stable, bit 1 a cross gable over the door or window, with the flower pot on the opposite side.
     * The house fills u -3..3 and v a..a+4; the roof reaches u -4..4 and v a-1..a+5.
     */
    static List<Part> innFramed(int a,int shape) {
        var s=new Sketch();
        int b=a+4;
        boolean longStable=(shape&1)==0,potLeft=(shape&2)!=0;
        // Floor course: stone under the walls, the porch, and a plinth a block wider than the walls; boards inside.
        for (int u=-4;u<=4;u++) for (int v=a-1;v<=b+1;v++) {
            boolean inside=Math.abs(u)<=2 && v>a && v<b;
            if (u==-4 && v>=a && v<=b) continue;
            boolean pier=Math.abs(u)==4 || Math.abs(u)==3 && (v==a || v==b);
            s.put(u,v,0,inside?Piece.FLOOR:pier?Piece.DRESSED:Piece.STONE);
        }
        // Walls: a dressed-stone sill course, posts every two or three blocks, planks between, a plate round the top.
        for (int u=-3;u<=3;u++) for (int v=a;v<=b;v++) {
            boolean side=Math.abs(u)==3,frontBack=v==a || v==b;
            if (!side && !frontBack) continue;
            boolean post=side && frontBack || frontBack && Math.abs(u)==(v==a?1:0) || side && v==a+2;
            s.put(u,v,1,Piece.DRESSED);
            for (int h=2;h<=3;h++) s.put(u,v,h,post?Piece.POST:Piece.PLANKS);
            s.put(u,v,4,post && side && frontBack?Piece.POST:Piece.BEAM,frontBack?Facing.U_POS:Facing.V_POS);
        }
        // The front plate's ends run a block past the gable that has no stable against it.
        s.put(4,a,4,Piece.BEAM,Facing.U_POS);
        s.put(4,b,4,Piece.BEAM,Facing.U_POS);
        // The door and tall windows with a recessed lintel over the threshold.
        s.put(0,a,1,Piece.DOOR_LOW,Facing.V_POS);
        s.put(0,a,2,Piece.DOOR_HIGH,Facing.V_POS);
        for (int h=2;h<=3;h++) {
            s.put(-2,a,h,Piece.WINDOW); s.put(2,a,h,Piece.WINDOW);
            s.put(-2,b,h,Piece.WINDOW);
            s.put(3,a+3,h,Piece.WINDOW);
        }
        s.put(0,a-1,3,Piece.ROOF_UNDER,Facing.V_POS);
        // Sills under the windows, outside.
        s.put(-2,a-1,1,Piece.SILL,Facing.V_POS);
        s.put(2,a-1,1,Piece.SILL,Facing.V_POS);
        s.put(-2,b+1,1,Piece.SILL,Facing.V_NEG);
        s.put(4,a+3,1,Piece.SILL,Facing.U_NEG);
        s.put(potLeft?-2:2,a-1,2,Piece.POT);
        // Shutters on the outer side of the front windows, both sides of the gable window, one on the back window.
        for (int h=2;h<=3;h++) {
            s.put(-3,a-1,h,Piece.SHUTTER,Facing.V_NEG);
            s.put(3,a-1,h,Piece.SHUTTER,Facing.V_NEG);
            s.put(4,a+2,h,Piece.SHUTTER,Facing.U_POS);
            if (potLeft) s.put(4,a+4,h,Piece.SHUTTER,Facing.U_POS);
            s.put(-1,b+1,h,Piece.SHUTTER,Facing.V_POS);
        }
        // The roof: a kick at both eaves, stairs to a ridge of the roof's wood under a slab cap, a block past every
        // wall and gable, and a soffit under both eaves.
        for (int u=-4;u<=4;u++) {
            Piece slope=Math.abs(u)==4?Piece.ROOF:Piece.ROOF_FIELD;
            s.put(u,a-1,5,Piece.ROOF_SLAB);
            s.put(u,a,5,slope,Facing.V_POS);
            s.put(u,a+1,6,slope,Facing.V_POS);
            s.put(u,a+2,7,Piece.ROOF_PLANKS);
            s.put(u,a+2,8,Piece.ROOF_SLAB);
            s.put(u,a+3,6,slope,Facing.V_NEG);
            s.put(u,b,5,slope,Facing.V_NEG);
            s.put(u,b+1,5,Piece.ROOF_SLAB);
            if (u!=0) s.put(u,a-1,4,Piece.ROOF_UNDER,Facing.V_POS);
            s.put(u,b+1,4,Piece.ROOF_UNDER,Facing.V_NEG);
        }
        s.put(0,a-1,4,Piece.ROOF_PLANKS);
        // Gables: the tie beam is the plate; the planks stand a block behind it, with a small window in the middle.
        for (int u=-2;u<=2;u+=4) {
            for (int v=a+1;v<=a+3;v++) s.put(u,v,5,Piece.PLANKS);
            s.put(u,a+2,6,Piece.PLANKS);
            s.put(u,a+2,5,Piece.WINDOW);
        }
        // A cross gable runs into the main slope. On the long stable it sits over the door, on the short one
        // over the window away from the stable. Keep the lintel and the room's enclosing roof below it.
        int centre=longStable?0:2;
        if (potLeft) {
            for (int v=a-1;v<=a+1;v++) {
                int bottom=v==a+1?6:5;
                for (int u=centre-1;u<=centre+1;u++) {
                    s.put(u,v,bottom,Piece.ROOF_PLANKS);
                    if (v!=a+1) s.put(u,v,6,u==centre && v==a?Piece.WINDOW:Piece.PLANKS);
                    if (u==centre) {
                        s.put(u,v,7,Piece.BEAM,Facing.V_POS);
                        s.put(u,v,8,Piece.ROOF_SLAB);
                    } else s.put(u,v,7,Piece.ROOF,u<centre?Facing.U_POS:Facing.U_NEG);
                }
            }
            s.put(centre,a-1,6,Piece.WINDOW);
            for (int u=centre-1;u<=centre+1;u+=2) s.put(u,a-1,6,Piece.POST);
        } else {
            // A low lintel projects over the porch. Its flanking knees shade the door.
            s.put(0,a-1,5,Piece.BEAM,Facing.U_POS);
            for (int u=-1;u<=1;u+=2) s.put(u,a-1,5,Piece.ROOF,u<0?Facing.U_POS:Facing.U_NEG);
            s.put(0,a-1,6,Piece.ROOF_SLAB);
        }
        // Break the broad rear wall with a short ledge for the woodpile.
        s.put(1,b+1,1,Piece.BEAM,Facing.U_POS);
        s.put(2,b+1,1,Piece.BEAM,Facing.U_POS);
        s.put(2,b+1,2,Piece.ROOF_SLAB);
        // Recess the fire into the flue. Its four inward-facing lips meet at
        // the ridge, with the air column above left open for smoke.
        for (int h=1;h<=7;h++) s.put(1,a+3,h,h==7?Piece.DRESSED:Piece.CHIMNEY);
        s.put(1,a+3,8,Piece.CAMPFIRE);
        s.put(1,a+2,8,Piece.DRESSED_STAIRS,Facing.V_POS);
        s.put(1,a+4,8,Piece.DRESSED_STAIRS,Facing.V_NEG);
        s.put(0,a+3,8,Piece.DRESSED_STAIRS,Facing.U_POS);
        s.put(2,a+3,8,Piece.DRESSED_STAIRS,Facing.U_NEG);
        // Inside: a bed in the far corner, a crafting table by the door, barrels by the hearth, a lantern.
        s.put(-2,a+2,1,Piece.BED_FOOT,Facing.V_POS);
        s.put(-2,a+3,1,Piece.BED_HEAD,Facing.V_POS);
        s.put(-2,a+1,1,Piece.TABLE);
        s.put(2,a+3,1,Piece.BARREL);
        s.put(2,a+2,1,Piece.BARREL);
        s.put(2,a+3,2,Piece.LANTERN);
        // The porch: posts under the corners of the eave and a lantern on a chain each side of the door.
        for (int u=-4;u<=4;u+=8) for (int h=1;h<=3;h++) s.put(u,a-1,h,Piece.POST);
        for (int u=-1;u<=1;u+=2) {
            s.put(u,a-1,3,Piece.CHAIN);
            s.put(u,a-1,2,Piece.HANGING_LANTERN);
        }
        // The lean-to stable against the gable at negative u, its roof a step under the main verge.
        int from=longStable?a:a+2;
        for (int v=from;v<=b;v++) {
            for (int u=-6;u<=-4;u++) s.put(u,v,0,Piece.STABLE_FLOOR);
            s.put(-4,v,4,Piece.ROOF,Facing.U_POS);
            s.put(-5,v,3,Piece.ROOF,Facing.U_POS);
            s.put(-6,v,3,Piece.ROOF_SLAB);
            boolean corner=v==from || v==b;
            s.put(-6,v,1,corner?Piece.POST:Piece.FENCE);
            if (corner) s.put(-6,v,2,Piece.POST);
            if (longStable) {
                s.put(-5,v,3,Piece.BEAM,Facing.V_POS);
                s.put(-5,v,4,Piece.ROOF_SLAB);
                s.put(-6,v,3,Piece.ROOF,Facing.U_POS);
            }
        }
        s.put(-4,from,3,Piece.SILL,Facing.U_POS);
        s.put(-5,b,1,Piece.HAY);
        s.put(-4,b,1,Piece.HAY);
        s.put(-4,b,2,Piece.HAY);
        s.put(-4,b-1,1,Piece.HAY);
        // The yard: a hitching rail by the road in front of the stable, and a path to the door.
        s.put(-5,0,1,Piece.YARD_FENCE);
        s.put(-4,0,1,Piece.YARD_FENCE);
        for (int v=0;v<a-2;v++) s.put(0,v,0,Piece.PATH);
        for (int v=-3;v<0;v++) s.put(0,v,0,Piece.LEAD);
        for (int u=-1;u<=1;u++) s.put(u,a-2,0,Piece.DOORSTEP,Facing.V_POS);
        return s.list();
    }

    // ---- wells and troughs -------------------------------------------------------------------------------

    /**
     * A well: a 3x3 stone ring round one water source, a rim of wall blocks, four posts and a roof. With
     * {@code stoneRoof} (a desert well) the posts and roof are stone; otherwise a timber roof on fence posts. With
     * {@code trough} a stone trough with two water sources stands beside it, one row apart. The ring occupies u 0..2.
     */
    static List<Part> well(boolean stoneRoof,boolean trough) {
        var out=new ArrayList<Part>();
        for (int u=0;u<=2;u++) for (int v=0;v<=2;v++) {
            boolean middle=u==1 && v==1,corner=u!=1 && v!=1;
            out.add(new Part(u,v,0,middle?Piece.WATER:Piece.STONE));
            if (!middle) out.add(new Part(u,v,1,Piece.STONE_WALL));
            if (corner) out.add(new Part(u,v,2,stoneRoof?Piece.STONE_WALL:Piece.FENCE));
            if (stoneRoof) out.add(new Part(u,v,3,Piece.STONE_SLAB));
            else out.add(new Part(u,v,3,u==1?Piece.PLANKS:Piece.ROOF,u==0?Facing.U_POS:u==2?Facing.U_NEG:Facing.NONE));
            if (!stoneRoof && u==1) out.add(new Part(u,v,4,Piece.ROOF_SLAB));
        }
        if (trough) {
            for (int u=4;u<=7;u++) for (int v=0;v<=2;v++) {
                boolean water=v==1 && (u==5 || u==6);
                out.add(new Part(u,v,0,Piece.STONE));
                out.add(new Part(u,v,1,water?Piece.WATER:Piece.DRESSED));
            }
        }
        return out;
    }

    /**
     * A full stone basin, clear above the water. A timber well has a spindle between narrow
     * uprights. The stone canopy stands on four piers. Neither suspends its light over the shaft.
     */
    static List<Part> wellFramed(boolean stoneRoof,boolean trough) {
        var s=new Sketch();
        for (int u=0;u<=2;u++) for (int v=0;v<=2;v++) {
            boolean middle=u==1 && v==1;
            s.put(u,v,0,Piece.STONE);
            s.put(u,v,1,middle?Piece.WATER:u==1 || v==1?Piece.DRESSED:Piece.STONE);
        }
        for (int u=-1;u<=3;u++) for (int v=0;v<=3;v++)
            if (u<0 || u>2 || v>2) s.put(u,v,0,Piece.HEARTH);
        if (stoneRoof) {
            for (int u=0;u<=2;u+=2) for (int v=0;v<=2;v+=2) {
                s.put(u,v,2,Piece.STONE_WALL);
                s.put(u,v,3,Piece.STONE_WALL);
            }
            for (int u=-1;u<=3;u++) for (int v=-1;v<=3;v++) {
                int d=Math.max(Math.abs(u-1),Math.abs(v-1));
                if (d==2 && u!=1 && v!=1) continue;
                s.put(u,v,4,d==2?Piece.DRESSED_SLAB:Piece.DRESSED);
            }
            s.put(1,1,5,Piece.DRESSED_SLAB);
            s.put(1,2,3,Piece.HANGING_LANTERN);
        } else {
            for (int u=0;u<=2;u+=2) for (int h=2;h<=3;h++) s.put(u,1,h,Piece.FENCE);
            s.put(1,1,3,Piece.BEAM,Facing.U_POS);
            for (int u=-1;u<=3;u++) {
                s.put(u,0,4,Piece.ROOF,Facing.V_POS);
                s.put(u,1,4,Piece.BEAM,Facing.U_POS);
                s.put(u,1,5,Piece.ROOF_SLAB);
                s.put(u,2,4,Piece.ROOF,Facing.V_NEG);
            }
            s.put(-1,1,3,Piece.HANGING_LANTERN);
        }
        if (trough) {
            for (int u=4;u<=7;u++) for (int v=0;v<=2;v++) {
                boolean water=v==1 && (u==5 || u==6);
                s.put(u,v,0,Piece.STONE);
                s.put(u,v,1,water?Piece.WATER:Piece.DRESSED);
            }
        }
        return s.list();
    }

    /** The cells of a well's water, which must have stone under them. */
    static boolean wellWater(Part part) { return part.piece()==Piece.WATER; }

    // ---- the small sites ---------------------------------------------------------------------------------

    /**
     * A wayside shrine facing the road: a squared stone base, two wall-block posts either side of a niche with a
     * candle in it, a back wall, a small pitched roof, and flowers in front. Three cells wide, u -1..1.
     */
    static List<Part> shrine(boolean flowersLeft,boolean flowersRight) {
        var out=new ArrayList<Part>();
        for (int u=-1;u<=1;u++) for (int v=1;v<=2;v++) {
            out.add(new Part(u,v,0,Piece.DRESSED));
            boolean niche=u==0 && v==1;
            for (int h=1;h<=2;h++) {
                if (niche) { if (h==1) out.add(new Part(u,v,h,Piece.DRESSED)); continue; }
                out.add(new Part(u,v,h,v==1?Piece.STONE_WALL:Piece.DRESSED));
            }
            out.add(new Part(u,v,3,u==0?Piece.DRESSED:Piece.DRESSED_STAIRS,u<0?Facing.U_POS:u>0?Facing.U_NEG:Facing.NONE));
            if (u==0) out.add(new Part(u,v,4,Piece.DRESSED_SLAB));
        }
        out.add(new Part(0,1,2,Piece.CANDLE));
        if (flowersLeft) out.add(new Part(-1,0,1,Piece.FLOWER));
        if (flowersRight) out.add(new Part(1,0,1,Piece.FLOWER));
        return out;
    }

    /**
     * The shrine of the building guide: a pillar on a stepped base, posts either side of a niche with a candle on its
     * altar, and a small stone roof that overhangs the pillar on every side under a capped ridge. Flowers grow at its
     * sides. u -2..2, v 0..3.
     */
    static List<Part> shrineFramed(boolean flowersLeft,boolean flowersRight) {
        var s=new Sketch();
        for (int u=-1;u<=1;u++) {
            s.put(u,0,0,Piece.DRESSED_STAIRS,Facing.V_POS);
            for (int v=1;v<=2;v++) s.put(u,v,0,Piece.DRESSED);
            s.put(u,2,1,Piece.DRESSED); s.put(u,2,2,Piece.DRESSED); s.put(u,2,3,Piece.DRESSED);
        }
        for (int u=-1;u<=1;u+=2) for (int h=1;h<=3;h++) s.put(u,1,h,Piece.STONE_WALL);
        s.put(0,1,1,Piece.DRESSED);
        s.put(0,1,2,Piece.CANDLE);
        // Leave the front of the altar open. A narrow gable follows the line of the niche.
        for (int v=0;v<=3;v++) {
            for (int u=-1;u<=1;u+=2) {
                s.put(u,v,4,Piece.DRESSED_STAIRS,u<0?Facing.U_POS:Facing.U_NEG);
                if (v==1 || v==2) s.put(2*u,v,4,Piece.STONE_SLAB);
            }
            s.put(0,v,4,Piece.DRESSED);
            s.put(0,v,5,Piece.DRESSED_SLAB);
        }
        s.put(0,2,3,Piece.STONE);
        s.put(0,0,0,Piece.DRESSED);
        if (flowersLeft) s.put(-2,1,1,Piece.FLOWER);
        if (flowersRight) s.put(2,1,1,Piece.FLOWER);
        return s.list();
    }

    /**
     * A cairn of the building guide: an irregular cone of field and dressed stones on a wide base, its outline drawn
     * from one of four shapes, with a bench of two seats beside it looking over the road.
     */
    static List<Part> cairnFramed(int shape) {
        var s=new Sketch();
        int gap=shape&3;
        int[][] corners={{-1,-1},{1,-1},{1,1},{-1,1}};
        for (int u=-1;u<=1;u++) for (int v=-1;v<=1;v++) {
            boolean corner=u!=0 && v!=0;
            if (corner && u==corners[gap][0] && v==corners[gap][1]) continue;
            s.put(u,v,0,(u+v+shape)%3==0?Piece.DRESSED:Piece.STONE);
        }
        s.put(0,0,1,Piece.STONE);
        s.put(-1,0,1,Piece.STONE_STAIRS,Facing.U_POS);
        s.put(1,0,1,Piece.STONE_STAIRS,Facing.U_NEG);
        s.put(0,-1,1,Piece.STONE_STAIRS,Facing.V_POS);
        s.put(0,1,1,(shape&4)!=0?Piece.STONE:Piece.STONE_STAIRS,Facing.V_NEG);
        Facing lean=new Facing[]{Facing.U_NEG,Facing.V_POS,Facing.U_POS,Facing.V_NEG}[gap];
        int[] l={-1,0}; if (lean==Facing.V_POS) l=new int[]{0,1}; else if (lean==Facing.U_POS) l=new int[]{1,0}; else if (lean==Facing.V_NEG) l=new int[]{0,-1};
        s.put(l[0],l[1],1,Piece.STONE);
        s.put(0,0,2,Piece.DRESSED);
        s.put(l[0],l[1],2,Piece.STONE_SLAB);
        if ((shape&8)!=0) {
            s.put(0,0,3,Piece.STONE_WALL);
            s.put(0,0,4,Piece.DRESSED_SLAB);
        } else s.put(0,0,3,Piece.STONE_SLAB);
        if ((shape&4)!=0) s.put(-l[0],-l[1],1,Piece.STONE_SLAB);
        for (int u=3;u<=4;u++) {
            s.put(u,0,0,Piece.STONE);
            s.put(u,0,1,Piece.SEAT,Facing.V_POS);
        }
        return s.list();
    }

    /** A rough cairn of field stones, three high, with a bench of two seats beside it looking over the road. */
    static List<Part> cairn() {
        var out=new ArrayList<Part>();
        out.add(new Part(0,0,0,Piece.STONE));
        out.add(new Part(0,1,0,Piece.STONE));
        out.add(new Part(1,0,0,Piece.STONE));
        out.add(new Part(1,1,0,Piece.STONE));
        out.add(new Part(0,0,1,Piece.STONE));
        out.add(new Part(0,1,1,Piece.STONE));
        out.add(new Part(1,0,1,Piece.STONE_STAIRS,Facing.U_NEG));
        out.add(new Part(1,1,1,Piece.STONE_SLAB));
        out.add(new Part(0,0,2,Piece.STONE));
        out.add(new Part(0,1,2,Piece.STONE_STAIRS,Facing.V_NEG));
        out.add(new Part(0,0,3,Piece.STONE_WALL));
        for (int u=3;u<=4;u++) {
            out.add(new Part(u,0,0,Piece.STONE));
            out.add(new Part(u,0,1,Piece.SEAT,Facing.V_POS));
        }
        return out;
    }

    /**
     * A caravan camp: a cloth awning on four posts over barrels, a campfire on a hearth of gravel and stones well
     * clear of the cloth, and a log to sit on. Fits the footprint of a roadside shelter, u -3..3, v 0..5.
     */
    static List<Part> camp() {
        var out=new ArrayList<Part>();
        for (int u=-3;u<=0;u++) for (int v=3;v<=5;v++) {
            boolean post=(u==-3 || u==0) && (v==3 || v==5);
            if (post) for (int h=1;h<=2;h++) out.add(new Part(u,v,h,Piece.FENCE));
            out.add(new Part(u,v,3,Piece.CLOTH));
        }
        out.add(new Part(-2,5,1,Piece.BARREL));
        out.add(new Part(-1,5,1,Piece.BARREL));
        out.add(new Part(-2,4,1,Piece.BARREL));
        for (int u=1;u<=3;u++) for (int v=2;v<=4;v++) out.add(new Part(u,v,0,u==2 && v==3?Piece.STONE:Piece.HEARTH));
        out.add(new Part(2,3,1,Piece.CAMPFIRE));
        out.add(new Part(2,5,1,Piece.BEAM,Facing.U_POS));
        out.add(new Part(2,5,0,Piece.HEARTH));
        return out;
    }

    /**
     * The caravan camp of the building guide: a canvas awning with a contrasting border on both sides, on thin poles with
     * a log foot, sloping a block down toward the open front and reaching a block past the front poles; canvas hangs
     * down the back and the side away from the fire, so it reads as a tent open to the hearth. A bedroll lies under
     * it, a lantern hangs under the front corner, and a barrel, a second barrel on a bale and nothing else stand together at the
     * entrance. The hearth and log seat of the old camp stay. Fits the footprint of a roadside shelter, u -3..3, v 0..5.
     */
    static List<Part> campFramed() {
        var s=new Sketch();
        // A transverse ridge connects the two slopes of the tent. Bind the corners in a contrasting cloth.
        for (int u=-3;u<=0;u++) {
            Piece cloth=u==-3 || u==0?Piece.CLOTH_STRIPE:Piece.CLOTH;
            for (int v=1;v<=5;v++) s.put(u,v,v==1 || v==5?3:4,cloth);
            if (u>-3 && u<0) s.put(u,5,2,cloth);
            for (int v=2;v<=4;v+=2) s.put(u,v,3,Piece.BEAM,Facing.U_POS);
        }
        // The side away from the fire.
        s.put(-3,3,2,Piece.CLOTH);
        s.put(-3,4,2,Piece.CLOTH);
        s.put(-3,3,3,Piece.CLOTH);
        for (int u=-3;u<=0;u+=3) {
            s.put(u,2,1,Piece.POST);
            s.put(u,2,2,Piece.FENCE);
            s.put(u,5,1,Piece.POST);
            s.put(u,5,2,Piece.FENCE);
        }
        s.put(0,1,2,Piece.HANGING_LANTERN);
        // A bedroll under the high side.
        s.put(-1,4,1,Piece.BED_FOOT,Facing.U_NEG);
        s.put(-2,4,1,Piece.BED_HEAD,Facing.U_NEG);
        // The packs at the entrance.
        s.put(-3,1,1,Piece.HAY);
        s.put(-3,1,2,Piece.BARREL);
        s.put(-2,1,1,Piece.BARREL);
        for (int u=1;u<=3;u++) for (int v=2;v<=4;v++) s.put(u,v,0,u==2 && v==3?Piece.STONE:Piece.HEARTH);
        s.put(2,3,1,Piece.CAMPFIRE);
        s.put(2,5,1,Piece.BEAM,Facing.U_POS);
        s.put(2,5,0,Piece.HEARTH);
        return s.list();
    }

    /**
     * The notice board of the building guide: the old posts and board under a small gable roof on a beam, which
     * overhangs the posts and shelters the notices. u -3..3, v -1..1.
     */
    static List<Part> boardFramed() {
        var s=new Sketch();
        for (int u=-2;u<=2;u++) {
            boolean post=Math.abs(u)==2;
            for (int h=1;h<=3;h++) if (post || h>=2) s.put(u,0,h,post?(h==1?Piece.DRESSED:Piece.POST):Piece.PLANKS);
            s.put(u,0,4,Piece.BEAM,Facing.U_POS);
        }
        for (int u=-3;u<=3;u++) {
            s.put(u,-1,4,Piece.ROOF,Facing.V_POS);
            s.put(u,1,4,Piece.ROOF,Facing.V_NEG);
            s.put(u,0,5,Piece.ROOF_SLAB);
        }
        s.put(-3,0,4,Piece.BEAM,Facing.U_POS);
        s.put(3,0,4,Piece.BEAM,Facing.U_POS);
        for (int side=-1;side<=1;side+=2) {
            s.put(3*side,0,3,Piece.ROOF_UNDER,side<0?Facing.U_POS:Facing.U_NEG);
            s.put(2*side,1,1,Piece.STONE_STAIRS,Facing.V_NEG);
        }
        s.put(0,-1,3,Piece.HANGING_LANTERN);
        s.put(-1,-1,3,Piece.SIGN,Facing.V_NEG);
        s.put(1,-1,2,Piece.SIGN,Facing.V_NEG);
        return s.list();
    }

    /**
     * A notice board beside the road: two upright posts, a board of planks between them under a slab, and two notices
     * on its face toward the road, at v=-1. u -2..2.
     */
    static List<Part> board() {
        var out=new ArrayList<Part>();
        for (int u=-2;u<=2;u++) {
            boolean post=Math.abs(u)==2;
            for (int h=1;h<=3;h++) if (post || h>=2) out.add(new Part(u,0,h,post?Piece.POST:Piece.PLANKS));
            out.add(new Part(u,0,4,Piece.ROOF_SLAB));
        }
        out.add(new Part(-1,-1,3,Piece.SIGN,Facing.V_NEG));
        out.add(new Part(1,-1,2,Piece.SIGN,Facing.V_NEG));
        return out;
    }

    // ---- reading a drawing -------------------------------------------------------------------------------

    static long key(int u,int v,int h) { return ((long)(u&0xffff)<<32)|((long)(v&0xffff)<<16)|(h&0xffff); }

    /** The drawing by position. Throws when two parts share a block. */
    static Map<Long,Part> byPosition(List<Part> parts) {
        var map=new HashMap<Long,Part>();
        for (var p:parts) if (map.put(key(p.u(),p.v(),p.h()),p)!=null)
            throw new IllegalStateException("Two parts at "+p.u()+","+p.v()+","+p.h());
        return map;
    }

    /** The lowest and highest u and v the parts cover: {uMin,uMax,vMin,vMax}. */
    static int[] bounds(List<Part> parts) {
        int[] b={Integer.MAX_VALUE,Integer.MIN_VALUE,Integer.MAX_VALUE,Integer.MIN_VALUE};
        for (var p:parts) {
            b[0]=Math.min(b[0],p.u()); b[1]=Math.max(b[1],p.u());
            b[2]=Math.min(b[2],p.v()); b[3]=Math.max(b[3],p.v());
        }
        return b;
    }
}
