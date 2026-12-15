package fr.arpet.app.lite;

import android.database.sqlite.SQLiteDatabase;
import fr.arpet.app.SessionLog;
import fr.arpet.app.lite.RoomRegistration.Match;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.core.Vec2;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

/** Single-writer companion to the RC8 index, in the same private database.
 * Source exposures never change. The materialized evidence is replaceable.
 * Frames whose coordinate systems cannot be proved compatible stay apart. */
final class RoomArchive {
    private static final long MS=1_000_000L;
    private static final Rigid ID=Rigid.ID;
    record State(long stamp,long token,int stored,int zones,int matches,double rms,boolean aligned,
                 RoomMemory.Preview forecast,LoopClosure.Return correction,long lastDepth){
        static final State EMPTY=new State(0,0,0,0,0,0,false,null,null,0);
    }
    // Historical SQLite names identify local coordinates, never a room.
    record Zone(long id,int frames,RoomMemory.Preview map){}
    private record Index(long id,long zone,long visit,long token,long stamp,long[] sketch,int support){}
    private record Reference(MetricView frame,Rigid transform){}
    private final SQLiteDatabase db;
    private final ArrayList<Index> keys=new ArrayList<>();
    private final LinkedHashMap<Long,Reference> cache=new LinkedHashMap<>(24,.75f,true);
    private final HashMap<Long,java.util.HashSet<Long>> excluded=new HashMap<>();
    private final HashMap<String,Long> visits=new HashMap<>();
    private final VisitContinuity continuity=new VisitContinuity();
    private final RoomRegistration.Lookup registration=new RoomRegistration.Lookup();
    private long lookupNs;
    private int inspected;
    // The writer is the sole owner of these references. The extra worker
    // returns the same object without reading or mutating it. Assigning an
    // anonymous visit gives pending and future results the same target.
    static final class Receipt {
        private final long stamp,epoch;
        final int rays;
        boolean assigned(){return row>0;}
        private long row,visit;
        private byte[] raw,extra;
        private Receipt(MetricView view){
            stamp=view.time();epoch=view.generation();rays=view.reliable()?view.samples().length:0;
        }
    }
    private final ArrayList<Receipt> draft=new ArrayList<>();
    private final MetricWindow recent=new MetricWindow();
    private RoomMemory memory;
    private String name="";
    private long zone,visit,epoch=-1,last,matched,lastDepth,basis;
    private int frames,zones;
    private long firstPending;
    private java.util.Set<Long> earlier=Collections.emptySet();
    private Rigid transform=ID;
    private LiteGeometry.Crop crop;
    private volatile State state=State.EMPTY;
    State status(){return state;}
    int drafts(){return draft.size();}
    RoomArchive(SQLiteDatabase db){
        this.db=db;
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_visits(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_axes(name TEXT NOT NULL,visit INTEGER NOT NULL,"+
            "epoch INTEGER NOT NULL,basis INTEGER NOT NULL,PRIMARY KEY(name,visit,epoch))");
        db.execSQL("CREATE TABLE IF NOT EXISTS room_layout(id INTEGER PRIMARY KEY AUTOINCREMENT,"+
            "name TEXT NOT NULL,moving INTEGER NOT NULL,fixed INTEGER NOT NULL,co REAL,si REAL,x REAL,z REAL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS layout_owner ON room_layout(name,id)");
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_zones(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_frames(id INTEGER PRIMARY KEY,name TEXT NOT NULL,zone INTEGER,visit INTEGER,"+
            "epoch INTEGER,stamp INTEGER,sketch BLOB,data BLOB NOT NULL,co REAL,si REAL,x REAL,z REAL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_later(id INTEGER PRIMARY KEY,name TEXT NOT NULL,"+
            "visit INTEGER NOT NULL,epoch INTEGER NOT NULL,stamp INTEGER NOT NULL,data BLOB NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS spatial_owner ON spatial_frames(name,zone)");
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_exclusions(name TEXT NOT NULL,zone INTEGER,k INTEGER,PRIMARY KEY(zone,k))");
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_cells(name TEXT NOT NULL,zone INTEGER,k INTEGER,data BLOB NOT NULL,PRIMARY KEY(zone,k))");
    }
    static void forget(SQLiteDatabase db,String where,String[] args){
        for(String table:new String[]{"room_layout","spatial_later","spatial_axes","spatial_exclusions","spatial_cells","spatial_frames","spatial_zones","spatial_visits"})
            db.delete(table,where,args);
    }
    void forgotten(String removed){
        if(removed==null||removed.equals(name))interrupt();
        if(removed==null)visits.clear();else visits.remove(removed);
        cache.clear();
    }
    void breakTrack(){
        earlier=Collections.emptySet();firstPending=0;
        basis=zone=last=matched=0;epoch=-1;transform=ID;memory=null;crop=null;
        continuity.reset(null);registration.clear();recent.clear();state=State.EMPTY;lastDepth=0;
    }
    void interrupt(){
        breakTrack();name="";excluded.clear();keys.clear();draft.clear();cache.clear();frames=zones=0;visit=0;
    }
    void startVisit(){interrupt();visits.clear();}
    private long create(String table){
        try(var statement=db.compileStatement("INSERT INTO "+table+"(name) VALUES(?)")){
            statement.bindString(1,name);
            return statement.executeInsert();
        }
    }
    void select(String room)throws IOException{
        if(name.equals(room))return;
        breakTrack();keys.clear();cache.clear();excluded.clear();name=room;
        try(var c=db.rawQuery("SELECT zone,k FROM spatial_exclusions WHERE name=?",new String[]{name})){
            while(c.moveToNext())excluded.computeIfAbsent(c.getLong(0),j->new java.util.HashSet<>()).add(c.getLong(1));
        }
        visit=visits.computeIfAbsent(room,ignored->create("spatial_visits"));
        try(var c=db.rawQuery("SELECT COUNT(*) FROM spatial_zones WHERE name=?",new String[]{name})){
            c.moveToFirst();zones=c.getInt(0);
        }
        try(var c=db.rawQuery("SELECT id,zone,visit,epoch,stamp,sketch,data FROM spatial_frames WHERE name=? ORDER BY id",new String[]{name})){
            frames=c.getCount();
            while(c.moveToNext())if(!c.isNull(5)&&c.getLong(1)!=0){
                long[] bits=new long[16];ByteBuffer.wrap(c.getBlob(5)).asLongBuffer().get(bits);
                keys.add(new Index(c.getLong(0),c.getLong(1),c.getLong(2),c.getLong(3),c.getLong(4),bits,MetricView.support(c.getBlob(6))));
            }
        }
        if(!draft.isEmpty()){
            // Same low priority queue as incoming frames. Assignment includes
            // the entire in-memory prefix, even after several stream changes.
            db.beginTransaction();
            try{
                for(var receipt:draft){
                    record(MetricView.decode(receipt.raw),receipt);
                    if(receipt.extra!=null)detail(receipt,receipt.extra);
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            for(var receipt:draft){receipt.raw=null;receipt.extra=null;}
            draft.clear();
        }
    }
    void offer(MetricView frame)throws IOException{offer(frame,false);}
    Receipt offer(MetricView frame,boolean bridge)throws IOException{
        if(frame==null)return null;
        frame=recent.add(frame);
        if(frame==null)return null;
        if(bridge){
            // Preserve all main exposures. Intermediate bearings with no
            // trustworthy result still help later triangulation, but must
            // not break continuity or create an empty zone on their own.
            boolean use=frame.reliable()&&(frame.triangulated()>0||frame.localized()>=6);
            if(SessionLog.enabled())SessionLog.event("lite.roomBridge","captureNs",frame.time(),
                "kept",use,"localized",frame.localized(),"rays",frame.triangulated());
            if(!use)return null;
        }
        var target=new Receipt(frame);
        if(name.isEmpty()){target.raw=frame.encode();draft.add(target);return target;}
        db.beginTransaction();
        try{record(frame,target);db.setTransactionSuccessful();}finally{db.endTransaction();}
        return target;
    }
    boolean detail(Receipt target,byte[] data){
        if(target==null||data==null||data.length==0||data.length%6!=0||data.length>6*640)return false;
        if(target.row==0){
            if(target.raw==null||target.extra!=null||!draft.contains(target))return false;
            target.extra=data;return true;
        }
        // Never attach a late result to a new visit reusing a row number.
        // Derive the name from the target itself, never from the open room.
        try(var stmt=db.compileStatement("INSERT OR IGNORE INTO spatial_later(id,name,visit,epoch,stamp,data) "+
                "SELECT id,name,visit,epoch,stamp,? FROM spatial_frames WHERE id=? AND visit=? AND epoch=? AND stamp=?")){
            stmt.bindBlob(1,data);stmt.bindLong(2,target.row);stmt.bindLong(3,target.visit);
            stmt.bindLong(4,target.epoch);stmt.bindLong(5,target.stamp);
            return stmt.executeUpdateDelete()==1;
        }
    }
    private Reference read(long id)throws IOException{
        var cached=cache.get(id);if(cached!=null)return cached;
        try(var c=db.rawQuery("SELECT data,co,si,x,z FROM spatial_frames WHERE id=? AND name=?",new String[]{Long.toString(id),name})){
            if(!c.moveToFirst())throw new IOException("frame");
            var r=new Reference(MetricView.decode(c.getBlob(0)),new Rigid(c.getDouble(1),c.getDouble(2),c.getDouble(3),c.getDouble(4)));
            if(cache.size()>=24)cache.remove(cache.keySet().iterator().next());
            cache.put(id,r);return r;
        }
    }
    private RoomMemory load(long id){
        var m=new RoomMemory();
        try(var c=db.rawQuery("SELECT k,data FROM spatial_cells WHERE zone=? AND name=?",new String[]{Long.toString(id),name})){
            while(c.moveToNext())m.cells.put(c.getLong(0),RoomMemory.Cell.read(c.getBlob(1)));
        }
        return m;
    }
    private Match find(MetricView frame,long[] bits)throws IOException{
        if(keys.isEmpty()||bits==null||!frame.reliable())return null;
        long start=System.nanoTime();
        int n=Math.min(24,keys.size()),live=frame.localized();int[] score=new int[n];Index[] top=new Index[n];
        for(var k:keys){
            if(k.visit==visit&&k.token==frame.generation()&&frame.time()-k.stamp<8_000*MS)continue;
            int q=RoomRegistration.rank(bits,k.sketch,live,k.support);
            if(q<=score[n-1])continue;
            int j=n-1;
            while(j>0&&score[j-1]<q){top[j]=top[j-1];score[j]=score[j-1];j--;}
            top[j]=k;score[j]=q;
        }
        var search=new RoomRegistration.Search(frame);
        boolean extended=false,primary=false;
        for(var key:top){
            if(key==null)break;
            if(inspected==8){
                primary=true;
                if(!registration.start(search))break;
                extended=true;
            }
            // No additional database reads when the main lookup is slow.
            if(extended&&System.nanoTime()-start>13_000_000L)break;
            var old=read(key.id);
            search.consider(key.zone,key.id,old.frame,old.transform,excluded.get(key.zone));
            inspected++;
        }
        if(!primary)registration.start(search);
        if(extended&&inspected>8)registration.more(search);
        lookupNs=System.nanoTime()-start;
        return registration.result();
    }
    private boolean compatible(LiteGeometry.Crop next){
        return RoomTimeline.sameOptics(crop,next);
    }
    private void saveCells(java.util.Set<Long> updates){
        if(!updates.isEmpty())try(var w=db.compileStatement("INSERT OR REPLACE INTO spatial_cells VALUES(?,?,?,?)")){
            var skips=excluded.computeIfAbsent(zone,j->new java.util.HashSet<>());
            w.bindString(1,name);w.bindLong(2,zone);
            for(long k:updates){
                var cell=memory.cells.get(k);
                w.bindLong(3,k);w.bindBlob(4,cell.encode());w.execute();
                // Remove contradicted landmarks from the old-view search,
                // including the very first search after a process restart.
                if(cell.unstable()){
                    if(skips.add(k))db.execSQL("INSERT OR IGNORE INTO spatial_exclusions VALUES (?,?,?)",new Object[]{name,zone,k});
                }else if(skips.remove(k))db.execSQL("DELETE FROM spatial_exclusions WHERE zone=? AND k=?",new Object[]{zone,k});
            }
        }
    }
    /** Retroactively attach an uninterrupted prefix when a second pair
     * proves its alignment. Rebuild only derived cells. A conflict aborts
     * the link before any persistent state changes. Raw exposures survive. */
    private int attach(long target,Rigid align,long now)throws IOException{
        var next=load(target);
        var prior=next.beforeReturn(visit,now);
        var dirty=new java.util.HashSet<Long>();
        int count=0;
        try(var c=db.rawQuery("SELECT visit,epoch,data FROM spatial_frames WHERE name=? AND zone=? ORDER BY id",
                new String[]{name,Long.toString(zone)})){
            while(c.moveToNext()){
                if(c.getLong(0)!=visit||c.getLong(1)!=epoch)return 0;
                var old=MetricView.decode(c.getBlob(2));
                if(old.reliable()&&!next.add(old,align,visit,now))return 0;
                dirty.addAll(next.changed);count++;
            }
        }
        if(count==0)return 0;
        db.execSQL("UPDATE spatial_frames SET zone=?,co=?,si=?,x=?,z=? WHERE zone=? AND name=?",
            new Object[]{target,align.cos(),align.sin(),align.dx(),align.dz(),zone,name});
        for(String table:new String[]{"spatial_cells","spatial_exclusions"})
            db.delete(table,"name=? AND zone=?",new String[]{name,Long.toString(zone)});
        db.delete("spatial_zones","name=? AND id=?",new String[]{name,Long.toString(zone)});
        for(int i=keys.size()-1;i>=0;i--){
            var old=keys.get(i);if(old.zone!=zone)continue;
            keys.set(i,new Index(old.id,target,old.visit,old.token,old.stamp,old.sketch,old.support));cache.remove(old.id);
        }
        earlier=prior;
        excluded.remove(zone);zone=target;zones--;memory=next;saveCells(dirty);
        return count;
    }
    // Frames without any coordinates can precede the first reliable depth.
    // Keep every exposure. Resolve only the contiguous prefix of this run.
    private void bindPrefix(){
        if(firstPending==0||zone==0)return;
        db.execSQL("UPDATE spatial_frames SET zone=?,co=?,si=?,x=?,z=? WHERE name=? AND zone=0 AND visit=? AND epoch=? AND id>=?",
            new Object[]{zone,transform.cos(),transform.sin(),transform.dx(),transform.dz(),name,visit,epoch,firstPending});
        firstPending=0;
    }
    private void record(MetricView frame,Receipt receipt)throws IOException{
        var eye=frame.camera().centre();long t=frame.time();
        // The live horizontal coordinate system survives a stereo reset
        // (e.g. height adjustment). A pause, room change or new visit clears
        // it in breakTrack. This tag cannot restore a live alignment.
        if(basis==0)basis=Math.max(1,t);
        if(epoch!=frame.generation())db.execSQL("INSERT OR IGNORE INTO spatial_axes(name,visit,epoch,basis) VALUES(?,?,?,?)",
            new Object[]{name,visit,frame.generation(),basis});
        String cause=last<=0?"start":epoch!=frame.generation()?"epoch":t<=last||t-last>2_000*MS?"gap":
            !compatible(frame.crop())?"lens":null;
        if(cause!=null){
            firstPending=lastDepth=0;earlier=Collections.emptySet();
            epoch=frame.generation();zone=matched=0;memory=null;transform=ID;registration.clear();crop=frame.crop();
        }
        if(zone==0&&firstPending==0)continuity.reset(null);
        boolean continuous=continuity.advance(frame);
        if(firstPending!=0&&!continuous)firstPending=0;
        int linked=0;
        last=t;
        long[] bits=frame.features().usable()?PlaceBook.sketch(frame.features()):null;
        inspected=0;lookupNs=0;
        var match=find(frame,bits);
        LoopClosure.Return delta=null;
        if(match!=null){
            var fit=match.fit();var alignment=fit.transform();
            if(match.root()!=zone){
                // First link to a previous coordinate system changes only
                // the archive transform. No camera motion is inferred.
                if(zone!=0&&matched==0&&continuous&&fit.inliers()>=8&&fit.rms()<.052)
                    linked=attach(match.root(),alignment,System.currentTimeMillis());
                if(linked==0){
                    memory=load(match.root());
                    earlier=memory.beforeReturn(visit,System.currentTimeMillis());
                }
                zone=match.root();transform=alignment;matched=t;
            }else if(transform.near(alignment,eye,.32,.085)){
                if(matched==0)earlier=memory.beforeReturn(visit,System.currentTimeMillis());
                Vectors shift=shift(transform,alignment,eye);
                delta=new LoopClosure.Return(t,shift.offset,shift.angle,fit.inliers(),fit.measured(),fit.rms());
                matched=t;
            }else{
                // A large discontinuity is not a camera correction.
                cause="jump";
                zone=matched=0;memory=null;registration.clear();match=null;
            }
        }
        if(matched>0&&!continuous&&match==null){
            cause="uncertain";zone=matched=0;memory=null;transform=ID;registration.clear();
        }
        if(zone==0){
            earlier=Collections.emptySet();transform=ID;
            if(frame.reliable()&&(frame.samples().length>0||frame.localized()>=3)){
                zone=create("spatial_zones");zones++;
            }
            memory=new RoomMemory();
            if(firstPending==0)continuity.reset(frame);
        }
        long wall=System.currentTimeMillis();
        if(match!=null)continuity.reset(frame);
        boolean aligned=matched>0&&frame.reliable();
        if(zone!=0&&!memory.add(frame,transform,visit,wall)&&frame.reliable()){
            earlier=Collections.emptySet();cause="conflict";
            zone=create("spatial_zones");zones++;memory=new RoomMemory();transform=ID;matched=0;
            aligned=false;delta=null;match=null;registration.clear();continuity.reset(frame);memory.add(frame,transform,visit,wall);
        }
        bindPrefix();
        if(zone!=0)saveCells(memory.changed);
        try(var stmt=db.compileStatement("INSERT INTO spatial_frames(name,zone,visit,epoch,stamp,sketch,data,co,si,x,z) VALUES(?,?,?,?,?,?,?,?,?,?,?)")){
            stmt.bindString(1,name);stmt.bindLong(2,zone);stmt.bindLong(3,visit);
            stmt.bindLong(4,epoch);stmt.bindLong(5,t);
            if(bits!=null){
                ByteBuffer b=ByteBuffer.allocate(128);b.asLongBuffer().put(bits);
                stmt.bindBlob(6,b.array());
            }else stmt.bindNull(6);
            stmt.bindBlob(7,frame.encode());stmt.bindDouble(8,transform.cos());stmt.bindDouble(9,transform.sin());
            stmt.bindDouble(10,transform.dx());stmt.bindDouble(11,transform.dz());
            long id=stmt.executeInsert();frames++;
            receipt.row=id;receipt.visit=visit;
            if(zone==0){
                if(firstPending==0)firstPending=id;
            }else if(bits!=null)keys.add(new Index(id,zone,visit,epoch,t,bits,frame.reliable()?frame.localized():0));
        }
        var preview=aligned?memory.preview(t,transform.inverse(),eye,4.8,wall,visit,earlier):null;
        var fit=match==null?null:match.fit();
        if(frame.reliable()&&frame.samples().length>0)lastDepth=t;
        state=new State(t,epoch,frames,zones,fit==null?0:fit.inliers(),fit==null?0:fit.rms(),aligned,preview,delta,lastDepth);
        if(SessionLog.enabled())SessionLog.event("lite.room3d","captureNs",t,"epoch",epoch,
            "shots",frames,"rooms",1,"localFrames",zones,"shortlist",inspected,"matchPass",match==null?0:registration.pass(),"lookupNs",lookupNs,
            "joined",linked,"zoneReason",cause,"pendingDepth",zone==0,
            "lastDepthNs",lastDepth,"returningCells",preview==null?0:preview.thisVisit(),
            "oldCells",preview==null?0:preview.dots().size()-preview.thisVisit(),"driftRisk",continuity.risk(),"rays",frame.samples().length,"edges3d",frame.edges().size(),"multiRays",frame.triangulated(),"located",frame.localized(),
            "uncertaintyM",frame.error(),"reliable",frame.reliable(),"aligned",aligned,"inliers",state.matches(),
            "rmsM",fit==null?null:fit.rms(),"cells",memory.cells.size(),"changed",memory.changed.size(),
            "predictions",preview==null?0:preview.dots().size(),"loopM",delta==null?null:delta.offset().length());
    }
    private record Vectors(Vec2 offset,double angle){}
    private static Vectors shift(Rigid prior,Rigid current,SceneTriangulation.V eye){
        var p=prior.inverse().apply(current.apply(eye));
        return new Vectors(new Vec2(p.x()-eye.x(),p.z()-eye.z()),prior.angle(current));
    }
    // Only the consultation overlay owns these transforms. The foreign
    // endpoints are immutable exposure IDs within one canonical place.
    boolean edit(String room,RoomAtlas.Edit edit){
        db.beginTransaction();
        try{
            try(var c=db.rawQuery("SELECT COALESCE(MAX(id),0) FROM room_layout WHERE name=?",new String[]{room})){
                if(!c.moveToFirst()||c.getLong(0)!=edit.expectedLast())return false;
            }
            var pin=edit.pin();
            if(pin==null){
                if(edit.expectedLast()<=0||db.delete("room_layout","name=? AND id=?",
                    new String[]{room,Long.toString(edit.expectedLast())})!=1)return false;
            }else{
                var t=pin.transform();
                if(!Double.isFinite(t.dx()+t.dz())||!(Math.abs(Math.hypot(t.cos(),t.sin())-1)<.0001))return false;
                try(var c=db.rawQuery("SELECT COUNT(*) FROM spatial_frames WHERE name=? AND id IN(?,?)",
                        new String[]{room,Long.toString(pin.moving()),Long.toString(pin.fixed())})){
                    if(!c.moveToFirst()||c.getInt(0)!=2)return false;
                }
                db.execSQL("INSERT INTO room_layout(name,moving,fixed,co,si,x,z) VALUES(?,?,?,?,?,?,?)",
                    new Object[]{room,pin.moving(),pin.fixed(),t.cos(),t.sin(),t.dx(),t.dz()});
            }
            db.setTransactionSuccessful();
            return true;
        }finally{db.endTransaction();}
    }
    // Only the foreground reader asks for this snapshot. All rows belong to
    // the canonical selected name. No live lookup cache, confirmation gate,
    // draft, active room or pose is changed when consulting the plan.
    RoomAtlas snapshot(String room){
        var result=new RoomAtlas();
        try(var c=db.rawQuery("SELECT id,moving,fixed,co,si,x,z FROM room_layout WHERE name=? ORDER BY id",new String[]{room})){
            while(c.moveToNext())result.adjustment(c.getLong(0),new RoomAtlas.Pin(c.getLong(1),c.getLong(2),
                new Rigid(c.getDouble(3),c.getDouble(4),c.getDouble(5),c.getDouble(6))));
        }
        var skips=new HashMap<Long,java.util.HashSet<Long>>();
        try(var c=db.rawQuery("SELECT zone,k FROM spatial_exclusions WHERE name=?",new String[]{room})){
            while(c.moveToNext())skips.computeIfAbsent(c.getLong(0),j->new java.util.HashSet<>()).add(c.getLong(1));
        }
        for(var source:maps(room)){
            var removed=skips.computeIfAbsent(source.id,j->new java.util.HashSet<>());
            for(var d:source.map.dots())if(d.disputed())removed.add(RoomMemory.key(d.point()));
            result.source(source.id,source.frames,source.map,removed);
        }
        try(var c=db.rawQuery("SELECT f.id,f.zone,f.sketch,f.data,f.co,f.si,f.x,f.z,f.visit,a.basis,d.data FROM spatial_frames f "+
                "LEFT JOIN spatial_axes a ON f.name=a.name AND f.visit=a.visit AND f.epoch=a.epoch "+
                "LEFT JOIN spatial_later d ON d.id=f.id AND d.name=f.name AND d.visit=f.visit AND d.epoch=f.epoch AND d.stamp=f.stamp "+
                "WHERE f.name=? ORDER BY f.id",new String[]{room})){
            while(c.moveToNext()){
                byte[] data=c.getBlob(3);
                var pose=new Rigid(c.getDouble(4),c.getDouble(5),c.getDouble(6),c.getDouble(7));
                try{
                    if(!Double.isFinite(pose.dx()+pose.dz())||!(Math.abs(Math.hypot(pose.cos(),pose.sin())-1)<.0001))
                        throw new IOException("transform");
                    long[] sketch=null;
                    var frame=MetricView.forPlan(data);
                    if(frame.localized()>0&&!c.isNull(2)){
                        var raw=c.getBlob(2);
                        if(raw.length==128){sketch=new long[16];ByteBuffer.wrap(raw).asLongBuffer().get(sketch);}
                    }
                    result.capture(c.getLong(0),c.getLong(1),c.getLong(8),c.isNull(9)?0:c.getLong(9),pose,frame,sketch,data,c.isNull(10)?null:c.getBlob(10));
                }catch(IOException invalid){result.interrupt();}
            }
        }
        return result;
    }
    static RoomAtlas.Plan assemble(RoomAtlas atlas,long start)throws IOException{
        var plan=atlas.assemble();var stats=plan.map().stats();
        int recovered=0,detail=0,replay=0,later=0;
        for(var d:plan.map().dots()){
            if(d.reconstructed())recovered++;
            if(d.detail())detail++;
            if(d.replayed())replay++;
            if(d.later())later++;
        }
        if(SessionLog.enabled())SessionLog.event("lite.roomDisplay","shots",plan.frames(),"visits",plan.visits(),
            "plans",1,"eligible",atlas.eligible,"recovered",recovered,"edges3d",plan.edges().size(),
            "compared",atlas.mosaic.compared,"commonOrigin",plan.shared(),"legacyHeight",atlas.historicalLinks(),"visualLinks",plan.visual(),
            "pooledLinks",plan.cloud(),"rayPairs",atlas.rayPairs,"rayLinks",atlas.rayLinks,
            "manualLinks",plan.manual(),"inconsistent",plan.rejected(),"unreadable",atlas.unreadable,
            "situatedShots",plan.situated(),"noMapShots",plan.empty(),"waitingShots",plan.waiting(),
            "waitingPoints",plan.waitingPoints(),"waitingEdges",plan.waitingEdges(),
            "fineSamples",detail,"trackPoints",replay,"laterPoints",later,"badDetail",atlas.badDetail,
            "uniqueCells",stats.cells(),"stableCells",stats.stable(),"elapsedNs",System.nanoTime()-start);
        return plan;
    }
    RoomAtlas.Plan display(String room)throws IOException{
        long start=System.nanoTime();return assemble(snapshot(room),start);
    }
    List<Zone> maps(String room){
        var out=new ArrayList<Zone>();
        try(var c=db.rawQuery("SELECT zone,COUNT(*) FROM spatial_frames WHERE name=? GROUP BY zone ORDER BY zone",new String[]{room})){
            while(c.moveToNext()){
                long id=c.getLong(0);var m=new RoomMemory();
                try(var cells=db.rawQuery("SELECT k,data FROM spatial_cells WHERE zone=? AND name=?",new String[]{Long.toString(id),room})){
                    while(cells.moveToNext())m.cells.put(cells.getLong(0),RoomMemory.Cell.read(cells.getBlob(1)));
                }
                var map=m.preview(0,ID,null,0,System.currentTimeMillis());
                out.add(new Zone(id,c.getInt(1),map));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
