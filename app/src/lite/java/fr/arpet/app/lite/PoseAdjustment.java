package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Corrections are differences from a past pose in the SAME metric frame.
 * Transfer them to the current view by preserving every local increment.
 * They are absolute offsets, not velocities to be integrated repeatedly. */
final class PoseAdjustment {
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final long MS=1_000_000L;
    private Vec2 shown=ZERO,wanted=ZERO;
    private double height,targetHeight;
    private long epoch=-1,lastTime=-1,lastFrame=-1,lastSeq=-1,lastCorrection=-1;
    private int used,rejected;
    private String decision="initial";
    String decision(){return decision;}
    int used(){return used;}
    int rejected(){return rejected;}
    Vec2 shift(){return shown;}
    double rise(){return height;}
    void reset(long generation){
        epoch=generation;lastTime=lastFrame=lastSeq=lastCorrection=-1;
        shown=wanted=ZERO;height=targetHeight=0;decision="reset";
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
        if(len<.002)gain=0;
        else gain=Math.min(gain,.115/len);
        wanted=result.shift().times(gain);targetHeight=result.height()*gain;
        lastCorrection=frame;
        decision="applied";used++;return true;
    }
    LivePoseFusion.Pose render(LivePoseFusion.Pose local,long frame){
        if(frame>lastFrame){
            double dt=lastFrame<0?0:Math.min(.08,(frame-lastFrame)*1e-9);
            lastFrame=frame;
            boolean expired=lastCorrection<0||frame-lastCorrection>245*MS;
            if(expired){wanted=ZERO;targetHeight=0;}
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
