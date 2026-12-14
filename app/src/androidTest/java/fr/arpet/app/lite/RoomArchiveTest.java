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
                    if(z==2&&j==0)assertEquals(2,folder.display(book).size());
                }
            }
            var overlay=folder.display(book);
            assertEquals(1,overlay.size());assertEquals(4,overlay.get(0).frames());
            assertEquals(2,overlay.get(0).map().stats().cells());
            assertEquals(2,new RoomArchive(sql).maps(book).size());
            assertTrue(folder.display("Ailleurs").isEmpty());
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
            for(var table:new String[]{"rooms","angles","spatial_visits","spatial_zones","spatial_frames","spatial_cells","spatial_exclusions"})
                try(var cursor=sql.rawQuery("SELECT count(*) FROM "+table,null)){
                    assertTrue(cursor.moveToFirst());assertEquals(table,0,cursor.getInt(0));
                }
        }
        SQLiteDatabase.deleteDatabase(db);
    }
}
