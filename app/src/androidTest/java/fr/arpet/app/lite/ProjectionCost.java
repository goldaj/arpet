package fr.arpet.app.lite;

import android.os.Debug;
import android.util.Log;
import fr.arpet.core.Vec2;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import static org.junit.Assert.*;

/** Measure CPU time of the actual depth projection on a later capture from
 * a second sampling of the same public sequence. Skip its reference depth. */
final class ProjectionCost implements AutoCloseable {
    private static final long MS=1_000_000L;
    private static final int W=128,H=192,SIZE=W*H;
    private final DataInputStream frames;
    private final LiteGeometry.Crop crop;
    private final DepthMatte matte=new DepthMatte(W,H);
    private final ArrayList<Long> cpu=new ArrayList<>(),elapsed=new ArrayList<>();
    private int remaining,active,candidates,blocks;
    private long age,pixels;
    ProjectionCost(InputStream fixture) throws IOException {
        frames=new DataInputStream(new BufferedInputStream(fixture));
        assertEquals(0x41504432,frames.readInt());
        remaining=frames.readInt();
        assertTrue(remaining>0&&remaining<3600);
        crop=new LiteGeometry.Crop(1,1,frames.readInt()/1050.,480/1050.,0);
    }
    void add(DepthMatte.Layer layer) throws IOException {
        if(layer.mobiles()==0)return;
        long source=layer.view().camera().time();
        while(remaining>0){
            remaining--;
            long time=frames.readLong(),delta=time-source;
            double x=frames.readDouble(),height=frames.readDouble(),z=frames.readDouble();
            var pose=new AnchoredPose.Pose(new Vec2(x,z),height);
            float[] basis=new float[16];basis[15]=1;
            for(int row=0;row<3;row++)for(int k=0;k<3;k++)basis[row+4*k]=(float)frames.readDouble();
            byte[] grey=new byte[SIZE],uv=new byte[SIZE/8];
            frames.readFully(grey);frames.readFully(uv);
            int skip=2*SIZE;
            while(skip>0){
                int n=frames.skipBytes(skip);
                if(n==0)throw new IOException("Incomplete reference");
                skip-=n;
            }
            if(delta<110*MS)continue;
            if(delta>200*MS)return;
            var frame=new GroundFlow.Frame(W,H,grey,basis,crop,height,time,pose.horizontal(),0,uv);
            var camera=SceneTriangulation.Camera.from(frame,pose);
            assertNotNull(camera);
            assertEquals(layer.view().image().crop(),crop);
            long start=System.nanoTime(),before=Debug.threadCpuTimeNanos();
            var projection=matte.project(layer,camera,frame);
            long used=Debug.threadCpuTimeNanos()-before;
            elapsed.add(System.nanoTime()-start);cpu.add(used);
            if(projection!=null)active++;
            candidates+=matte.partialCandidates();blocks+=matte.partialBlocks();pixels+=matte.partialPixels();
            age+=delta;
            break;
        }
    }
    void report(){
        int n=cpu.size();
        assertTrue(n>0);
        Collections.sort(cpu);Collections.sort(elapsed);
        Log.i("ARPet-test",String.format(Locale.ROOT,
            "projection frames=%d active=%d ageMs=%.1f candidates=%d blocks=%d samples=%d "+
            "cpuMs p50=%.2f p95=%.2f wallMs p50=%.2f p95=%.2f",n,active,age/(n*1e6),candidates,blocks,pixels,
            cpu.get(n/2)/1e6,cpu.get(19*n/20)/1e6,elapsed.get(n/2)/1e6,elapsed.get(19*n/20)/1e6));
    }
    @Override public void close() throws IOException {frames.close();}
}
