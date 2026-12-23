package fr.arpet.app.lite;

import fr.arpet.app.lite.LocalGroundAnchor.Feature;
import fr.arpet.app.lite.LocalGroundAnchor.Fit;
import fr.arpet.app.lite.LocalGroundAnchor.Reference;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.function.BooleanSupplier;

/** When the phone is almost level, only a shallow band falls inside the
 * metric floor range. Spend the existing corner budget on that band.
 * Local pairs only. A successful search never creates a world origin. */
final class FloorBand {
    private static final int COLUMNS=8,ROWS=4,SPACING=8;
    private FloorBand(){}

    static boolean possible(GroundFlow.Frame frame){
        var v=frame.view();
        return frame.width()>=100&&frame.height()>=120&&v[5]>=.78&&v[6]<=.40
            &&Math.abs(v[4])<=.36&&!frame.blurred();
    }

    /** At this inclination, moving up a column eventually leaves the
     * admissible ground disc. Keep a five-pixel border for patch checks. */
    private static int extent(GroundFlow.Frame frame,int x){
        if(GroundFlow.ground(frame,x,5)==null)return 0;
        int bottom=5,ceiling=frame.height()-5;
        while(ceiling-bottom>1){
            int y=(bottom+ceiling)/2;
            if(GroundFlow.ground(frame,x,y)==null)ceiling=y;
            else bottom=y;
        }
        return ceiling-5;
    }
    private static boolean overlaps(ArrayList<Feature> features,int x,int y){
        for(int i=features.size()-1;i>=0;i--){
            var other=features.get(i);
            int dx=x-other.x(),dy=y-other.y();
            if(dx*dx+dy*dy<SPACING*SPACING)return true;
        }
        return false;
    }

    /** A well-lit wall can hide dim floor texture in a frame-wide score.
     * Reuse the contrast test on the usable strip. Require coherent detail
     * along both axes so one stripe or a repeated joint is insufficient. */
    static boolean faint(GroundFlow.Frame frame){
        int nx=0,ny=0,fx=0,fy=0,n=0;
        for(int x=5;x<frame.width()-5;x+=4){
            int top=5+extent(frame,x);
            for(int y=5;y<top;y+=3){
                int c=2*frame.at(x,y);
                nx+=Math.min(16,Math.abs(c-frame.at(x+1,y)-frame.at(x-1,y)));
                ny+=Math.min(16,Math.abs(c-frame.at(x,y+1)-frame.at(x,y-1)));
                fx+=Math.min(16,Math.abs(c-frame.at(x+5,y)-frame.at(x-5,y)));
                fy+=Math.min(16,Math.abs(c-frame.at(x,y+5)-frame.at(x,y-5)));
                n++;
            }
        }
        return n>=96&&nx<6*n&&ny<6*n&&fx>1.3*nx&&fy>1.3*ny;
    }

    /** Do not spend the rest of the exposure budget on a partial grid
     * after the worker resumes from a scheduling pause. */
    static boolean permits(BooleanSupplier spareTime){
        if(spareTime.getAsBoolean())return true;
        var trace=MatchTrace.active();
        if(trace!=null)trace.limitBand();
        return false;
    }

