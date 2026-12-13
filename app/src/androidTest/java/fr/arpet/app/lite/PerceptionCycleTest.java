package fr.arpet.app.lite;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import fr.arpet.core.Vec2;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public final class PerceptionCycleTest {
    // Test storage is separate from the target app's places and preferences.
    private Context isolated(){
        var base=InstrumentationRegistry.getInstrumentation().getTargetContext();
        return new ContextWrapper(base){
            @Override public Context getApplicationContext(){return this;}
            @Override public File getNoBackupFilesDir(){return getDir("qa-places",Context.MODE_PRIVATE);}
            @Override public SharedPreferences getSharedPreferences(String name,int flags){
                return super.getSharedPreferences("qa-"+name,flags);
            }
        };
    }

    private GroundFlow.Frame tick(GroundFlow.Frame f,long time){
        return new GroundFlow.Frame(f.width(),f.height(),f.grey(),f.view(),f.crop(),1.25,time,
            new Vec2(0,0),0,f.chroma());
    }

    @Test public void secondReadKeepsCameraColourWithoutGl(){
        var grey=new byte[128*192];
        var chroma=new byte[128*192/8];
        var sample=new CameraLuma.Sample(8L,grey,1L,9L,100,null,chroma);
        float[] basis=new float[16];basis[0]=1;
        var crop=new LiteGeometry.Crop(1,1,.4,.7,0);
        var owner=new Vec2(0,0);
        var direct=sample.frame(basis,crop,1.3,18L,owner,0);
        var delayed=sample.frame(basis,crop,1.3,18L,owner,0);
        basis[0]=0;
        assertSame(grey,delayed.grey());
        assertSame(chroma,delayed.chroma());
        assertSame(direct.chroma(),delayed.chroma());
        assertEquals(18L,delayed.time());
        assertEquals(1f,delayed.view()[0],0f);
    }

    @Test public void cameraLifecycle() throws Exception {
        var assets=InstrumentationRegistry.getInstrumentation().getContext().getAssets();
        assumeTrue(Arrays.asList(assets.list("")).contains("chair.jpg"));
        var perception=new ScenePerception(isolated());
        var pose=new AnchoredPose.Pose(new Vec2(0,0),1.25);
        try(var in=assets.open("chair.jpg")){
            var bitmap=BitmapFactory.decodeStream(in);
            var f=LocalSegmenterTest.frame(bitmap);
            bitmap.recycle();
            long time=SystemClock.elapsedRealtimeNanos();
            perception.offer(tick(f,time),pose,Collections.emptyList(),false,false);
            assertNull(perception.current());
            perception.active(true);
            perception.offer(tick(f,time),pose,Collections.emptyList(),false,false);
            long deadline=SystemClock.elapsedRealtime()+12000;
            while(perception.current()==null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(10);
            var update=perception.current();
            assertNotNull(update);
            assertEquals(time,update.stamp());
            assertTrue(update.loaded());
            assertNotNull(update.segmentation());
            assertTrue(update.segmentation().matte().covered()>100);
            assertTrue(update.model().blocks().isEmpty()); // no baseline
            // A measured pose may arrive after its preview. A still camera
            // must not starve the next stereo baseline of its first key.
            long stamp=SystemClock.elapsedRealtimeNanos();
            var measured=tick(f,stamp);
            perception.offer(measured,pose,Collections.emptyList(),false,false);
            perception.offer(measured,pose,Collections.emptyList(),true,false);
            deadline=SystemClock.elapsedRealtime()+5000;
            while(perception.current().model().time()!=stamp&&SystemClock.elapsedRealtime()<deadline)
                SystemClock.sleep(10);
            assertEquals(stamp,perception.current().model().time());
            perception.reset();
            assertNull(perception.current());
            perception.offer(tick(f,SystemClock.elapsedRealtimeNanos()),pose,Collections.emptyList(),true,false);
            perception.active(false);
            SystemClock.sleep(150);
            assertNull(perception.current()); // a late result cannot resurrect a mask
        }finally{perception.close();}
    }

    // Pixel-identical wall at 1.6 m, viewed at known 12 cm intervals.
    // The true depth is never provided to the perception worker.
    private static long offerWall(ScenePerception worker,int index,boolean still){
        byte[] sheet=new byte[256*192],grey=new byte[128*192];
        new Random(72843).nextBytes(sheet);
        for(int y=0;y<192;y++)System.arraycopy(sheet,y*256+12*index,grey,y*128,128);
        var pose=new AnchoredPose.Pose(new Vec2(index*.12,0),1.25);
        var crop=new LiteGeometry.Crop(1,1,.4,.6,0);
        float[] basis=new float[16];basis[0]=basis[5]=basis[10]=basis[15]=1;
        var last=worker.current();
        // Wait for the worker's longest allowed throttle interval. Submitting
        // the same viewpoint repeatedly on a cold emulator can leave the
        // preceding duplicate in flight when the next position is offered.
        if(!still&&last!=null){
            long wait=940-(SystemClock.elapsedRealtimeNanos()-last.stamp())/1_000_000;
            if(wait>0)SystemClock.sleep(wait);
        }
        long time=SystemClock.elapsedRealtimeNanos();
        var view=new GroundFlow.Frame(128,192,grey,basis,crop,1.25,time,pose.horizontal());
        worker.offer(view,pose,Collections.emptyList(),!still,false,still);
        return time;
    }

    private static ScenePerception.Result sample(ScenePerception worker,int index){
        long time=offerWall(worker,index,false);
        long deadline=SystemClock.elapsedRealtime()+12000;
        while(SystemClock.elapsedRealtime()<deadline){
            var result=worker.current();
            if(result!=null&&result.stamp()>=time){
                assertEquals(time,result.stamp());
                android.util.Log.i("ARPet-test","wall step="+index+" points="+
                    result.points()+" geometry="+geometry(result)+" elapsedMs="+result.duration()/1_000_000);
                return result;
            }
            SystemClock.sleep(10);
        }
        throw new AssertionError("scene timeout "+index);
    }

    private static int geometry(ScenePerception.Result r){
        if(r.geometry()!=null)return r.geometry().geometry();
        return r.segmentation()!=null&&r.segmentation().view().camera().time()==r.stamp()?
            r.segmentation().matte().geometry():0;
    }

    @Test public void heldViewRechecksDepthWithoutRemapping(){
        var worker=new ScenePerception(isolated());
        try{
            worker.active(true);
            // Pay model initialisation before the timed sequence.
            sample(worker,0);
            ScenePerception.Result last=null;
            for(int i=1;i<=5;i++){
                last=sample(worker,i);
            }
            assertNotNull(last);
            // Up to one neighbourhood in eight on a cold CPU. Three
            // complete 2 x 2 neighbourhoods still need twelve samples.
            assertTrue("expected stereo",last.points()>=12);
            assertTrue("initial static depth",geometry(last)>100);
            long start=last.stamp(),stamp=start;
            for(int i=0;i<4;i++){
                long wait=470-(SystemClock.elapsedRealtimeNanos()-stamp)/1_000_000;
                if(wait>0)SystemClock.sleep(wait);
                stamp=offerWall(worker,5,true);
                long until=stamp+850_000_000L;
                while((worker.rechecked()==null||worker.rechecked().view().camera().time()<stamp)
                        &&SystemClock.elapsedRealtimeNanos()<until)SystemClock.sleep(5);
                var layer=worker.rechecked();
                assertNotNull("lost static depth at "+i,layer);
                assertEquals(stamp,layer.view().camera().time());
                assertTrue(layer.geometry()>100);
                assertEquals(0,layer.mobiles());
                var update=worker.current();
                if(update.stamp()>start)assertEquals(0,update.points());
                for(var p:update.model().cloud())assertTrue(p.seen()<=start);
                android.util.Log.i("ARPet-test","held="+i+" geometry="+layer.geometry()+
                    " delayMs="+(SystemClock.elapsedRealtimeNanos()-stamp)/1_000_000+
                    " ageMs="+(stamp-start)/1_000_000);
            }
            assertTrue("older than two normal masks",stamp-start>1_700_000_000L);
            worker.reset();
            assertNull(worker.rechecked());
            offerWall(worker,5,true);
            SystemClock.sleep(300);
            assertNull(worker.rechecked());
            var fresh=worker.current();
            if(fresh!=null){
                assertEquals(0,geometry(fresh));
                assertTrue(fresh.model().cloud().isEmpty());
            }
        }finally{worker.close();}
    }

    @Test public void persistentButForgettable(){
        Context c=isolated();
        var shelf=new PlaceShelf(c);
        shelf.open();
        if(shelf.summary().length>0)shelf.forget(null);
        var original=LocalSegmenterTest.frame(null);
        new Random(733).nextBytes(original.grey());
        var pose=new AnchoredPose.Pose(new Vec2(0,0),1.25);
        shelf.startVisit();
        try{
            shelf.learn("Coin test");
            long t=SystemClock.elapsedRealtimeNanos();
            for(int i=1;i<=2;i++){
                var f=tick(original,t+i*260_000_000L);
                shelf.observe(new DepthSweep.View(f,SceneTriangulation.Camera.from(f,pose),null));
            }
            assertArrayEquals(new PlaceBook.Info[]{new PlaceBook.Info("Coin test",1,1)},shelf.summary());
            File data=new File(c.getNoBackupFilesDir(),"places.v1");
            assertTrue(data.isFile()&&data.length()<1850);
            assertTrue(data.renameTo(new File(data.getPath()+".bak")));
            var next=new PlaceShelf(c);
            next.startVisit();
            assertTrue("atomic backup recovery",data.isFile());
            for(int i=3;i<=4;i++){
                var f=tick(original,t+i*260_000_000L);
                var r=next.observe(new DepthSweep.View(f,SceneTriangulation.Camera.from(f,pose),null));
                assertEquals(i==4,r.known());
                if(i==4)assertEquals(2,r.visits());
            }
            next.forget("Coin test");
            assertFalse(data.exists());
            var reopened=new PlaceShelf(c);
            reopened.startVisit();
            assertEquals(0,reopened.summary().length);
        }finally{if(shelf.summary().length>0)shelf.forget(null);}
    }
}
