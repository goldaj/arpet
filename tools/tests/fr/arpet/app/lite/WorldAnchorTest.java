package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import fr.arpet.core.Ground;
import fr.arpet.core.PetTuning;
import java.util.Random;

/** V5: explicit touch placement and stable local world when the camera rises. */
public final class WorldAnchorTest {
    private static final long MS=1_000_000L;
    private static final int W=128,H=192;
    private static final double BASE=1.10;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.62,.82,90);
    private static final Ground FREE=p->true;
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    private static void near(double a,double b,double e){check(Math.abs(a-b)<=e,"Expected "+b+", got "+a);}
    private static float[] tilt(double radians){
        float s=(float)Math.sin(radians),c=(float)Math.cos(radians);
        return new float[]{1,0,0,0,s,-c,0,c,s};
    }
    static float[] basis(double angle){
        float[] v=new float[16];LiteGeometry.view(tilt(angle),0,ZERO,BASE,v);return v;
    }
    static GroundFlow.Frame f(byte[] image,float[] view,long time){
        return new GroundFlow.Frame(W,H,image,view,CROP,BASE,time,ZERO);
    }
    private static final byte[] TEXTURE=new byte[512*512];
    static{new Random(720).nextBytes(TEXTURE);}
    private static double tile(double x,double z){
        double u=x*46+256,v=z*46+256;
        int ix=(int)Math.floor(u),iy=(int)Math.floor(v);
        if(ix<0||iy<0||ix>=511||iy>=511)return 127;
        double a=u-ix,b=v-iy;
        return (1-b)*((1-a)*(TEXTURE[iy*512+ix]&255)+a*(TEXTURE[iy*512+ix+1]&255))
            +b*((1-a)*(TEXTURE[(iy+1)*512+ix]&255)+a*(TEXTURE[(iy+1)*512+ix+1]&255));
    }
    /** Render a static planar textured floor from the exact camera rays, not
     * artificial pairs of pre-matched feature coordinates. */
    static byte[] scene(float[] v,Vec2 t,double scale){
        byte[] image=new byte[W*H];
        var empty=f(image,v,0);
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            Vec2 point=GroundFlow.ground(empty,x,y);
            image[y*W+x]=(byte)(point==null?90:Math.round(tile(t.x()+scale*point.x(),t.z()+scale*point.z())));
        }
        return image;
    }
    public static void main(String[] args){
        float[] v=basis(Math.PI/4);
        Vec2 centre=FixedPlacement.hit(FixedPlacement.CENTRE,v,CROP,ZERO,BASE);
        check(centre!=null,"centre ground missing");
        near(centre.distance(LiteGeometry.groundHit(v,ZERO,BASE)),0,1e-8);
        var world=new LiteWorld(new Random(5));
        world.setMovementEnabled(false);
        check(FixedPlacement.place(world,FixedPlacement.CENTRE,v,CROP,ZERO,BASE,FREE),"default centre not placed");
        near(world.snapshot().position().distance(centre),0,1e-8);
        var target=new FixedPlacement.Target(.73,.65);
        Vec2 touched=FixedPlacement.hit(target,v,CROP,ZERO,BASE);
        check(touched!=null&&touched.x()>.1,"touch not to right");
        check(FixedPlacement.place(world,target,v,CROP,ZERO,BASE,FREE),"manual teleport failed");
        near(world.snapshot().position().distance(touched),0,1e-8);
        for(int i=0;i<120;i++){
            var s=world.step(.1,new Vec2(i*.02,0),null,true);
            near(s.position().distance(touched),0,1e-8);check(!s.moving(),"fixed pet autonomously moved");
        }
        System.out.println("PASS centre default, touched ground position replaces it, fixed anchor preserved");
        world.setMovementEnabled(true);
        check(!FixedPlacement.place(world,FixedPlacement.CENTRE,v,CROP,ZERO,BASE,FREE),"touch moved free pet");
        near(world.snapshot().position().distance(touched),0,1e-8);
        world.setMovementEnabled(false);
        check(!FixedPlacement.place(world,FixedPlacement.CENTRE,v,CROP,ZERO,BASE,p->false),"blocked floor accepted");
        near(world.snapshot().position().distance(touched),0,1e-8);
        float[] horizontal=basis(0);
        check(FixedPlacement.hit(new FixedPlacement.Target(.5,.1),horizontal,CROP,ZERO,BASE)==null,"sky ray accepted");
        System.out.println("PASS free-mode touch ignored, invalid touch preserves existing anchor");
        // Verify a world-space point projects back to exactly the selected screen pixel.
        var frame=f(new byte[W*H],v,1000*MS);
        var pixel=GroundFlow.project(frame,touched);
        near((pixel.x()+.5)/W,target.x(),1e-7);
        near(1-(pixel.y()+.5)/H,target.y(),1e-7);
        System.out.println("PASS touch unprojection matches rendered crop and screen coordinates");
        float[] down=basis(Math.PI/2);
        // Camera translation is zero: vertical rise alone changes the apparent floor scale.
        byte[] original=scene(down,ZERO,1);
        var ref=f(original,down,1000*MS);
        var key=LocalGroundAnchor.reference(ref);
        var rise=f(scene(down,ZERO,1.10),down,1140*MS);
        var fit=LocalGroundAnchor.estimate(key,rise,ZERO,1);
        check(fit!=null,"vertical image motion not registered");
        near(fit.translation().length(),0,.04);near(fit.heightRatio(),1.10,.035);
        System.out.printf("PASS actual floor images, 11 cm camera rise: estimated rise %.1f cm, horizontal error %.1f cm%n",
            (fit.heightRatio()-1)*BASE*100,fit.translation().length()*100);
        float[] angled=basis(Math.PI/4);
        var tiltedRef=f(scene(angled,ZERO,1),angled,2000*MS);
        var tiltedKey=LocalGroundAnchor.reference(tiltedRef);
        Vec2 translation=new Vec2(.025,-.02);
        var mixed=f(scene(angled,translation,1.06),angled,2140*MS);
        fit=LocalGroundAnchor.estimate(tiltedKey,mixed,ZERO,1);
        check(fit!=null,"tilted vertical+horizontal image motion not registered");
        near(fit.translation().distance(translation),0,.05);
        near(fit.heightRatio(),1.06,.04);
        System.out.println("PASS oblique-view height and horizontal movement on textured planar floor");
        AnchorTrack track=new AnchorTrack();
        var seed=track.observe(ref);check(seed!=null&&seed.seed(),"seed failed");
        var tracked=track.observe(rise);check(tracked!=null&&tracked.fit()!=null,"rise match failed");
        AnchoredPose pose=new AnchoredPose();
        check(pose.accept(seed,ref,ZERO,BASE,1000*MS),"seed pose rejected");
        check(pose.accept(tracked,rise,ZERO,BASE,1140*MS),"valid match rejected");
        var accepted=pose.observationPose();
        long renewed=track.renew(rise);check(renewed>0,"renew failed");
        pose.addReference(renewed,accepted);pose.retainReferences(track.ids());
        for(int i=0;i<4;i++){
            var missing=track.observe(f(new byte[W*H],down,(4000+i*1000)*MS));
            check(missing!=null&&!missing.seed()&&missing.fit()==null,"lost scene silently reseeded");
            check(!pose.accept(missing,rise,ZERO,BASE,(4000+i*1000)*MS),"lost scene accepted");
        }
        check(track.ids().contains(seed.referenceId())&&track.ids().contains(renewed),"protected reference discarded");
        var found=track.observe(f(rise.grey(),down,9000*MS));
        check(found!=null&&found.fit()!=null&&!found.seed(),"original reference not recovered");
        check(pose.accept(found,rise,ZERO,BASE,9000*MS),"known world reference rejected");
        near(pose.observationPose().horizontal().distance(accepted.horizontal()),0,.02);
        near(pose.observationPose().height(),accepted.height(),.025);
        System.out.println("PASS original reference survives long tracking loss and resumes same world");
        // Exact captured-image pose reconstruction (no stale orientation / different height).
        var solved=pose.observationPose();float[] reconstructed=new float[16],expected=new float[16];
        LiteGeometry.viewFromBasis(v,solved.horizontal(),solved.height(),reconstructed);
        LiteGeometry.view(tilt(Math.PI/4),0,solved.horizontal(),solved.height(),expected);
        for(int i=0;i<16;i++)near(reconstructed[i],expected[i],1e-6);
        near(PetTuning.DIAMETER,.48,1e-7);near(PetTuning.RADIUS,2,1e-7);
        System.out.println("PASS synchronized camera pose basis and unchanged gameplay dimensions");
        System.out.println("Lite V5 world-anchor contracts: 7 passed");
    }
}
