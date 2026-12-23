package fr.arpet.app.lite;

import android.content.Context;
import android.content.ContextWrapper;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.io.File;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public final class RoomArchiveTest {
    private static final long MS=1_000_000L;
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.4,.6,0);
    private Context isolated(){
        return new ContextWrapper(InstrumentationRegistry.getInstrumentation().getTargetContext()){
            @Override public android.content.SharedPreferences getSharedPreferences(String name,int mode){
                return super.getSharedPreferences("qa-archive-"+name,mode);
            }
            @Override public File getNoBackupFilesDir(){return getDir("qa-archive",Context.MODE_PRIVATE);}
        };
    }
    @Test public void resumeLearningOutsideThePreviousRoom()throws Exception{
        var c=isolated();
        var file=new File(c.getNoBackupFilesDir(),"learning.v1");
        var data=new android.util.AtomicFile(file);data.delete();
        try{
            var first=new LearningStore(c);
            first.startSession();
            first.mark(true,(name,pairs)->assertEquals("lite.learningClip",name));
            for(var k:SessionLearning.Task.values()){
                var q=first.model.predict(k,.55,0,1,0,0,0,0,0,0);
                assertTrue(first.model.observe(q,true));
            }
            first.enable(false);first.enable(true);first.checkpoint(true);
            expectSaved(first,data);
            var clips=new java.util.HashSet<String>();
            first.mark(false,(name,pairs)->{
                var row=new java.util.HashMap<String,Object>();
                for(int i=0;i<pairs.length;i+=2)row.put((String)pairs[i],pairs[i+1]);
                clips.add(row.get("task").toString());
                assertEquals(1L,row.get("outcomes"));
                assertEquals(.45*.45,(Double)row.get("usedBrier"),1e-8);
                assertEquals(row.get("baseBrier"),row.get("usedBrier"));
            });
            assertEquals(4,clips.size());
            var next=new LearningStore(c);next.startSession();
            assertEquals(2,next.model.sessions());
            for(var k:SessionLearning.Task.values())assertEquals(1,next.model.score(k).examples());
            next.forget();
            expectSaved(next,data);
            var cleared=new LearningStore(c);
            assertEquals(0,cleared.model.sessions());
            for(var k:SessionLearning.Task.values())assertEquals(0,cleared.model.score(k).examples());
        }finally{data.delete();}
    }
    private static void expectSaved(LearningStore store,android.util.AtomicFile file)throws Exception{
        byte[] expected=store.model.encode();
        for(int i=0;i<200;i++){
            if(store.persisted()&&file.getBaseFile().isFile()&&java.util.Arrays.equals(expected,file.readFully()))return;
            Thread.sleep(10);
        }
        fail("État non sauvegardé");
    }
    private MetricView sample(long generation,int index){
        var camera=new Camera((1200+index*400)*MS,new V((index%5)*.24,1.4,0),
            new V(1,0,0),new V(0,1,0),new V(0,0,-1),63.5,95.5,160,160);
        var rng=new Random(8);var points=new PlacePrint.Feature[32];double[] depths=new double[32];
        var samples=new MetricView.Sample[32];
        for(int i=0;i<32;i++){
            int u=20+i%6*16,v=19+i/6*20;
            points[i]=new PlacePrint.Feature(u,v,rng.nextLong(),rng.nextLong());
            depths[i]=1+.045*i;
            samples[i]=new MetricView.Sample(camera.centre().plus(camera.ray(u,v).times(depths[i])),0,.98);
        }
        return new MetricView(generation,camera,CROP,.04,new PlacePrint.Signature(points),depths,samples);
    }
    private MetricView distinct(int pass,int index){
        var m=sample(pass,index);var rng=new Random(42+index);
        var p=m.features().points();
        for(int i=0;i<p.length;i++)p[i]=new PlacePrint.Feature(p[i].x(),p[i].y(),rng.nextLong(),rng.nextLong());
        return m;
    }
    @Test public void delayedWallVisibleFromTheArchiveWriter()throws Exception{
        var c=isolated();
        var shelf=new PlaceShelf(c);
        String label="Mur test";
        try{
            var init=new java.util.concurrent.CountDownLatch(1);
            shelf.schedule(()->{shelf.startVisit();shelf.forget(label);shelf.learn(label);init.countDown();});
            assertTrue(init.await(15,java.util.concurrent.TimeUnit.SECONDS));
            var random=new Random(72843);byte[] sheet=new byte[256*192];random.nextBytes(sheet);
            long start=android.os.SystemClock.elapsedRealtimeNanos()-500*MS;
            // Each of these main passes is deliberately empty. Only
            // the asynchronous worker has access to a stereo comparison.
            for(int i=0;i<4;i++){
                var grey=new byte[128*192];
                for(int y=0;y<192;y++)System.arraycopy(sheet,y*256+12*i,grey,128*y,128);
                float[] basis=new float[16];basis[0]=basis[5]=basis[10]=basis[15]=1;
                long stamp=start+i*160*MS;
                var frame=new GroundFlow.Frame(128,192,grey,basis,CROP,1.25,stamp,new fr.arpet.core.Vec2(.12*i,0));
                var camera=new Camera(stamp,new V(.12*i,1.25,0),new V(1,0,0),new V(0,1,0),new V(0,0,-1),64,96,160,160);
                var view=new DepthSweep.View(frame,camera,null);
                shelf.metric(1,view,new DepthSweep.Result(java.util.Collections.emptyList(),0,0,0,-1),
                    java.util.Collections.emptyList(),null,true);
            }
            long deadline=android.os.SystemClock.elapsedRealtime()+15000;
            var correct=0;
            while(correct==0&&android.os.SystemClock.elapsedRealtime()<deadline){
                android.os.SystemClock.sleep(175);
                var result=new java.util.concurrent.CompletableFuture<RoomAtlas.Plan>();
                shelf.plan(label,null,result::complete);
                var plan=result.get(10,java.util.concurrent.TimeUnit.SECONDS);
                assertNotNull(plan);assertEquals(4,plan.frames());
                for(var p:plan.map().dots())if(p.later()&&Math.abs(p.point().z()+1.6)<.12)correct++;
            }
            assertTrue("worker must archive measured depth",correct>4);
            android.util.Log.i("ARPet-test","writer measured "+correct+" additional points within 12 cm");
        }finally{
            var end=new java.util.concurrent.CountDownLatch(1);
            shelf.schedule(()->shelf.forget(label));shelf.close();shelf.schedule(end::countDown);
            assertTrue(end.await(15,java.util.concurrent.TimeUnit.SECONDS));
        }
    }

    @Test public void delayedRaysStayWithTheirOriginalVisit()throws Exception{
        try(var sql=SQLiteDatabase.create(null)){
            var folder=new RoomArchive(sql);
            folder.startVisit();
            byte[] data={58,72,5,0,0,(byte)244};
            var first=distinct(1,0);
            var pending=folder.offer(first,false);
            assertTrue(folder.detail(pending,data));
            var later=folder.offer(distinct(1,1),false);
            folder.select("Essai");
            assertEquals(1,folder.display("Essai").map().dots().stream().filter(RoomMemory.Dot::later).count());
            var original=folder.status();
            assertTrue(folder.detail(later,data));
            assertFalse(folder.detail(later,data));
            assertEquals(original,folder.status());
            assertEquals(2,new RoomArchive(sql).display("Essai").map().dots().stream().filter(RoomMemory.Dot::later).count());
            try(var c=sql.rawQuery("SELECT data FROM spatial_frames ORDER BY id",null)){
                assertTrue(c.moveToFirst());
                assertArrayEquals(first.encode(),c.getBlob(0));
            }
            var other=folder.offer(distinct(1,2),false);
            folder.select("Jardin");
            assertTrue(folder.detail(other,data));
            assertFalse(folder.display("Jardin").hasShape());
            var stale=folder.offer(distinct(2,0),false);
            RoomArchive.forget(sql,"name=?",new String[]{"Jardin"});
            folder.forgotten("Jardin");folder.select("Jardin");
            folder.offer(distinct(2,0));
            assertFalse(folder.detail(stale,data));
            try(var c=sql.rawQuery("SELECT count(*) FROM spatial_later",null)){
                assertTrue(c.moveToFirst());assertEquals(3,c.getInt(0));
            }
            RoomArchive.forget(sql,"name=?",new String[]{"Essai"});
            try(var c=sql.rawQuery("SELECT count(*) FROM spatial_later",null)){
                assertTrue(c.moveToFirst());assertEquals(0,c.getInt(0));
            }
        }
    }
    @Test public void emptyPrefixAndOldViews()throws Exception{
        try(var sql=SQLiteDatabase.create(null)){
            var folder=new RoomArchive(sql);folder.startVisit();folder.select("Essai");
            var first=distinct(1,0);
            folder.offer(new MetricView(1,first.camera(),CROP,.137,first.features(),new double[32],new MetricView.Sample[0]));
            assertEquals(1,folder.status().stored());assertEquals(0,folder.status().zones());
            folder.offer(distinct(1,1));
            assertEquals(1,folder.status().zones());assertEquals(2,folder.maps("Essai").get(0).frames());
            var bytes=first.encode();
            bytes[3]--;
            var legacy=MetricView.decode(java.util.Arrays.copyOf(bytes,bytes.length-1));
            assertEquals(0,legacy.triangulated());assertEquals(first.samples().length,legacy.samples().length);
        }
    }
    @Test public void measuredEdgeBeforeAnySurfaceIsKept()throws Exception{
        try(var sql=SQLiteDatabase.create(null)){
            var folder=new RoomArchive(sql);
            var m=distinct(7,2);
            var edge=new RoomEdge(3,new V(0,.6,-1.2),new V(.6,.6,-1.2),104);
            var first=new MetricView(7,m.camera(),CROP,.137,m.features(),new double[32],
                new MetricView.Sample[0],0,java.util.List.of(edge));
            folder.startVisit();folder.select("Essai");folder.offer(first);
            var plan=folder.display("Essai");
            assertEquals(1,plan.frames());assertEquals(1,plan.edges().size());
            assertEquals(0,plan.empty());assertEquals(1,plan.situated());
            assertEquals(0,folder.status().zones());
            folder.offer(distinct(7,3));
            plan=folder.display("Essai");
            assertEquals(2,plan.frames());assertEquals(1,plan.edges().size());
            assertFalse(plan.pending());assertFalse(plan.map().dots().isEmpty());
        }
    }
    @Test public void foregroundMosaicPreservesSources()throws Exception{
        try(var sql=SQLiteDatabase.create(null)){
            var folder=new RoomArchive(sql);
            // Two old submaps sharing two views. A single one is not enough.
            var book="Essai";
            for(int z=1;z<=2;z++){
                sql.execSQL("INSERT INTO spatial_zones(id,name) VALUES(?,?)",new Object[]{z,book});
                var cell=new RoomMemory.Cell(new V(.4*z,.6,-1.2));
                sql.execSQL("INSERT INTO spatial_cells VALUES(?,?,?,?)",new Object[]{book,z,RoomMemory.key(cell.p),cell.encode()});
                for(int j=0;j<2;j++){
                    var m=distinct(z,j);
                    var b=java.nio.ByteBuffer.allocate(128);b.asLongBuffer().put(PlaceBook.sketch(m.features()));
                    sql.execSQL("INSERT INTO spatial_frames(name,zone,visit,epoch,stamp,sketch,data,co,si,x,z) VALUES(?,?,?,?,?,?,?,1,0,0,0)",
                        new Object[]{book,z,z,z,m.time(),b.array(),m.encode()});
                    if(z==2&&j==0){
                        var plan=folder.display(book);
                        assertEquals(3,plan.frames());assertEquals(1,plan.waitingPoints());
                        assertEquals(1,plan.map().stats().cells());
                        assertTrue(folder.edit(book,new RoomAtlas.Edit(0,
                            plan.draft().place(new RoomRegistration.Rigid(1,0,1.3,1.1)))));
                        assertEquals(1,folder.display(book).manual());
                    }
                }
            }
            var overlay=folder.display(book);
            assertEquals(0,overlay.manual());assertEquals(2,overlay.visits());assertEquals(4,overlay.frames());
            assertEquals(4,overlay.situated());assertFalse(overlay.pending());
            assertEquals(2,overlay.map().stats().cells());
            assertEquals(2,new RoomArchive(sql).maps(book).size());
            assertFalse(folder.display("Ailleurs").hasShape());
        }
    }
    @Test public void historicDepthGapsShareOneRoomAndNeverAnotherName()throws Exception{
        try(var sql=SQLiteDatabase.create(null)){
            var folder=new RoomArchive(sql);
            // One origin, many interruptions of stereo. No visual match
            // and no new capture are required for reading old observations.
            for(int i=1;i<=14;i++){
                String name=i==14?"Jardin":"Essai";
                sql.execSQL("INSERT INTO spatial_zones(id,name) VALUES(?,?)",new Object[]{i,name});
                var cell=new RoomMemory.Cell(new V(.23*i,.6,-1.2));
                sql.execSQL("INSERT INTO spatial_cells VALUES(?,?,?,?)",new Object[]{name,i,RoomMemory.key(cell.p),cell.encode()});
                var m=distinct(7,i*10);
                var noDepth=new MetricView(7,m.camera(),CROP,.137,m.features(),new double[32],new MetricView.Sample[0]);
                sql.execSQL("INSERT INTO spatial_frames(name,zone,visit,epoch,stamp,sketch,data,co,si,x,z) VALUES(?,?,?,?,?,NULL,?,1,0,0,0)",
                    new Object[]{name,i,1,7,m.time(),noDepth.encode()});
            }
            var plan=folder.display("Essai");
            assertEquals(13,plan.frames());assertEquals(12,plan.shared());
            assertEquals(13,plan.situated());assertEquals(13,plan.map().dots().size());
            assertEquals(0,plan.waitingPoints());assertEquals(1,plan.visits());
            assertEquals(1,folder.display("Jardin").map().dots().size());
            assertEquals(13,new RoomArchive(sql).maps("Essai").size());
            assertEquals(RoomArchive.State.EMPTY,folder.status());
            RoomArchive.forget(sql,"name=?",new String[]{"Essai"});
            assertFalse(folder.display("Essai").hasShape());assertTrue(folder.display("Jardin").hasShape());
        }
    }
    @Test public void optionalDrawingPlacementSurvivesReopeningAndCanBeUndone()throws Exception{
        try(var sql=SQLiteDatabase.create(null)){
            var folder=new RoomArchive(sql);
            for(int i=1;i<=3;i++){
                var name=i==3?"Autre":"Essai";
                sql.execSQL("INSERT INTO spatial_zones(id,name) VALUES(?,?)",new Object[]{i,name});
                var cell=new RoomMemory.Cell(new V(.4*i,.6,-1.2));
                sql.execSQL("INSERT INTO spatial_cells VALUES(?,?,?,?)",new Object[]{name,i,RoomMemory.key(cell.p),cell.encode()});
                var m=distinct(i,i+20);
                var pose=i==2?new RoomRegistration.Rigid(0,1,.4,.3):RoomRegistration.Rigid.ID;
                sql.execSQL("INSERT INTO spatial_frames(name,zone,visit,epoch,stamp,sketch,data,co,si,x,z) VALUES(?,?,?,?,?,NULL,?,?,?,?,?)",
                    new Object[]{name,i,i,i,m.time(),m.encode(),pose.cos(),pose.sin(),pose.dx(),pose.dz()});
            }
            var plan=folder.display("Essai");assertTrue(plan.pending());assertNotNull(plan.draft());
            var move=new RoomRegistration.Rigid(0,-1,.4,-.8);
            var pin=plan.draft().place(move);
            var e=new RoomAtlas.Edit(0,pin);
            assertFalse(folder.edit("Autre",e));
            assertFalse(folder.edit("Essai",new RoomAtlas.Edit(0,new RoomAtlas.Pin(3,pin.fixed(),move))));
            assertTrue(folder.edit("Essai",e));assertFalse(folder.edit("Essai",e));
            var reader=new RoomArchive(sql);
            var fixed=reader.display("Essai");
            assertEquals(2,fixed.visits());assertEquals(1,fixed.manual());assertFalse(fixed.pending());
            assertEquals(2,fixed.map().dots().size());assertNull(fixed.draft());
            var expected=move.apply(plan.draft().map().dots().get(0).point());
            assertTrue(fixed.map().dots().stream().anyMatch(d->d.point().minus(expected).norm()<1e-5));
            assertEquals(2,reader.maps("Essai").size());assertEquals(RoomArchive.State.EMPTY,folder.status());
            assertTrue(reader.edit("Essai",new RoomAtlas.Edit(fixed.latestEdit(),null)));
            assertTrue(reader.display("Essai").pending());assertTrue(reader.edit("Essai",e));
            RoomArchive.forget(sql,"name=?",new String[]{"Essai"});
            assertEquals(0,reader.display("Essai").latestEdit());assertTrue(reader.display("Autre").hasShape());
        }
    }
    @Test public void pairAndRecoverPrefix()throws Exception{
        try(var sql=SQLiteDatabase.create(null)){
            var folder=new RoomArchive(sql);
            folder.startVisit();folder.select("Essai");
            folder.offer(distinct(1,0));folder.offer(distinct(1,1));
            folder.startVisit();folder.select("Essai");
            folder.offer(distinct(2,0));
            assertFalse(folder.status().aligned());assertEquals(2,folder.status().zones());
            folder.offer(distinct(2,1));
            assertTrue(folder.status().aligned());
            var zones=folder.maps("Essai");
            assertEquals(1,zones.size());
            assertEquals(4,zones.get(0).frames());
            var restarted=new RoomArchive(sql);
            restarted.select("Essai");assertEquals(4,restarted.maps("Essai").get(0).frames());
        }
    }
    @Test public void migrateDraftRestartAndForget()throws Exception{
        var c=isolated();File db=new File(c.getNoBackupFilesDir(),"visits.db");
        SQLiteDatabase.deleteDatabase(db);
        // Actual RC8 schema without any spatial tables.
        try(var sql=SQLiteDatabase.openOrCreateDatabase(db,null)){
            sql.execSQL("CREATE TABLE rooms(name TEXT PRIMARY KEY, visits INTEGER NOT NULL)");
            sql.execSQL("CREATE TABLE angles(name TEXT,idx INTEGER,print BLOB NOT NULL,PRIMARY KEY(name,idx))");
            sql.execSQL("CREATE TABLE imports(id TEXT PRIMARY KEY)");
            sql.execSQL("INSERT INTO imports VALUES('legacy')");
            sql.execSQL("INSERT INTO rooms VALUES('Essai',4)");
            sql.execSQL("INSERT INTO angles VALUES('Essai',0,?)",new Object[]{new PlaceBook.View(sample(1,0).features()).bytes()});
        }
        try(var v=new PlaceVault(c)){
            var book=v.open();
            assertEquals(1,book.views());assertTrue(v.archive.maps("Essai").isEmpty());
            for(int i=0;i<35;i++)v.archive.offer(sample(1,i));
            assertEquals(35,v.archive.drafts());assertTrue(v.archive.maps("Essai").isEmpty());
            assertTrue(book.remember("  essai ",15_000*MS));
            v.commit(book,null);v.archive.select(book.selection());
            assertEquals(35,v.archive.status().stored());assertEquals(0,v.archive.drafts());
            assertFalse(book.observe(sample(3,0).features(),16_000*MS).known());
            assertTrue(book.observe(sample(3,0).features(),16_300*MS).known());
        }
        try(var v=new PlaceVault(c)){
            var book=v.open();assertEquals(1,book.views());var zones=v.archive.maps("Essai");
            int count=0;for(var z:zones)count+=z.frames();
            assertEquals(35,count);assertFalse(zones.get(0).map().dots().isEmpty());
            v.archive.select("Essai");v.archive.offer(sample(2,0));v.archive.offer(sample(2,1));
            assertEquals(37,v.archive.status().stored());
            v.forget("Essai");assertTrue(v.archive.maps("Essai").isEmpty());
        }
        try(var sql=SQLiteDatabase.openOrCreateDatabase(db,null)){
            for(var table:new String[]{"rooms","angles","spatial_visits","spatial_zones","spatial_frames","spatial_cells","spatial_exclusions","spatial_axes","room_layout"})
                try(var cursor=sql.rawQuery("SELECT count(*) FROM "+table,null)){
                    assertTrue(cursor.moveToFirst());assertEquals(table,0,cursor.getInt(0));
                }
        }
        SQLiteDatabase.deleteDatabase(db);
    }
}
