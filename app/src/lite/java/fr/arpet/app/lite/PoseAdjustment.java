package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Corrections are differences from a past pose in the SAME metric frame.
 * Transfer them to the current view by preserving every local increment.
 * They are absolute offsets, not velocities to be integrated repeatedly. */
final class PoseAdjustment {
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final long MS=1_000_000L;
    // Only permits cancellation of an existing offset during its fade.
    // It does not extend the age limits for accepting new observations.
    private static final long DECAY_CHECK=800*MS;
    private Vec2 shown=ZERO,wanted=ZERO;
    private double height,targetHeight;
    private PoseWindow.Reply source;
    private double remaining=1;
    private boolean compared;
    private long epoch=-1,lastTime=-1,lastFrame=-1,lastSeq=-1,lastCorrection=-1;
    private int used,rejected;
    private String decision="initial";
    String decision(){return decision;}
    int used(){return used;}
    int rejected(){return rejected;}
    Vec2 shift(){return shown;}
    double rise(){return height;}
    double remaining(){return remaining;}
    boolean compared(){return compared;}
    void reset(long generation){
        epoch=generation;lastTime=lastFrame=lastSeq=lastCorrection=-1;
        shown=wanted=ZERO;height=targetHeight=0;decision="reset";source=null;remaining=1;compared=false;
    }
    private boolean reject(String why){decision=why;rejected++;return false;}
    boolean accept(PoseWindow.Reply result,long frame,long now){
        if(result==null)return false;
        if(result.epoch()!=epoch)return reject("generation");
        if(result.serial()<=lastSeq||result.time()<=lastTime)return reject("order");
        long age=frame-result.time();
        if(age<0||now<frame||age>480*MS||now-result.time()>650*MS)return reject("age");
        lastSeq=result.serial();lastTime=result.time();
        double len=Math.hypot(result.height(),result.shift().length());
        if(!Double.isFinite(len+result.trust()+result.residual())||len>.25||
                result.residual()>.034||result.residual()<0||result.trust()<.46||result.trust()>1)
            return reject("agreement");
        // Newer local samples can already have corrected the displacement.
        // Fade older advice, and limit how much it can change an endpoint.
        double gain=result.trust()*Math.min(1,1.30-age*2.35e-9);
        // The fit has an endpoint error and transport adds velocity error.
        // A small correction delivered near the end of a bend can otherwise
        // keep moving the contact after the local tracking has recovered.
        double noise=Math.hypot(Math.max(.010,2*result.residual()),age*1e-9*.060);
        if(len<=noise)gain=0;
        else gain=Math.min(gain*Math.min(1,(len-noise)/Math.max(noise,.016)),.115/len);
        wanted=result.shift().times(gain);targetHeight=result.height()*gain;
        // A neutral answer starts the fade. Keep the last meaningful
        // reference for the part of its offset still visible on screen.
        if(gain>0){source=result;remaining=1;}
        compared=false;
        lastCorrection=frame;
        decision=gain>0?"applied":"neutral";used++;return true;
    }
    LivePoseFusion.Pose render(LivePoseFusion.Pose local,long frame){
        return render(local,frame,null,null);
    }

    // Transport the server estimate to the displayed exposure, using the
    // impulse measured after the query. Only REMOVE the component of the
    // past error already solved locally. Never render an inertial forecast
    // or add a new translation on any other axis.
    private void compare(LivePoseFusion.Pose local,long frame,HorizontalMotion xz,VerticalMotion y){
        compared=false;
        if(source==null||xz==null||y==null)return;
        double norm=Math.hypot(source.shift().length(),source.height());
        if(norm<.009||frame-source.time()<35*MS||frame-source.time()>DECAY_CHECK)return;
        var planar=xz.integrate(source.time(),frame);
        var up=y.integral(source.time(),frame);
        if(planar==null||up==null)return;
        double dt=(frame-source.time())*1e-9;
        Vec2 delta=source.base().horizontal().plus(source.shift()).plus(source.velocity().times(dt))
            .plus(planar.distance()).minus(local.horizontal());
        double rise=source.base().height()+source.height()+source.riseRate()*dt+up.distance()-local.height();
        double projection=(delta.x()*source.shift().x()+delta.z()*source.shift().z()+rise*source.height())/(norm*norm);
        double fraction=Math.max(0,Math.min(1,(projection-.13)/.72));
        if(!Double.isFinite(fraction))return;
        compared=true;
        if(fraction<remaining){
            // When the local pose already closed the gap, leave no visible
            // residual to be subtracted a second time on the next exposure.
            double k=fraction/remaining;
            wanted=wanted.times(k);targetHeight*=k;
            if(k<.65){
                shown=shown.times(k);height*=k;
            }
            remaining=fraction;
        }
    }
    LivePoseFusion.Pose render(LivePoseFusion.Pose local,long frame,HorizontalMotion xz,VerticalMotion y){
        if(frame>lastFrame){
            double dt=lastFrame<0?0:Math.min(.08,(frame-lastFrame)*1e-9);
            lastFrame=frame;
            boolean expired=lastCorrection<0||frame-lastCorrection>245*MS;
            if(expired){wanted=ZERO;targetHeight=0;}
            if(source!=null&&(frame-source.time()>DECAY_CHECK||
                    wanted.length()==0&&targetHeight==0&&Math.hypot(shown.length(),height)<.001)){
                source=null;remaining=1;
            }
            compare(local,frame,xz,y);
            double blend=1-Math.exp(-dt/(expired?.16:.067));
            Vec2 delta=wanted.minus(shown);
            double dh=targetHeight-height;
            double n=Math.hypot(delta.length(),dh);
            if(n>0)blend=Math.min(blend,dt*.65/n);
            shown=shown.plus(delta.times(blend));height+=dh*blend;
        }
        return new LivePoseFusion.Pose(local.horizontal().plus(shown),
            Math.max(.4,Math.min(2.4,local.height()+height)));
    }
}
