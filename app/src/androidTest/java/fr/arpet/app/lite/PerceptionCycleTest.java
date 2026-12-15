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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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

    @Test public void shallowFloorBeforeFirstProtectedView(){
        var crop=new LiteGeometry.Crop(1,1,.359,.723,90);
        var pose=new AnchoredPose.Pose(new Vec2(0,0),1.8);
        var random=new Random(381901);
        long[] cpu=new long[24],wall=new long[24];
        int measured=0,selected=0,limited=0;
        for(int i=0;i<cpu.length;i++){
            // Same textured ground under a change in exposure. The shallow
            // strip is too short to cover three rows of the regular grid.
            byte[] a=new byte[128*192],b=new byte[a.length];
            for(int j=0;j<a.length;j++){
                a[j]=(byte)(48+random.nextInt(128));
                b[j]=(byte)(a[j]+12);
            }
            double pitch=Math.toRadians(i%9);
            float[] v=new float[16];v[0]=v[15]=1;
            v[5]=v[10]=(float)Math.cos(pitch);v[6]=(float)Math.sin(pitch);v[9]=-v[6];
            v[13]=-1.8f*v[5];v[14]=-1.8f*v[6];
            var first=new GroundFlow.Frame(128,192,a,v,crop,1.8,1_000_000_000L,pose.horizontal());
            var second=new GroundFlow.Frame(128,192,b,v,crop,1.8,1_085_000_000L,pose.horizontal());
            var state=LocalWindow.advance(first,pose,null,null);
            assertNull(state.search(second,null,false,()->false));
            long start=System.nanoTime(),before=android.os.Debug.threadCpuTimeNanos();
            MatchTrace.start();
            var match=state.search(second,null,false,()->System.nanoTime()-start<55_000_000L);
            var trace=MatchTrace.finish();
            cpu[i]=(android.os.Debug.threadCpuTimeNanos()-before)/1000;
            wall[i]=(System.nanoTime()-start)/1000;
            if(trace.bandLimited()){
                assertNull(match);
                limited++;
                // Validate the same input outside the measured interval.
                MatchTrace.start();
                match=state.search(second,null,false,()->true);
                trace=MatchTrace.finish();
                assertFalse(trace.bandLimited());
            }
            if(match==null)continue;
            assertTrue(match.key().reference().band());
            assertTrue(trace.coarse()<14&&trace.band()>=14&&trace.band()<=32);
            assertTrue(LocalWindow.strong(match.fit()));
            assertTrue(match.fit().translation().length()<.005);
            assertEquals(1,match.fit().heightRatio(),.005);
            assertNull(LocalWindow.advance(second,pose,state,match).saved());
            measured++;selected+=trace.band();
        }
        Arrays.sort(cpu);Arrays.sort(wall);
        android.util.Log.i("ARPet-test","shallow="+measured+" limited="+limited+" selected="+selected+
            " cpuUs p50="+cpu[11]+" p95="+cpu[22]+" wallUs p50="+wall[11]+" p95="+wall[22]);
        assertTrue(measured>=20);
    }

    // A real vertical distance of 90 cm to a raised surface. Give the
    // optical solver only the standoff to the floor (1.80 m). The synthetic
    // accelerometer supplies no position, velocity, depth or camera height.
    private GroundFlow.Frame tabletop(long stamp,double position){
        int w=128,h=192;
        var crop=new LiteGeometry.Crop(.88,1,.359,.723,90);
        double angle=Math.toRadians(6),c=Math.cos(angle),s=Math.sin(angle);
        float[] v=new float[16];v[0]=1;v[5]=v[10]=(float)c;v[6]=(float)s;v[9]=(float)-s;
        v[13]=(float)(-1.80*c);v[14]=(float)(-1.80*s);v[15]=1;
        var bytes=new byte[w*h];
        for(int j=0;j<h;j++)for(int i=0;i<w;i++){
            double u=(2*(i+.5)/w-1)*crop.tanX(),t=(2*(j+.5)/h-1)*crop.tanY();
            double d=.90/Math.max(.09,s-c*t),x=position+u*d,z=(-c-s*t)*d;
            double signal=120+30*Math.sin(27*x-5*z)+19*Math.sin(8*x+19*z)+12*Math.sin(31*x-37*z);
            bytes[j*w+i]=(byte)Math.round(signal);
        }
        return new GroundFlow.Frame(w,h,bytes,v,crop,1.8,stamp,new Vec2(0,0));
    }
    @Test public void shallowMotionNeedsAnIndependentScale(){
        var track=new DirectFloor();
        var loop=new TrackingLoop();loop.reset(1.8);
        var silent=new TrackingLoop();silent.reset(1.8);
        int n=48;
        long[] cpu=new long[n],wall=new long[n];
        int measured=0,probes=0;double worst=0;
        for(int i=0;i<=n;i++){
            long stamp=2_000_000_000L+30_000_000L*i;
            for(int j=-2;j<=0;j++){
                loop.fusion.motion.sample(stamp+j*10_000_000L,.60,0);
                loop.vertical.sample(stamp+j*10_000_000L,9.80665);
            }
            double t=i*.03;
            var frame=tabletop(stamp,.22*t+.30*t*t);
            long start=System.nanoTime(),before=android.os.Debug.threadCpuTimeNanos();
            var optical=track.track(frame);
            var step=loop.directResult(stamp,optical,track.close(),track.probe());
            if(i==0)continue;
            cpu[i-1]=(android.os.Debug.threadCpuTimeNanos()-before)/1000;
            wall[i-1]=(System.nanoTime()-start)/1000;
            assertNull(optical);
            assertNull(silent.directResult(stamp,optical,track.close(),track.probe()));
            if(track.probe()!=null&&track.probe().confirmed())probes++;
            if(step!=null){
                assertEquals("metric",step.source());
                measured++;
                double dx=(.22+.60*(t-.015))*.03;
                worst=Math.max(worst,Math.hypot(step.motion().x()*1.8-dx,
                    Math.hypot(step.motion().z(),step.ratio()-1)*1.8));
            }
        }
        Arrays.sort(cpu);Arrays.sort(wall);
        android.util.Log.i("ARPet-test","metric="+measured+" probes="+probes+" worstMm="+worst*1000+
            " cpuUs p50="+cpu[23]+" p95="+cpu[45]+" wallUs p50="+wall[23]+" p95="+wall[45]);
        assertTrue(measured>=14);
        assertTrue(worst<.006);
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
                var span=result.timing();
                assertTrue("measurement interval includes dispatch",span.nextMeasurement()-time<=920_000_000L);
                android.util.Log.i("ARPet-test","wall step="+index+" points="+
                    result.points()+" geometry="+geometry(result)+" elapsedMs="+result.duration()/1_000_000
                    +" cpuMs="+span.cpu()/1_000_000+" stride="+span.stride()
                    +" inferenceMs="+span.inference()/1_000_000+" prepareMs="+span.prepare()/1_000_000
                    +" runMs="+span.run()/1_000_000+" decodeMs="+span.decode()/1_000_000
                    +" depthMs="+span.depth()/1_000_000+" surfacesMs="+span.finish()/1_000_000
                    +" lagMs="+span.startLag()/1_000_000+" intervalMs="+(span.nextMeasurement()-time)/1_000_000);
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

    private static final class BlockedDetector implements MaskWorker.Engine {
        final CountDownLatch started=new CountDownLatch(1),proceed=new CountDownLatch(1),
            closed=new CountDownLatch(1);
        volatile int calls;
        volatile long runner,disposer;
        @Override public SceneObjects.Mask detect(GroundFlow.Frame frame){
            calls++;runner=Thread.currentThread().getId();started.countDown();
            try{
                if(!proceed.await(30,TimeUnit.SECONDS))throw new IllegalStateException("blocked");
            }catch(InterruptedException stopped){throw new IllegalStateException(stopped);}
            int n=frame.width()*frame.height();
            return new SceneObjects.Mask(frame.width(),frame.height(),new byte[n],new byte[n],Collections.emptyList());
        }
        @Override public void close(){disposer=Thread.currentThread().getId();closed.countDown();}
    }

    @Test public void delayedLabelsNeverRewindTheMap() throws Exception {
        var engine=new BlockedDetector();
        var worker=new ScenePerception(isolated(),()->engine);
        try{
            worker.active(true);
            var first=sample(worker,0);
            assertTrue(engine.started.await(5,TimeUnit.SECONDS));
            assertNull(first.segmentation());
            sample(worker,1);
            sample(worker,2);
            var original=sample(worker,3);
            assertTrue(geometry(original)>100);
            assertTrue(original.stamp()-first.stamp()>2_500_000_000L);
            assertNull(original.segmentation());
            long wait=470-(SystemClock.elapsedRealtimeNanos()-original.stamp())/1_000_000;
            if(wait>0)SystemClock.sleep(wait);
            var stamp=offerWall(worker,3,true);
            long deadline=SystemClock.elapsedRealtime()+850;
            while(worker.rechecked()==null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(5);
            assertNotNull(worker.rechecked());
            assertEquals(stamp,worker.rechecked().view().camera().time());
            // A slow stereo pass can make this held frame old enough for
            // normal maintenance. Give it a chance to finish, then publish
            // one more measured frame before unblocking the first label.
            var measured=sample(worker,4);
            assertTrue(measured.stamp()>stamp);
            assertTrue(geometry(measured)>100);
            assertNull(measured.segmentation());
            assertEquals(1,engine.calls);
            engine.proceed.countDown();
            deadline=SystemClock.elapsedRealtime()+5000;
            while(!worker.current().loaded()&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(5);
            var latest=worker.current();
            assertTrue(latest.loaded());
            assertEquals(measured.stamp(),latest.stamp());
            assertSame(measured.model(),latest.model());
            assertSame(measured.geometry(),latest.geometry());
            assertNull(latest.segmentation()); // late by several seconds
            assertEquals(1,engine.calls);
        }finally{
            engine.proceed.countDown();worker.close();
        }
        assertTrue(engine.closed.await(5,TimeUnit.SECONDS));
        assertEquals(engine.runner,engine.disposer);
    }

    @Test public void delayedPersonWithdrawsOnlyTheOccupiedPixels() throws Exception {
        var gate=new BlockedDetector();
        var detector=new MaskWorker.Engine(){
            int n;
            @Override public SceneObjects.Mask detect(GroundFlow.Frame image){
                int w=image.width(),h=image.height();
                if(++n!=4)return new SceneObjects.Mask(w,h,new byte[w*h],new byte[w*h],Collections.emptyList());
                gate.detect(image);
                var classes=new byte[w*h];var weights=new byte[w*h];
                Arrays.fill(weights,(byte)249);
                for(int y=0;y<h;y++)Arrays.fill(classes,y*w+40,y*w+84,(byte)SceneObjects.PERSON);
                return SceneObjects.components(w,h,classes,weights);
            }
            @Override public void close(){gate.close();}
        };
        var worker=new ScenePerception(isolated(),()->detector);
        try{
            worker.active(true);
            sample(worker,0);sample(worker,1);sample(worker,2);
            var original=sample(worker,3);
            assertTrue(gate.started.await(5,TimeUnit.SECONDS));
            long wait=470-(SystemClock.elapsedRealtimeNanos()-original.stamp())/1_000_000;
            if(wait>0)SystemClock.sleep(wait);
            var first=offerWall(worker,3,true);
            long deadline=SystemClock.elapsedRealtime()+850;
            while(worker.rechecked()==null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(5);
            var before=worker.rechecked();
            assertNotNull(before);
            assertTrue(middle(before)>50);
            gate.proceed.countDown();
            deadline=SystemClock.elapsedRealtime()+5000;
            while((worker.current().segmentation()==null||
                    worker.current().segmentation().view().camera().time()!=original.stamp())
                    &&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(5);
            assertNotNull(worker.current().segmentation());
            assertEquals(original.stamp(),worker.current().segmentation().view().camera().time());
            assertNull(worker.rechecked());
            wait=470-(SystemClock.elapsedRealtimeNanos()-first)/1_000_000;
            if(wait>0)SystemClock.sleep(wait);
            offerWall(worker,3,true);
            deadline=SystemClock.elapsedRealtime()+850;
            while(worker.rechecked()==null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(5);
            var after=worker.rechecked();
            assertNotNull(after);
            assertEquals(0,middle(after));
            assertTrue(after.geometry()>50);
            assertTrue(middle(before)>50);
            android.util.Log.i("ARPet-test","delayedPerson centre="+middle(before)+"->"+middle(after)
                +" other="+after.geometry());
        }finally{gate.proceed.countDown();worker.close();}
    }
    private static int middle(DepthMatte.Layer layer){
        int n=0;
        for(int i=0;i<layer.distances().length;i++)
            if(i%128>=40&&i%128<84&&layer.distances()[i]!=0)n++;
        return n;
    }

    @Test public void pauseDiscardsPendingLabelsWithoutWaiting() throws Exception {
        var engine=new BlockedDetector();
        var worker=new ScenePerception(isolated(),()->engine);
        try{
            worker.active(true);
            offerWall(worker,0,false);
            assertTrue(engine.started.await(5,TimeUnit.SECONDS));
            worker.active(false);
            assertNull(worker.current());
            assertEquals(1,engine.closed.getCount());
            engine.proceed.countDown();
            assertTrue(engine.closed.await(5,TimeUnit.SECONDS));
            assertNull(worker.current());
            assertNull(worker.rechecked());
            assertEquals(engine.runner,engine.disposer);
        }finally{engine.proceed.countDown();worker.close();}
    }

    @Test public void sameCaptureDelayedLabelsKeepMeasuredPose() throws Exception {
        var engine=new BlockedDetector();
        var worker=new ScenePerception(isolated(),()->engine);
        try{
            worker.active(true);
            var pose=new AnchoredPose.Pose(new Vec2(.12,0),1.25);
            var source=LocalSegmenterTest.frame(null);
            new Random(7221).nextBytes(source.grey());
            var image=tick(source,SystemClock.elapsedRealtimeNanos());
            worker.offer(image,new AnchoredPose.Pose(new Vec2(0,0),1.25),Collections.emptyList(),false,true);
            worker.offer(image,pose,Collections.emptyList(),true,true);
            assertTrue(engine.started.await(5,TimeUnit.SECONDS));
            long deadline=SystemClock.elapsedRealtime()+5000;
            while(worker.current()==null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(5);
            var first=worker.current();
            assertNotNull(first);
            assertNull(first.segmentation());
            assertEquals(image.time(),first.model().time());
            engine.proceed.countDown();
            deadline=SystemClock.elapsedRealtime()+5000;
            while(worker.current().segmentation()==null&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(5);
            var latest=worker.current();
            assertNotNull(latest.segmentation());
            assertSame(first.model(),latest.model());
            assertSame(image,latest.segmentation().view().image());
            assertEquals(.12,latest.segmentation().view().camera().centre().x(),.00001);
            assertEquals(1,engine.calls);
        }finally{engine.proceed.countDown();worker.close();}
    }

    @Test public void persistentButForgettable()throws Exception{
        Context c=isolated();
        var shelf=new PlaceShelf(c);
        android.database.sqlite.SQLiteDatabase.deleteDatabase(new File(c.getNoBackupFilesDir(),"visits.db"));
        var original=LocalSegmenterTest.frame(null);
        new Random(733).nextBytes(original.grey());
        var pose=new AnchoredPose.Pose(new Vec2(0,0),1.25);
        try{
            // Write a legacy RC7 record and let AtomicFile restore its backup.
            var legacy=new PlaceBook();
            legacy.remember("Coin test",1);legacy.observe(PlacePrint.extract(original,null),2);
            var prior=new File(c.getNoBackupFilesDir(),"places.v1.bak");
            try(var out=new java.io.FileOutputStream(prior)){out.write(legacy.encode());}
            catch(java.io.IOException e){throw new AssertionError(e);}
            shelf.startVisit();
            assertEquals(1,shelf.summary().length);
            assertFalse(prior.exists());
            shelf.learn("coin test");
            long t=SystemClock.elapsedRealtimeNanos();
            for(int i=1;i<=2;i++){
                var f=tick(original,t+i*260_000_000L);
                shelf.observe(new DepthSweep.View(f,SceneTriangulation.Camera.from(f,pose),null));
            }
            assertArrayEquals(new PlaceBook.Info[]{new PlaceBook.Info("Coin test",1,2)},shelf.summary());
            shelf.discontinuity();
            assertEquals("Coin test",shelf.status().selected());
            var next=new PlaceShelf(c);
            next.startVisit();
            for(int i=3;i<=4;i++){
                var f=tick(original,t+i*260_000_000L);
                var r=next.observe(new DepthSweep.View(f,SceneTriangulation.Camera.from(f,pose),null));
                assertEquals(i==4,r.known());
                if(i==4)assertEquals(3,r.visits());
            }
            next.forget("Coin test");
            next.close();
            var reopened=new PlaceShelf(c);
            reopened.startVisit();
            assertEquals(0,reopened.summary().length);
            reopened.close();
        }finally{shelf.close();}
    }
}
