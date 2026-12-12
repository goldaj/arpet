package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Evidence for treating a protected-key correction as a relocation, not a velocity.
 * The extra angle is diagnostic only. Never change the solved pose or sensor axes. */
final class OldViewCheck {
    private static final long MS=1_000_000L;
    private long reference=-1,last=-1;
    private int count;
    private double angle,gain,rise,scale;
    private Vec2 correction,translation;

    double angleDeg(){return angle;}
    /** Fractional drop in mean held-out ground error. */
    double gain(){return gain;}
    int count(){return count;}
    void clear(){
        reference=last=-1;count=0;angle=gain=0;
        correction=translation=null;
    }

    boolean confirm(long key,long time,LocalGroundAnchor.Fit fit,Vec2 shift,double dy){
        if(time<=last||key==reference&&time-last<60*MS)return false;
        if(key<0||time-key<2_000*MS||shift==null||shift.length()<.06||shift.length()>.35
                ||!Double.isFinite(dy)||Math.abs(dy)>.27||fit==null||fit.translation()==null
                ||fit.translation().length()>.65||!(fit.heightRatio()>=.70&&fit.heightRatio()<=1.30)
                ||!(fit.residual()>=.009&&fit.residual()<=.027)||fit.inliers()<9
                ||fit.inliers()<.75*fit.matches()||fit.matches()!=fit.pairs().size()
                ||fit.matches()>LocalGroundAnchor.GRID_SIZE){
            clear();return false;
        }
        double priorAngle=angle;
        if(!measure(fit)){clear();return false;}
        double dt=(time-last)*1e-9;
        boolean same=key==reference&&dt<=.35;
        double move=same?fit.translation().distance(translation):0;
        double zoom=same?Math.abs(fit.heightRatio()-scale):0;
        // A replay of the same view cannot count twice. The return must
        // explain a consistent offset even as the measured camera changes.
        boolean confirmed=same&&Math.abs(angle-priorAngle)<=.8
            &&shift.distance(correction)<=.05&&Math.abs(dy-rise)<=.055
            &&(move>=.005||zoom>=.007)&&move<=.025+1.35*dt&&zoom<=.025+.85*dt;
        reference=key;last=time;correction=shift;rise=dy;
        translation=fit.translation();scale=fit.heightRatio();
        count=confirmed?2:1;
        return confirmed;
    }

    private boolean measure(LocalGroundAnchor.Fit fit){
        // Fit.pairs includes rejected matches. Keep the final 43 mm consensus
        // of LocalGroundAnchor and require distributed textured image cells.
        var points=new LocalGroundAnchor.Pair[fit.matches()];
        int n=0,x0=Integer.MAX_VALUE,y0=Integer.MAX_VALUE,x1=-1,y1=-1;
        for(var pair:fit.pairs()){
            if(pair.oldPoint().distance(fit.translation().plus(pair.newPoint().times(fit.heightRatio())))>.043)
                continue;
            if(pair.oldX()<0||pair.oldY()<0)return false;
            x0=Math.min(x0,pair.oldX());x1=Math.max(x1,pair.oldX());
            y0=Math.min(y0,pair.oldY());y1=Math.max(y1,pair.oldY());
            points[n++]=pair;
        }
        if(n<9||n<.70*fit.matches()||x1-x0<36||y1-y0<36)return false;
        double base=0,rotated=0;
        int improved=0;
        // At most 35 cells. Fit old = offset + (a*x-b*z, b*x+a*z).
        // b=0 is the tracker model. Each point is scored without training on it.
        for(int omit=-1;omit<n;omit++){
            int size=omit<0?n:n-1;
            double mx=0,mz=0,rx=0,rz=0;
            for(int i=0;i<n;i++)if(i!=omit){
                var p=points[i];
                mx+=p.newPoint().x();mz+=p.newPoint().z();
                rx+=p.oldPoint().x();rz+=p.oldPoint().z();
            }
            mx/=size;mz/=size;rx/=size;rz/=size;
            double xx=0,xz=0,zz=0,dot=0,cross=0;
            for(int i=0;i<n;i++)if(i!=omit){
                var p=points[i];
                double x=p.newPoint().x()-mx,z=p.newPoint().z()-mz;
                double u=p.oldPoint().x()-rx,v=p.oldPoint().z()-rz;
                xx+=x*x;xz+=x*z;zz+=z*z;
                dot+=x*u+z*v;cross+=x*v-z*u;
            }
            if((xx+zz-Math.hypot(xx-zz,2*xz))/(2*size)<.01)return false;
            double a=dot/(xx+zz),b=cross/(xx+zz);
            double degrees=Math.toDegrees(Math.atan2(b,a));
            if(omit<0){
                angle=degrees;
                if(Math.abs(angle)<1||Math.abs(angle)>4)return false;
                continue;
            }
            if(Math.abs(angle-degrees)>.8)return false;
            var p=points[omit];
            double x=p.newPoint().x()-mx,z=p.newPoint().z()-mz;
            double u=p.oldPoint().x()-rx-a*x,v=p.oldPoint().z()-rz-a*z;
            double before=Math.hypot(u,v),after=Math.hypot(u+b*z,v-b*x);
            base+=before;rotated+=after;
            if(after<before)improved++;
        }
        if(base<.009*n)return false;
        gain=1-rotated/base;
        return gain>=.35&&rotated<=.016*n&&improved>=.75*n;
    }
}