    static Reference select(Reference source,GroundFlow.Frame next,BooleanSupplier spareTime){
        int coarse=source.features().size();
        var frame=source.frame();
        if(coarse>=14||coarse<2||!possible(frame)||next.blurred()
            ||!GroundFlow.compatible(frame,next)||!permits(spareTime)||FloorContrast.periodic(next))return null;
        boolean filtered=source.enhanced();
        if(!filtered&&(FloorContrast.useful(frame)||faint(frame))){
            frame=FloorContrast.enhance(frame);
            filtered=true;
        }
        var features=new ArrayList<Feature>(COLUMNS*ROWS);
        int width=frame.width()-10;
        for(int gx=0;gx<COLUMNS;gx++){
            if(!permits(spareTime))return null;
            int left=5+gx*width/COLUMNS,right=5+(gx+1)*width/COLUMNS;
            int span=extent(frame,(left+right)/2),bands=Math.min(ROWS,span/SPACING);
            for(int gy=0;gy<bands;gy++){
                int lo=5+gy*span/bands,hi=5+(gy+1)*span/bands;
                if(Thread.currentThread().isInterrupted())return null;
                // A salient corner can also be the most repetitive one.
                // Keep one alternative in this cell, not a second vote.
                double best=0,reserve=0;
                int bx=0,by=0,rx=0,ry=0;
                Vec2 ground=null,other=null;
                for(int y=lo;y<hi;y+=2)for(int x=left;x<right;x+=2){
                    double value=GroundFlow.texture(frame,x,y);
                    if(value<=reserve||value<12||overlaps(features,x,y))continue;
                    Vec2 target=GroundFlow.ground(frame,x,y);
                    if(target==null)continue;
                    if(value>best){
                        reserve=best;rx=bx;ry=by;other=ground;
                        best=value;bx=x;by=y;ground=target;
                    }else{reserve=value;rx=x;ry=y;other=target;}
                }
                if(ground!=null&&GroundFlow.distinct(frame,bx,by))features.add(new Feature(bx,by,ground));
                else if(other!=null&&GroundFlow.distinct(frame,rx,ry))features.add(new Feature(rx,ry,other));
            }
        }
        var trace=MatchTrace.active();
        if(trace!=null)trace.band(coarse,features.size());
        if(features.size()<Math.max(14,coarse+3))return null;
        return new Reference(frame,Collections.unmodifiableList(features),filtered,true);
    }

    /** Do not bootstrap a noisy chain from a small number of new matches.
     * If there was already an observation, require both to agree in 3D. */
    static boolean consistent(Fit fit,Fit prior,double height){
        if(fit==null||fit.inliers()<12||fit.inliers()<.81*fit.matches()||fit.residual()>.012)return false;
        return prior==null||Math.hypot(prior.translation().distance(fit.translation()),
            (prior.heightRatio()-fit.heightRatio())*height)<=.025;
    }

    /** A distant horizontal surface can mimic a simultaneous change of
     * height and forward position with almost no pixel movement. A tight
     * three-pixel search cannot independently justify a large correction.
     * Limit the innovation around its guide, not the camera displacement. */
    static boolean bounded(Fit fit,Vec2 prior,double scale,double height){
        if(fit==null)return false;
        // A centimetre at the far end of this crop already represents
        // roughly half a pixel laterally. Require the tighter residual
        // used for a revisit to justify a larger innovation.
        double limit=fit.residual()<=.010?.10:.05;
        return Math.hypot(fit.translation().distance(prior),(fit.heightRatio()-scale)*height)<=limit;
    }

    /** A shallow image may contain less than a quarter of a screen of
     * usable floor. Require wide support in that actual area and substantial
     * longitudinal spread in metres, with stricter residuals and more votes. */
    static boolean wideReturn(GroundFlow.Frame old,Fit fit,int width,int height){
        if(fit.inliers()<16||fit.inliers()<.86*fit.matches()||fit.residual()>.010)return false;
        if(width<.56*old.width()||height<.135*old.height()||height<.64*extent(old,old.width()/2))return false;
        double closest=Double.POSITIVE_INFINITY,farthest=0;
        for(var pair:fit.pairs()){
            if(pair.oldPoint().distance(fit.translation().plus(pair.newPoint().times(fit.heightRatio())))>.043)continue;
            double z=-(pair.oldPoint().x()*old.view()[2]+pair.oldPoint().z()*old.view()[10]);
            closest=Math.min(closest,z);
            farthest=Math.max(farthest,z);
        }
        return farthest-closest>=.68;
    }

    static boolean sampled(Reference ref,int x,int y){
        for(var p:ref.features()){
            int dx=p.x()-x,dy=p.y()-y;
            if(dx*dx+dy*dy<16)return true;
        }
        return false;
    }
}
