package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Regularize only relative estimates. Absolute keyframe registration is
 * independent of this prior. Small scale errors compound along a chain of
 * short image pairs, especially during rotation or autofocus changes. */
final class RelativeScale {
    private RelativeScale(){}
    static LocalGroundAnchor.Fit mobileFit(LocalGroundAnchor.Fit fit,GroundFlow.Frame old,
                                          GroundFlow.Frame next,double oldHeight,MatchTrace trace){
        if(fit==null||trace==null||trace.referenceTime()!=old.time()||trace.frameTime()!=next.time()
            ||fit.heightRatio()==1||oldHeight<=0||!Double.isFinite(oldHeight))return fit;
        float[] points=trace.accepted();
        if(points.length<32||points.length!=4*fit.inliers())return fit;
        double x=0,z=0,squares=0;
        int n=0;
        for(int i=0;i<points.length;i+=4){
            Vec2 p=GroundFlow.ground(next,points[i+2],points[i+3]);
            if(p==null)continue;
            x+=p.x();z+=p.z();squares+=p.x()*p.x()+p.z()*p.z();n++;
        }
        if(n<8)return fit;
        x/=n;z/=n;
        double spread=Math.sqrt(Math.max(.001,squares-n*(x*x+z*z)));
        double ratio=adjust(fit.heightRatio(),fit.residual(),spread,oldHeight,next.heightMetres(),
            (next.time()-old.time())*1e-9);
        return retarget(fit,old,next,trace,ratio,x,z);
    }
    static LocalGroundAnchor.Fit retarget(LocalGroundAnchor.Fit fit,GroundFlow.Frame old,
            GroundFlow.Frame next,MatchTrace trace,double ratio,double x,double z){
        float[] points=trace.accepted();
        if(ratio==fit.heightRatio())return fit;
        // The fit is oldPoint = translation + scale * newPoint. Constrain
        // scale around the inlier centroid so a height adjustment does not
        // also shift that observed floor point horizontally.
        double shift=fit.heightRatio()-ratio;
        Vec2 t=fit.translation().plus(new Vec2(x*shift,z*shift));
        double error=0;int valid=0;
        for(int i=0;i<points.length;i+=4){
            var a=GroundFlow.ground(old,points[i],points[i+1]);
            var b=GroundFlow.ground(next,points[i+2],points[i+3]);
            if(a!=null&&b!=null){error+=a.distance(t.plus(b.times(ratio)));valid++;}
        }
        return new LocalGroundAnchor.Fit(t,ratio,fit.inliers(),fit.matches(),
            valid==0?fit.residual():Math.max(fit.residual(),error/valid));
    }
    static double adjust(double ratio,double error,double spread,double height,double nominal,double dt){
        if(dt<=0||nominal<=0||!Double.isFinite(ratio+error+spread+height+nominal+dt))return ratio;
        double signal=ratio-1;
        if(signal==0)return 1;
        // Residual over spatial spread is a scale uncertainty. A real, well
        // resolved lift should pass. Low-amplitude scale flicker should not.
        double sigma=2.2*error/Math.max(.15,spread);
        double energy=signal*signal;
        double gain=energy/(energy+sigma*sigma);
        double change=height*signal*gain;
        double outward=Math.copySign(1,change)*(height-nominal);
        double margin=Math.max(.15,.16*nominal);
        // Soften motion away from calibration only outside the free band.
        // No spring at rest. Inward motion always permits a return.
        if(outward>margin){
            double excess=(outward-margin)/margin;
            change/=1+excess*excess*(1+Math.min(3,120*sigma));
        }
        return 1+change/height;
    }
}
