package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.Random;

/** Real pixel matching on controlled synthetic image pairs, plus correction contracts. */
public final class VisualOdometryTest {
    private static final int W=128,H=192;
    private static final double HEIGHT=1.25;
    private static final Vec2 ORIGIN=new Vec2(0,0);
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.62,.82,90);
    private static final long MS=1_000_000L;
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    private static void near(double a,double b,double tolerance){check(Math.abs(a-b)<=tolerance,"Expected "+b+", got "+a);}
    private static float[] view(float[] rotation){
        float[] v=new float[16];LiteGeometry.view(rotation,0,ORIGIN,HEIGHT,v);return v;
    }
    private static float[] down(){return view(new float[]{1,0,0,0,1,0,0,0,1});}
    private static byte[] texture(){
        byte[] image=new byte[W*H];new Random(1928).nextBytes(image);return image;
    }
    private static byte[] shift(byte[] original,int dx,int dy){
        byte[] out=new byte[original.length];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int sx=x-dx,sy=y-dy;
            if(sx>=0&&sx<W&&sy>=0&&sy<H)out[y*W+x]=original[sy*W+sx];
        }
        return out;
    }
    private static GroundFlow.Frame f(byte[] image,float[] view,long time,Vec2 steps){
        return new GroundFlow.Frame(W,H,image,view,CROP,HEIGHT,time,steps);
    }
    public static void main(String[] args){
        byte[] texture=texture();float[] v=down();
        var a=f(texture,v,1000*MS,ORIGIN);
        Vec2 p=GroundFlow.ground(a,23,71);
        check(p!=null,"ground projection unavailable");var pixel=GroundFlow.project(a,p);
        near(pixel.x(),23,.0001);near(pixel.y(),71,.0001);
        System.out.println("PASS ground projection round trip");
        var b=f(shift(texture,-7,4),v,1160*MS,new Vec2(.14,0));
        var result=GroundFlow.estimate(a,b);
        check(result.reliable(),"translated texture not tracked: "+result.matches());
        double dx=7*2*CROP.tanX()*HEIGHT/W;
        double dz=4*2*CROP.tanY()*HEIGHT/H;
        near(result.delta().x(),dx,.025);near(result.delta().z(),dz,.025);
        System.out.printf("PASS translated image: %d inliers, delta %.3f %.3f m%n",result.inliers(),result.delta().x(),result.delta().z());
        result=GroundFlow.estimate(a,f(texture,v,1160*MS,new Vec2(.15,0)));
        check(result.reliable(),"stationary image not tracked");
        near(result.delta().length(),0,.012);
        System.out.println("PASS stationary visual evidence rejects false step motion");
        byte[] blank=new byte[W*H];
        check(!GroundFlow.estimate(f(blank,v,1000*MS,ORIGIN),f(blank,v,1160*MS,ORIGIN)).reliable(),"textureless frame accepted");
        byte[] unrelated=new byte[W*H];new Random(51).nextBytes(unrelated);
        check(!GroundFlow.estimate(a,f(unrelated,v,1160*MS,ORIGIN)).reliable(),"unrelated frame accepted");
        check(!GroundFlow.estimate(a,f(texture,v,3000*MS,ORIGIN)).reliable(),"stale pair accepted");
        System.out.println("PASS reject blank, unrelated and stale frames");
        byte[] outliers=shift(texture,-7,4);Random noise=new Random(91);
        for(int y=0;y<40;y++)for(int x=0;x<36;x++)outliers[y*W+x]=(byte)noise.nextInt(256);
        result=GroundFlow.estimate(a,f(outliers,v,1160*MS,ORIGIN));
        check(result.reliable(),"small moving object should not defeat floor consensus");
        near(result.delta().x(),dx,.03);near(result.delta().z(),dz,.03);
        System.out.println("PASS robust feature consensus despite local outliers");
        // Small known in-plane rotation of a ground image. Render matching physical points.
        double angle=Math.toRadians(4);
        float co=(float)Math.cos(angle),si=(float)Math.sin(angle);
        float[] rotated=view(new float[]{co,-si,0,si,co,0,0,0,1});
        byte[] rotatedImage=new byte[W*H];var rot=f(rotatedImage,rotated,1160*MS,ORIGIN);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            Vec2 ground=GroundFlow.ground(rot,x,y);if(ground==null)continue;
            var original=GroundFlow.project(a,ground);if(original==null)continue;
            int ox=(int)Math.round(original.x()),oy=(int)Math.round(original.y());
            if(ox>=0&&ox<W&&oy>=0&&oy<H)rotatedImage[y*W+x]=texture[oy*W+ox];
        }
        result=GroundFlow.estimate(a,rot);
        check(result.reliable(),"small rotation should match enough patches: "+result.matches());
        near(result.delta().length(),0,.04);
        System.out.println("PASS rotation compensation does not invent translation");
        VisualOdometry odom=new VisualOdometry();odom.observe(a);
        odom.observe(f(texture,v,1160*MS,new Vec2(.30,0)));
        check(odom.reliable(),"vision confidence");
        Vec2 raw=new Vec2(.30,0);Vec2 corrected=odom.owner(raw,1160*MS);
        near(corrected.x(),.30,1e-8);
        Vec2 prior=corrected;
        for(int i=1;i<=120;i++){
            corrected=odom.owner(raw,(1160+i*20)*MS);
            check(corrected.distance(prior)<=.016001,"correction jump");prior=corrected;
        }
        near(corrected.x(),.30*(1-.82),.015);
        odom.lose();check(!odom.reliable(),"stale confidence");
        near(odom.owner(raw,4000*MS).x(),corrected.x(),.01);
        odom.reset();near(odom.owner(raw,4100*MS).x(),.30,1e-8);
        System.out.println("PASS smooth bounded correction, loss fallback and reset");
        odom.observe(a);odom.observe(f(shift(texture,-7,4),v,1160*MS,ORIGIN));
        check(odom.reliable(),"visual-only motion unavailable");
        for(int i=0;i<120;i++)corrected=odom.owner(ORIGIN,(1160+i*20)*MS);
        near(corrected.x(),dx*.82,.025);near(corrected.z(),dz*.82,.025);
        System.out.println("PASS camera translation corrects motion missed by step sensor");
        System.out.println("Lite V3 visual contracts: 8 passed");
        // Ground and a raised object translate at different image velocities.
        // Generate two camera images with distinct static textures and known parallax.
        byte[] base=texture();
        byte[] oldScene=base.clone(),newScene=shift(base,-10,0);
        Random object=new Random(123);
        for(int y=133;y<177;y++)for(int x=76;x<118;x++){
            byte value=(byte)object.nextInt(256);
            oldScene[y*W+x]=value;
            newScene[y*W+x-18]=value;
        }
        var groundOnly=GroundFlow.estimate(f(base,v,2000*MS,ORIGIN),f(shift(base,-10,0),v,2160*MS,new Vec2(.12,0)));
        check(groundOnly.reliable()&&groundOnly.obstacles().isEmpty(),"flat floor falsely elevated");
        var raisedScene=GroundFlow.estimate(f(oldScene,v,2000*MS,ORIGIN),f(newScene,v,2160*MS,new Vec2(.12,0)));
        check(raisedScene.reliable(),"mixed scene lost floor consensus: "+raisedScene.matches());
        check(!raisedScene.obstacles().isEmpty(),"elevated object yielded no obstacle evidence");
        for(var evidence:raisedScene.obstacles()){
            near(evidence.heightMetres(),HEIGHT*(1-10.0/18),.13);
        }
        System.out.printf("PASS mixed ground and raised object image pairs: %d obstacle observations%n",raisedScene.obstacles().size());
        System.out.println("Lite V4 visual obstacle image contracts: 1 passed");
    }
}
