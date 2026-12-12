package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public final class FloorSpacingTest {
    private static final long MS=1000000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static long time(int i){return (3000L+i*140)*MS;}
    private static final double STEP=.137;

    /** Generate a synthetic camera raster. No projected segments, depth or
     * known spacing are handed to the algorithm. */
    private static GroundFlow.Frame image(int i,double pitch,double height,double angle,boolean hide){
        int w=128,h=192;
        var crop=MotionFixture.CROP;
        float[] v=MotionFixture.orientation(angle,.933+.15*Math.sin(.11*i),.063*Math.cos(.17*i));
        byte[] grey=new byte[w*h];
        Random noise=new Random(1228+i);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            double nx=(2*(x+.5)/w-1)*crop.tanX(),ny=(2*(y+.5)/h-1)*crop.tanY();
            double q=v[6]-v[4]*nx-v[5]*ny;
            double px=height*(v[0]*nx+v[1]*ny-v[2])/q;
            double pz=height*(v[8]*nx+v[9]*ny-v[10])/q-.011*i;
            double d=(.34*px+.940425*pz+.013)/pitch;
            double gap=Math.abs(d-Math.rint(d))*pitch;
            double edge=Math.exp(-gap*gap/.000077);
            double shade=149+5*Math.sin(16*px+2*pz)+4*Math.cos(8*pz)-51*edge+3.1*noise.nextGaussian();
            if(hide&&x<26+13*Math.cos(i*.9))shade=64+63*noise.nextDouble();
            if(q<.29||y>160)shade=80+12*noise.nextDouble();
            grey[y*w+x]=(byte)Math.round(shade);
        }
        return new GroundFlow.Frame(w,h,grey,v,crop,1.55,time(i),ZERO);
    }
    private static FloorSpacing.Pattern pattern(double step,double angle){
        return new FloorSpacing.Pattern(Math.cos(angle),Math.sin(angle),step,.003,.035,.92,9,7,.8,6.1,511);
    }
    private static void controls(){
        var guide=new FloorGuide();
        var pos=new AnchoredPose.Pose(ZERO,1.5);
        for(int i=0;i<8;i++){
            check(guide.observe(pattern(.09,i%2==0?0:1.55),pos,time(i),true,false,null)==null,"Axes contradictoires");
        }
        check(guide.spacing()==0,"Motif ponctuel");
        for(int i=8;i<17;i++)guide.observe(pattern(.09,0),pos,time(i),true,false,null);
        check(Math.abs(guide.spacing()-.135)<1e-8,"Échelle locale");
        var shifted=new AnchoredPose.Pose(new Vec2(.018,0),1.5);
        var r=guide.observe(pattern(.09,0),shifted,time(16)+60*MS,true,false,new Vec2(0,1.1));
        if(r==null||Math.abs(r.phaseError()-.018)>.0001||r.shift().length()>.0001)
            throw new AssertionError("La phase seule déplace la caméra");
        check(guide.observe(pattern(.18,0),pos,time(17),true,false,null)==null,"Pas double");
        check(guide.observe(pattern(.045,0),pos,time(18),true,false,null)==null,"Demi-pas");
        check(guide.observe(pattern(.09,1),pos,time(19),true,false,null)==null,"Mur voisin");
        check(guide.observe(null,pos,time(20),true,false,null)==null,"Zone uniforme");
        check(guide.observe(pattern(.09,0),pos,time(26),true,false,null)==null,"Reprise unique");
        for(int i=27;i<80;i++)guide.observe(pattern(.09,.036+guide.yaw()),pos,time(i),true,false,null);
        check(guide.yaw()<-.023&&guide.yaw()>-.036,"Sens du cap");
        float[] enu={1,0,0,0,1,0,0,0,1};
        var a=FloorGuide.orient(enu,.05);
        check(enu[1]==0&&a[1]>.049&&a[3]<-.049&&a[8]==1,"Gravité changée");
        guide.reset();
        check(guide.spacing()==0&&guide.yaw()==0,"Session effacée");
        FloorSpacing detector=new FloorSpacing();
        var sample=image(25,.12,1.5,.4,false);
        List<SceneEdges.Segment> repeated=new ArrayList<>();
        for(int n=0;n<36;n++)repeated.add(new SceneEdges.Segment(15,48+n%3,103,50+n%3,.9));
        check(detector.solve(sample,repeated)==null,"Bord dupliqué");
        for(int scene:new int[]{0,5,6}){
            for(int i=0;i<24;i++){
                var v=MotionFixture.orientation(.03*i,.87,.13);
                var frame=MotionFixture.image(time(i),ZERO,1.53,v,v,scene);
                guide.observe(detector.solve(frame,SceneEdges.detect(frame)),pos,time(i),true,false,null);
            }
            check(guide.spacing()==0,"Fausse acquisition sur bruit ou texture apériodique");
            guide.reset();
        }
    }
    private static void crouch(){
        var guide=new FloorGuide();
        var detector=new FloorSpacing();
        int n=0,patterns=0;
        double before=0,after=0,peak=0,estimate=1.55,prior=estimate,measured=0;
        for(int i=0;i<136;i++){
            double t=Math.min(1,Math.max(0,(i-17)/24.));
            if(i>57)t=1-Math.min(1,(i-57)/21.);
            double height=1.55-.69*(.5-.5*Math.cos(t*Math.PI));
            var frame=image(i,STEP,height,.17*Math.sin(i*.05),i>18&&i<68);
            // Simulated scale loss over *local* incremental registrations.
            estimate+=.74*(height-prior);
            prior=height;
            var p=detector.solve(frame,SceneEdges.detect(frame));
            var pos=new AnchoredPose.Pose(ZERO,estimate);
            var r=guide.observe(p,pos,time(i),true,false,null);
            if(p!=null){patterns++;check(Long.bitCount(p.members())>=p.joints(),"Segments retenus");}
            before=Math.max(before,.26*(1.55-height));
            if(r!=null){
                n++;measured+=Math.abs(height-r.height());estimate=r.apply(pos).height();
            }
            double d=Math.abs(estimate-height);
            peak=Math.max(peak,d);after+=d*d;
        }
        System.out.printf(Locale.US,"Floor joints %d/136 · corrections %d · pitch %.4f · measurement %.2f cm · peak %.1f -> %.1f cm · rms %.2f cm%n",
            patterns,n,guide.spacing(),100*measured/n,100*before,100*peak,100*Math.sqrt(after/136));
        check(Math.abs(guide.spacing()-STEP)<.008&&n>70,"Séquence trop courte");
        check(peak<before*.7&&Math.sqrt(after/136)<.045,"Dérive de flexion");
    }
    public static void main(String[] args){
        controls();crouch();
    }
}
