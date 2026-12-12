package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Bounded coarse position and height proposals for the fine patch solver.
 * A proposal alone can never authorize a measurement or a new reference. */
final class ScaleSearch {
    // At most (27*27 + 15*45) * 18 = 25,272 patch comparisons.
    // The former translation-only grid could use 27*27*35 = 25,515.
    private static final int MAX_SAMPLES=18;
    record Guess(Vec2 translation,double scale,double support){}
    private final GroundFlow.Frame old,next;
    private final float[] v;
    private final LocalGroundAnchor.Feature[] samples;
    private final double fx,fy,cx,cy,step;
    private double top,x,z,scale;

    private ScaleSearch(LocalGroundAnchor.Reference reference,GroundFlow.Frame frame){
        old=reference.frame();next=frame;v=frame.view();
        fx=.5*frame.width()/frame.crop().tanX();fy=.5*frame.height()/frame.crop().tanY();
        cx=(frame.width()-1)*.5;cy=(frame.height()-1)*.5;
        step=old.heightMetres()*.017;
        int n=reference.features().size();
        samples=new LocalGroundAnchor.Feature[Math.min(n,MAX_SAMPLES)];
        for(int i=0;i<samples.length;i++)samples[i]=reference.features().get(i*n/samples.length);
    }

    static Guess propose(LocalGroundAnchor.Reference reference,GroundFlow.Frame frame,Vec2 prior,
                         double scalePrior,Vec2 oldCentre,Vec2 newCentre){
        ScaleSearch sweep=new ScaleSearch(reference,frame);
        for(int j=-13;j<=13;j++){
            if(Thread.currentThread().isInterrupted())return null;
            for(int i=-13;i<=13;i++)
                sweep.test(prior.x()+i*sweep.step,prior.z()+j*sweep.step,scalePrior);
        }
        if(oldCentre==null)oldCentre=axis(reference.frame());
        if(newCentre==null)newCentre=axis(frame);
        if(oldCentre!=null&&newCentre!=null){
            // Keeping a patch of floor in sight while crouching couples
            // translation to height. Sample around that ray at several
            // scales and allow extra movement along the viewing direction.
            boolean steep=newCentre.length()<.6*frame.heightMetres();
            double norm=Math.max(.001,Math.hypot(sweep.v[1],sweep.v[9]));
            double dx=sweep.step*sweep.v[1]/norm,dz=sweep.step*sweep.v[9]/norm;
            for(int k=-7;k<=7;k++){
                if(Thread.currentThread().isInterrupted())return null;
                double ratio=1+k*.04;
                double x=oldCentre.x()-ratio*newCentre.x(),z=oldCentre.z()-ratio*newCentre.z();
                for(int i=-2;i<=2;i++){
                    if(steep&&Math.abs(i)==2)continue;
                    // 45 offsets per level. Looking almost straight down,
                    // spend more of them on a large forward/backward step.
                    int radius;
                    if(steep)radius=i==0?13:4;
                    else radius=i==0?10:4-Math.abs(i);
                    for(int j=-radius;j<=radius;j++)sweep.test(x+j*dx+i*dz,z+j*dz-i*dx,ratio);
                }
            }
        }
        return sweep.top>=Math.max(1.7,.1*sweep.samples.length)
            ?new Guess(new Vec2(sweep.x,sweep.z),sweep.scale,sweep.top/sweep.samples.length):null;
    }

    private static Vec2 axis(GroundFlow.Frame frame){
        float[] v=frame.view();
        return v[6]<.16?null:new Vec2(-v[2]*frame.heightMetres()/v[6],-v[10]*frame.heightMetres()/v[6]);
    }

    private void test(double tx,double tz,double ratio){
        if(tx*tx+tz*tz>.70*.70)return;
        double score=0;
        // Inline projection here to keep the hypothesis loop allocation-free.
        for(var f:samples){
            double u=(f.ground().x()-tx)/ratio,w=(f.ground().z()-tz)/ratio;
            double depth=-(v[2]*u+v[10]*w+v[14]);
            if(depth<.12)continue;
            int px=(int)Math.round(cx+fx*(v[0]*u+v[8]*w+v[12])/depth);
            int py=(int)Math.round(cy+fy*(v[1]*u+v[9]*w+v[13])/depth);
            score+=Math.max(0,.8-GroundFlow.cost(old,f.x(),f.y(),next,px,py));
        }
        if(score>top){top=score;x=tx;z=tz;scale=ratio;}
    }
}
