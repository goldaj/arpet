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
                 RoomMemory.Preview forecast,LoopClosure.Return correction){
        static final State EMPTY=new State(0,0,0,0,0,0,false,null,null);
    }
    record Zone(long id,int frames,RoomMemory.Preview map){}
    private record Index(long id,long zone,long visit,long token,long stamp,long[] sketch){}
    private record Reference(MetricView frame,Rigid transform){}
    private final SQLiteDatabase db;
    private final ArrayList<Index> keys=new ArrayList<>();
    private final LinkedHashMap<Long,Reference> cache=new LinkedHashMap<>(24,.75f,true);
    private final HashMap<String,Long> visits=new HashMap<>();
    private final RoomRegistration registration=new RoomRegistration();
    private final ArrayList<byte[]> draft=new ArrayList<>();
    private final ArrayList<MetricView> recent=new ArrayList<>();
    private RoomMemory memory;
    private String name="";
    private long zone,visit,epoch=-1,last,matched;
    private int frames,zones;
    private Rigid transform=ID;
    private LiteGeometry.Crop crop;
    private volatile State state=State.EMPTY;
    State status(){return state;}
    int drafts(){return draft.size();}
    RoomArchive(SQLiteDatabase db){
        this.db=db;
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_visits(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_zones(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_frames(id INTEGER PRIMARY KEY,name TEXT NOT NULL,zone INTEGER,visit INTEGER,"+
            "epoch INTEGER,stamp INTEGER,sketch BLOB,data BLOB NOT NULL,co REAL,si REAL,x REAL,z REAL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS spatial_owner ON spatial_frames(name,zone)");
        db.execSQL("CREATE TABLE IF NOT EXISTS spatial_cells(name TEXT NOT NULL,zone INTEGER,k INTEGER,data BLOB NOT NULL,PRIMARY KEY(zone,k))");
    }
    static void forget(SQLiteDatabase db,String where,String[] args){
        for(String table:new String[]{"spatial_cells","spatial_frames","spatial_zones","spatial_visits"})
            db.delete(table,where,args);
    }
    void forgotten(String removed){
        if(removed==null||removed.equals(name))interrupt();
        if(removed==null)visits.clear();else visits.remove(removed);
        cache.clear();
    }
    void breakTrack(){
        zone=last=matched=0;epoch=-1;transform=ID;memory=null;crop=null;
        registration.clear();recent.clear();state=State.EMPTY;
    }
    void interrupt(){
        breakTrack();name="";keys.clear();draft.clear();cache.clear();frames=zones=0;visit=0;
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
        breakTrack();keys.clear();cache.clear();name=room;
        visit=visits.computeIfAbsent(room,ignored->create("spatial_visits"));
        try(var c=db.rawQuery("SELECT COUNT(*) FROM spatial_zones WHERE name=?",new String[]{name})){
            c.moveToFirst();zones=c.getInt(0);
        }
        try(var c=db.rawQuery("SELECT id,zone,visit,epoch,stamp,sketch FROM spatial_frames WHERE name=? ORDER BY id",new String[]{name})){
            frames=c.getCount();
            while(c.moveToNext())if(!c.isNull(5)){
                long[] bits=new long[16];ByteBuffer.wrap(c.getBlob(5)).asLongBuffer().get(bits);
                keys.add(new Index(c.getLong(0),c.getLong(1),c.getLong(2),c.getLong(3),c.getLong(4),bits));
            }
        }
        if(!draft.isEmpty()){
            // Same low priority queue as incoming frames. Assignment includes
            // the entire in-memory prefix, even after several stream changes.
            db.beginTransaction();
            try{
                for(var bytes:draft)record(MetricView.decode(bytes));
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            draft.clear();
        }
    }
    void offer(MetricView frame)throws IOException{
        if(frame==null)return;
        if(!recent.isEmpty()){
            var latest=recent.get(recent.size()-1);
            if(frame.generation()!=latest.generation()||frame.time()-latest.time()>2000*MS)recent.clear();
            else if(frame.time()<=latest.time())return;
        }
        for(int i=recent.size()-1;i>=0&&i>=recent.size()-3;i--)frame=frame.withParallax(recent.get(i));
        if(recent.size()>=3)recent.remove(0);recent.add(frame);
        if(name.isEmpty()){draft.add(frame.encode());return;}
        db.beginTransaction();
        try{record(frame);db.setTransactionSuccessful();}finally{db.endTransaction();}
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
        int n=Math.min(8,keys.size());int[] score=new int[n];Index[] top=new Index[n];
        for(var k:keys){
            if(k.visit==visit&&k.token==frame.generation()&&frame.time()-k.stamp<8_000*MS)continue;
            int common=0,total=0;
            for(int j=0;j<16;j++){
                common+=Long.bitCount(bits[j]&k.sketch[j]);total+=Long.bitCount(bits[j]|k.sketch[j]);
            }
            int q=4096*common/Math.max(1,total);
            if(q<=score[n-1])continue;
            int j=n-1;
            while(j>0&&score[j-1]<q){top[j]=top[j-1];score[j]=score[j-1];j--;}
            top[j]=k;score[j]=q;
        }
        var search=new RoomRegistration.Search(frame);
        for(var key:top){
            if(key==null)break;
            var old=read(key.id);
            search.consider(key.zone,key.id,old.frame,old.transform);
        }
        return search.best();
    }
    private boolean compatible(LiteGeometry.Crop next){
        return crop!=null&&next.desiredRotation()==crop.desiredRotation()&&
            Math.abs(next.x()-crop.x())<.0001&&Math.abs(next.y()-crop.y())<.0001&&
            Math.abs(next.tanX()-crop.tanX())<.0001&&Math.abs(next.tanY()-crop.tanY())<.0001;
    }
    private void record(MetricView frame)throws IOException{
        var eye=frame.camera().centre();long t=frame.time();
        if(epoch!=frame.generation()||last<=0||t<=last||t-last>2_000*MS||!compatible(frame.crop())){
            epoch=frame.generation();zone=matched=0;memory=null;transform=ID;registration.clear();crop=frame.crop();
        }
        last=t;
        long[] bits=frame.features().usable()?PlaceBook.sketch(frame.features()):null;
        var match=registration.confirm(frame,find(frame,bits));
        LoopClosure.Return delta=null;
        if(match!=null){
            var fit=match.fit();var alignment=fit.transform();
            if(match.root()!=zone){
                // First link to a previous coordinate system changes only
                // the archive transform. No camera motion is inferred.
                memory=load(match.root());zone=match.root();transform=alignment;matched=t;
            }else if(transform.near(alignment,eye,.32,.085)){
                Vectors shift=shift(transform,alignment,eye);
                delta=new LoopClosure.Return(t,shift.offset,shift.angle,fit.inliers(),fit.measured(),fit.rms());
                matched=t;
            }else{
                // A large discontinuity is not a camera correction.
                zone=matched=0;memory=null;registration.clear();match=null;
            }
        }
        if(zone==0){zone=create("spatial_zones");zones++;memory=new RoomMemory();transform=ID;}
        long wall=System.currentTimeMillis();
        boolean aligned=matched>0&&t-matched<=2200*MS&&frame.reliable();
        if(matched>0&&t-matched>2200*MS){
            // Preserve a separate fragment if the old alignment can no
            // longer be checked. Never corrupt an established room.
            zone=create("spatial_zones");zones++;matched=0;memory=new RoomMemory();transform=ID;
        }
        if(!memory.add(frame,transform,visit,wall)&&frame.reliable()){
            zone=create("spatial_zones");zones++;memory=new RoomMemory();transform=ID;matched=0;
            aligned=false;delta=null;registration.clear();memory.add(frame,transform,visit,wall);
        }
        if(!memory.changed.isEmpty())try(var w=db.compileStatement("INSERT OR REPLACE INTO spatial_cells VALUES(?,?,?,?)")){
            w.bindString(1,name);w.bindLong(2,zone);
            for(long k:memory.changed){
                w.bindLong(3,k);w.bindBlob(4,memory.cells.get(k).encode());w.execute();
            }
        }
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
            if(bits!=null)keys.add(new Index(id,zone,visit,epoch,t,bits));
        }
        var preview=aligned?memory.preview(t,transform.inverse(),eye,4.8,wall,visit):null;
        var fit=match==null?null:match.fit();
        state=new State(t,epoch,frames,zones,fit==null?0:fit.inliers(),fit==null?0:fit.rms(),aligned,preview,delta);
        if(SessionLog.enabled())SessionLog.event("lite.room3d","captureNs",t,"epoch",epoch,
            "shots",frames,"zones",zones,"rays",frame.samples().length,"located",frame.localized(),
            "uncertaintyM",frame.error(),"reliable",frame.reliable(),"aligned",aligned,"inliers",state.matches(),
            "rmsM",fit==null?null:fit.rms(),"cells",memory.cells.size(),"changed",memory.changed.size(),
            "predictions",preview==null?0:preview.dots().size(),"loopM",delta==null?null:delta.offset().length());
    }
    private record Vectors(Vec2 offset,double angle){}
    private static Vectors shift(Rigid prior,Rigid current,SceneTriangulation.V eye){
        var p=prior.inverse().apply(current.apply(eye));
        return new Vectors(new Vec2(p.x()-eye.x(),p.z()-eye.z()),prior.angle(current));
    }
    List<Zone> maps(String room){
        var out=new ArrayList<Zone>();
        try(var c=db.rawQuery("SELECT zone,COUNT(*) FROM spatial_frames WHERE name=? GROUP BY zone ORDER BY COUNT(*) DESC",new String[]{room})){
            while(c.moveToNext()){
                long id=c.getLong(0);var m=new RoomMemory();
                try(var cells=db.rawQuery("SELECT k,data FROM spatial_cells WHERE zone=? AND name=?",new String[]{Long.toString(id),room})){
                    while(cells.moveToNext())m.cells.put(cells.getLong(0),RoomMemory.Cell.read(cells.getBlob(1)));
                }
                out.add(new Zone(id,c.getInt(1),m.preview(0,ID,null,0,System.currentTimeMillis())));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
