package fr.arpet.app.lite;

import android.util.Log;
import androidx.test.platform.app.InstrumentationRegistry;
import fr.arpet.core.Vec2;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Optional TUM RGB-D sequence in the test APK only. The reference depth
 * stream is read solely to score predictions, never by Lite. */
public final class WalkingSceneTest {
    private static final int W=128,H=192,SIZE=W*H;
    private static final class Scores {
        private int detected,usable,front,behind,middle,depths,missing,tooNear;
        private final int[] error=new int[1201];
        void add(double far,double actual){
            if(actual<.15){missing++;return;}
            depths++;
            if(far<actual-.15)tooNear++;
            error[Math.max(0,Math.min(error.length-1,600+(int)Math.round(100*(far-actual))))]++;
            if(actual<1.9){front++;if(far<2.)middle++;}
            if(actual>2.1&&far<2.)behind++;
        }
        int quantile(double q){
            int n=0;
            for(int i=0;i<error.length;i++)if((n+=error[i])>=depths*q)return i-600;
            return 600;
        }
        void report(String label){
            if(depths==0){
                Log.i("ARPet-test",label+" detected="+detected+" ranges="+usable+" pixels=0 absent="+missing);
                return;
            }
            Log.i("ARPet-test",String.format(Locale.ROOT,
                "%s detected=%d ranges=%d pixels=%d absent=%d error_cm p05=%d p50=%d p95=%d near=%d foreground=%d/%d false=%d",
                label,detected,usable,depths,missing,quantile(.05),quantile(.5),quantile(.95),tooNear,middle,front,behind));
        }
    }

