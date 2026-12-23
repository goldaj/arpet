package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Arrays;
import java.util.Random;

/** Only half the reference shirt is still visible. No reference depth
 * is needed here, just the projected pixels of a known source at 1.5 m. */
public final class PartialSilhouetteTest {
    private static final int W=128,H=192,SIZE=W*H;
    private static final long T=1_000_000_000L;
    private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static GroundFlow.Frame image(int seed,int dx,int cut,int delay,boolean recolour,boolean colour){
        byte[] grey=new byte[SIZE],uv=colour?new byte[SIZE/8]:null;
        Arrays.fill(grey,(byte)28);
        if(uv!=null)Arrays.fill(uv,(byte)128);
        var random=new Random(seed);
        for(int y=16;y<160;y++)for(int x=32;x<96;x++){
            int brightness=62+random.nextInt(160);
            if(y>=cut)continue;
            grey[y*W+x+dx]=(byte)brightness;
            if(uv!=null){
                int j=2*((y>>2)*(W>>2)+((x+dx)>>2));
                uv[j]=(byte)(recolour?128:166);uv[j+1]=(byte)(recolour?128:93);
            }
        }
        return new GroundFlow.Frame(W,H,grey,MotionFixture.orientation(0,.35,0),MotionFixture.CROP,
            1.3,T+delay*1_000_000L,new Vec2(0,0),0,uv);
    }
    private static DepthSweep.View view(GroundFlow.Frame image,SceneObjects.Mask mask){
        var pose=new AnchoredPose.Pose(new Vec2(0,0),1.3);
        return new DepthSweep.View(image,SceneTriangulation.Camera.from(image,pose),mask);
    }
    private static DepthMatte.Layer source(int seed){
        var classes=new byte[SIZE];var weights=new byte[SIZE];
        Arrays.fill(weights,(byte)247);
        var depth=new byte[SIZE];
        for(int y=16;y<160;y++)for(int x=32;x<96;x++){
            classes[y*W+x]=SceneObjects.PERSON;depth[y*W+x]=60;
        }
        var mask=SceneObjects.components(W,H,classes,weights);
        return new DepthMatte.Layer(view(image(seed,0,160,0,false,true),mask),
            depth,mask.groups(),mask.count(SceneObjects.PERSON),0,1);
    }
    private static DepthMatte.Frame render(DepthMatte matte,DepthMatte.Layer source,GroundFlow.Frame frame){
        return matte.project(source,view(frame,null).camera(),frame);
    }
    public static void main(String[] args){
        var matte=new DepthMatte(W,H);
        int matched=0;
        for(int seed=1;seed<=12;seed++){
            var source=source(seed);
            for(int dx:new int[]{-24,-20,20,24}){
                var partial=render(matte,source,image(seed,dx,88,155,false,true));
                require(partial!=null&&matte.partialCandidates()==1&&matte.partialBlocks()>10,
                    "visible section of shirt "+seed+" "+dx);
                require(partial.pixels()>2800&&matte.partialPixels()>=partial.pixels(),"substantial support");
                for(int p=0;p<SIZE;p++)if(partial.texture().get(2*p+1)!=0){
                    require(p%W>=32+dx&&p%W<96+dx&&p/W>=16&&p/W<88,"no extrapolated region");
                    require((partial.texture().get(2*p)&255)>60,"uncertainty margin");
                }
                matched++;
                require(render(matte,source,image(seed,dx,88,392,false,true))==null,"partial age");
                require(render(matte,source,image(seed,dx,88,155,false,false))==null,"partial needs colour");
                require(render(matte,source,image(seed+722,dx,88,155,false,true))==null,"unrelated material");
                require(render(matte,source,image(seed,dx,88,155,true,true))==null,"colour changed");
            }
            require(render(matte,source,image(seed,0,160,155,true,true))==null,"equal luma, other surface");
            require(render(matte,source,image(seed,0,0,155,false,true))==null,"left the frame");
            require(matte.partialPixels()==0&&matte.partialBlocks()==0,"no state retained");
            var strong=render(matte,source,image(seed,0,160,155,false,true));
            require(strong!=null&&strong.pixels()==64*144&&matte.partialCandidates()==0,"whole stationary shape");
        }
        System.out.println("Partial silhouettes matched "+matched+"/48, 216 negative checks");
    }
}
