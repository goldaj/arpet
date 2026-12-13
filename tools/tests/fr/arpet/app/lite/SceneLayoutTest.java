package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.Random;

/** The direct buffer is in model coordinates, with padding and a flipped Y
 * axis. Compare every output pixel to independent single-pixel reads. */
public final class SceneLayoutTest {
    private static final int N=SceneObjects.SIZE,K=SceneObjects.CLASSES;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static float norm(float z){return Math.min(1f,Math.max(-1f,z/127.5f-1f));}

    private static void verify(int w,int h,double aspect,boolean color){
        var crop=new LiteGeometry.Crop(1,1,.62*aspect,.62,0);
        byte[] grey=new byte[w*h],uv=color?new byte[w*h/8]:null;
        var rng=new Random(11011);
        rng.nextBytes(grey);
        if(uv!=null)rng.nextBytes(uv);
        var frame=new GroundFlow.Frame(w,h,grey,new float[16],crop,1.3,1,new Vec2(0,0),0,uv);
        var layout=SceneObjects.Layout.from(frame);
        var input=FloatBuffer.allocate(3*N*N);
        layout.encode(frame,input,new float[3*w*h],new float[input.capacity()]);
        check(input.position()==0,"input position");
        for(int j=0;j<N;j++)for(int i=0;i<N;i++){
            int u=i-layout.x0(),v=j-layout.y0(),offset=3*(j*N+i);
            if(u<0||u>=layout.nx()||v<0||v>=layout.ny()){
                for(int c=0;c<3;c++)check(input.get(offset+c)==0,"padding");
                continue;
            }
            float px=Math.max(0,Math.min(w-1,(u+.5f)*w/layout.nx()-.5f));
            float py=Math.max(0,Math.min(h-1,h-.5f-(v+.5f)*h/layout.ny()));
            int x=(int)px,y=(int)py;
            for(int c=0;c<3;c++){
                float a=component(frame,x,y,c),b=component(frame,Math.min(x+1,w-1),y,c);
                float d=component(frame,x,Math.min(y+1,h-1),c);
                float e=component(frame,Math.min(x+1,w-1),Math.min(y+1,h-1),c);
                float top=a+(px-x)*(b-a),bottom=d+(px-x)*(e-d);
                check(input.get(offset+c)==top+(py-y)*(bottom-top),"different model input");
            }
        }
        var logits=ByteBuffer.allocateDirect(N*N*K*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            int type=y<N/3?SceneObjects.CHAIR:x<N/2?SceneObjects.PERSON:0;
            for(int k=0;k<K;k++)logits.put((k==type?5f:0f)+rng.nextFloat()-.5f);
        }
        logits.position(13);
        var result=layout.decode(logits,new float[N*K]);
        check(logits.position()==13,"modified model buffer");
        byte[] labels=new byte[w*h],weights=new byte[w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int p=layout.index(x,y),best=0;
            for(int c=1;c<K;c++)if(logits.get(p+c)>logits.get(p+best))best=c;
            if(best==0)continue;
            double sum=0;
            for(int c=0;c<K;c++)sum+=Math.exp(logits.get(p+c)-logits.get(p+best));
            labels[y*w+x]=(byte)best;weights[y*w+x]=(byte)Math.round(255/sum);
        }
        var expected=SceneObjects.components(w,h,labels,weights);
        check(result.count(SceneObjects.PERSON)>0&&result.count(SceneObjects.CHAIR)>0,"test labels missing");
        check(Arrays.equals(result.groups(),expected.groups())&&Arrays.equals(result.weights(),expected.weights())
            &&result.objects().equals(expected.objects()),"class, confidence or bounds changed");
    }
    private static float component(GroundFlow.Frame f,int x,int y,int c){
        byte[] uv=f.chroma();
        int k=2*((y/4)*(f.width()/4)+x/4);
        int u=uv==null?0:(uv[k]&255)-128,v=uv==null?0:(uv[k+1]&255)-128;
        float l=f.at(x,y);
        return norm(c==0?l+1.402f*v:c==1?l-.344f*u-.714f*v:l+1.772f*u);
    }
    public static void main(String[] args){
        verify(128,192,.48,true);
        verify(256,144,1.60,true);
        verify(96,96,1,false);
        verify(88,240,.29,false);
        System.out.println("PASS segmentation input, direct rows, orientation, labels and confidence");
    }
}