    @Test public void walkers() throws Exception{
        var app=InstrumentationRegistry.getInstrumentation();
        var assets=app.getContext().getAssets();
        String archive=InstrumentationRegistry.getArguments().getString("sceneArchive","walk.apd");
        assertTrue(archive.matches("[a-z0-9_-]+[.]apd"));
        assumeTrue("TUM walking requis",Arrays.asList(assets.list("")).contains(archive));
        var people=new Scores();
        var furniture=new Scores();
        var sweep=new DepthSweep();
        var atlas=new SurfaceAtlas();
        int nPeople=0,nStatic=0,nDepth=0,nMeasured=0;
        boolean room="room".equals(InstrumentationRegistry.getArguments().getString("sceneKind"));
        int[] counts=new int[SceneObjects.CLASSES];
        var times=new ArrayList<Long>();
        var baseTimes=new ArrayList<Long>();
        int basePixels=0,baseFrames=0,limited=0;
        boolean export="true".equals(InstrumentationRegistry.getArguments().getString("walkDiagnostics"));
        String follow=InstrumentationRegistry.getArguments().getString("sceneFollow");
        if(follow!=null)assertTrue(follow.matches("[a-z0-9_-]+[.]apd"));
        try(var in=new DataInputStream(new BufferedInputStream(assets.open(archive)));
            var profile=follow==null?null:new ProjectionCost(assets.open(follow));
            var diagnostics=export?new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(
                new java.io.File(app.getTargetContext().getExternalFilesDir(null),"walkdiag.bin")))):null;
            var engine=new LocalSegmenter(app.getTargetContext().getAssets())){
            assertEquals(0x41504432,in.readInt());
            int count=in.readInt(),width=in.readInt();
            assertTrue(count>=15&&count<600);
            if(export){diagnostics.writeInt(0x41504d31);diagnostics.writeInt(count);}
            var crop=new LiteGeometry.Crop(1,1,width/1050.,480/1050.,0);
            for(int i=0;i<count;i++){
                long time=in.readLong();
                double x=in.readDouble(),height=in.readDouble(),z=in.readDouble();
                var pose=new AnchoredPose.Pose(new Vec2(x,z),height);
                float[] basis=new float[16];basis[15]=1;
                for(int row=0;row<3;row++)for(int k=0;k<3;k++)basis[row+4*k]=(float)in.readDouble();
                byte[] grey=new byte[SIZE],uv=new byte[SIZE/8];
                in.readFully(grey);in.readFully(uv);
                var frame=new GroundFlow.Frame(W,H,grey,basis,crop,height,time,pose.horizontal(),0,uv);
                long start=System.nanoTime();
                var mask=engine.detect(frame);
                times.add((System.nanoTime()-start)/1000000);
                var camera=SceneTriangulation.Camera.from(frame,pose);
                var view=new DepthSweep.View(frame,camera,mask);
                var stereo=sweep.measure(view);
                var contact=sweep.contacts();
                if(contact.elapsed()>0){
                    baseTimes.add(contact.elapsed()/1000);
                    basePixels+=contact.pixels();
                    if(contact.pixels()>0)baseFrames++;
                    if(contact.limited())limited++;
                    assertTrue(contact.rechecks()<=4800&&contact.tried()<=168);
                    assertEquals(time,contact.time());
                }
                var model=atlas.update(camera,stereo,Collections.emptyList());
                var ranges=ObjectRanges.solve(view,stereo,model);
                var layer=DepthMatte.build(view,stereo,ranges);
                if(profile!=null)profile.add(layer);
                if(stereo.checked()>0)nMeasured++;
                for(var s:mask.objects())counts[s.label()]++;
                if(diagnostics!=null){
                    byte[] labels=new byte[SIZE];
                    for(int j=0;j<SIZE;j++)labels[j]=(byte)mask.label(j%W,j/W);
                    diagnostics.writeLong(time);
                    diagnostics.writeInt(Arrays.hashCode(grey));
                    diagnostics.write(labels);
                    diagnostics.write(mask.weights());
                }
                if(mask.count(SceneObjects.PERSON)>0)nPeople++;
                if(layer.mobiles()>0)nDepth++;
                for(var b:model.blocks())if(SceneObjects.moving(b.label()))nStatic++;
                for(var r:ranges){
                    if(!SceneObjects.furniture(r.shape().label())&&r.shape().label()!=SceneObjects.PERSON)continue;
                    var stats=r.shape().label()==SceneObjects.PERSON?people:furniture;
                    stats.detected++;
                    if(r.usable())stats.usable++;
                }
                for(int p=0;p<SIZE;p++){
                    double actual=in.readUnsignedShort()/5000.;
                    if(mask.groups()[p]==0||layer.distances()[p]==0)continue;
                    int label=mask.label(p%W,p/W);
                    double far=(layer.distances()[p]&255)*DepthMatte.STEP;
                    if(label==SceneObjects.PERSON)people.add(far,actual);
                    else if(SceneObjects.furniture(label))furniture.add(far,actual);
                }
            }
            Collections.sort(times);
            Collections.sort(baseTimes);
            int measured=baseTimes.size();
            if(measured>0)Log.i("ARPet-test","contacts="+measured+" extended="+baseFrames+
                " pixels="+basePixels+" limited="+limited+" contactUs p50="+
                baseTimes.get(measured/2)+" p95="+baseTimes.get(19*measured/20));
            if(archive.equals("cabinet.apd"))assertTrue("missing cabinet contours",baseFrames>0);
            if(profile!=null)profile.report();
            if(room)Log.i("ARPet-test","room views="+nMeasured+" objects="+Arrays.toString(counts));
            Log.i("ARPet-test","scenes="+count+" framesWithPerson="+nPeople+
                " mobileMatte="+nDepth+" falseStatic="+nStatic+" inferenceMs p50="+times.get(count/2)+" p95="+times.get(19*count/20));
        }
        people.report("person");furniture.report("furniture");
        assertEquals(0,nStatic);
        if(room){
            assertTrue(nMeasured>0);
        }else{
            assertTrue(nPeople>0&&nDepth>0);
            assertTrue(people.depths>100);
        }
    }
}
