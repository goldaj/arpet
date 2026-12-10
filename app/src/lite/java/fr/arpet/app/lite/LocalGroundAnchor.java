package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Local metric registration against a camera keyframe of the assumed floor.
 * For each matched floor point: old ray intersection = translation + scale * new ray intersection.
 * Scale models camera height changes. Sensor orientation still supplies the rotation.
 * No global map, persistent images, or absolute position. */
final class LocalGroundAnchor {
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final int GRID_X=5,GRID_Y=7,SEARCH=14;
    record Feature(int x,int y,Vec2 ground){}
    record Reference(GroundFlow.Frame frame,List<Feature> features){}
    record Pair(Vec2 oldPoint,Vec2 newPoint){}
    record Fit(Vec2 translation,double heightRatio,int inliers,int matches,double residual){}
    private LocalGroundAnchor(){}

    static Reference reference(GroundFlow.Frame frame){
        List<Feature> features=new ArrayList<>();
        for(int gy=0;gy<GRID_Y;gy++)for(int gx=0;gx<GRID_X;gx++){
            int left=5+gx*(frame.width()-10)/GRID_X,right=5+(gx+1)*(frame.width()-10)/GRID_X;
            int bottom=5+gy*(frame.height()-10)/GRID_Y,top=5+(gy+1)*(frame.height()-10)/GRID_Y;
            double best=0;int px=0,py=0;Vec2 selected=null;
            for(int y=bottom;y<top;y+=3)for(int x=left;x<right;x+=3){
                Vec2 p=GroundFlow.ground(frame,x,y);
                if(p==null)continue;
                double score=GroundFlow.texture(frame,x,y);
                if(score>best){best=score;px=x;py=y;selected=p;}
            }
            if(best>=105&&selected!=null)features.add(new Feature(px,py,selected));
        }
        return new Reference(frame,java.util.Collections.unmodifiableList(features));
    }

    static Fit estimate(Reference reference,GroundFlow.Frame frame,Vec2 prior,double scalePrior){
        if(reference==null||reference.features().size()<8)return null;
        GroundFlow.Frame old=reference.frame();
        if(old.width()!=frame.width()||old.height()!=frame.height()
            ||Math.abs(old.crop().tanX()-frame.crop().tanX())>.005
            ||Math.abs(old.crop().tanY()-frame.crop().tanY())>.005
            ||Math.abs(old.heightMetres()-frame.heightMetres())>.005
            ||GroundFlow.dotAxis(old.view(),frame.view(),0)<.91
            ||GroundFlow.dotAxis(old.view(),frame.view(),2)<.91)return null;
        List<Pair> pairs=new ArrayList<>();
        for(Feature f:reference.features()){
            if(Thread.currentThread().isInterrupted())return null;
            // Keep a second search window around the rotation-only prediction:
            // a false step must not shift the entire search away from the floor.
            Vec2 predictedGround=f.ground().minus(prior).times(1/Math.max(.7,Math.min(1.3,scalePrior)));
            GroundFlow.Pixel predicted=GroundFlow.project(frame,predictedGround);
            GroundFlow.Pixel stationary=GroundFlow.project(frame,f.ground());
            // A fast unchanged-patch path handles small horizontal motion. For changing
            // perspective/height, use a floor-warped patch and a reverse check.
            PlanarPatchMatcher.Hit warped=PlanarPatchMatcher.match(old,f,frame,prior,scalePrior);
            Vec2 next;
            if(warped!=null)next=GroundFlow.ground(frame,warped.x(),warped.y());
            else{
                GroundFlow.Match m=GroundFlow.search(old,f.x(),f.y(),frame,predicted,stationary,SEARCH);
                if(m==null)continue;
                GroundFlow.Match reverse=GroundFlow.search(frame,m.x(),m.y(),old,new GroundFlow.Pixel(f.x(),f.y()),null,5);
                if(reverse==null||Math.hypot(reverse.x()-f.x(),reverse.y()-f.y())>2.25)continue;
                GroundFlow.Pixel precise=GroundFlow.subpixel(old,f.x(),f.y(),frame,m);
                next=GroundFlow.ground(frame,precise.x(),precise.y());
            }
            if(next!=null)pairs.add(new Pair(f.ground(),next));
        }
        Fit fit=fit(pairs);
        if(fit==null||fit.translation().length()>.65)return null;
        return fit;
    }

    /** Robust scale + translation fit. Deterministic two-point proposals, followed
     * by least squares over the winning inliers. Requires spatial spread. */
    static Fit fit(List<Pair> pairs){
        if(pairs.size()<8)return null;
        Vec2 bestT=ZERO;double bestS=1,bestError=Double.POSITIVE_INFINITY;int bestCount=0;
        for(int i=0;i<pairs.size();i++)for(int j=i+1;j<pairs.size();j++){
            Pair a=pairs.get(i),b=pairs.get(j);
            Vec2 u=a.newPoint().minus(b.newPoint()),v=a.oldPoint().minus(b.oldPoint());
            double norm=dot(u,u);
            if(norm<.10)continue;
            double scale=dot(u,v)/norm;
            if(scale<.70||scale>1.30)continue;
            Vec2 t=a.oldPoint().minus(a.newPoint().times(scale));
            if(t.length()>.70)continue;
            int count=0;double error=0;
            for(Pair p:pairs){
                double e=p.oldPoint().distance(t.plus(p.newPoint().times(scale)));
                if(e<=.043){count++;error+=e*e;}
            }
            if(count>bestCount||(count==bestCount&&error<bestError)){
                bestCount=count;bestError=error;bestS=scale;bestT=t;
            }
        }
        if(bestCount<8||bestCount<pairs.size()*.68)return null;
        List<Pair> inliers=new ArrayList<>();
        Vec2 oldMean=ZERO,newMean=ZERO;
        for(Pair p:pairs)if(p.oldPoint().distance(bestT.plus(p.newPoint().times(bestS)))<=.043){
            inliers.add(p);oldMean=oldMean.plus(p.oldPoint());newMean=newMean.plus(p.newPoint());
        }
        int n=inliers.size();
        oldMean=oldMean.times(1.0/n);newMean=newMean.times(1.0/n);
        double numer=0,denom=0,xx=0,zz=0,xz=0;
        for(Pair p:inliers){
            Vec2 a=p.oldPoint().minus(oldMean),b=p.newPoint().minus(newMean);
            numer+=dot(a,b);denom+=dot(b,b);xx+=b.x()*b.x();zz+=b.z()*b.z();xz+=b.x()*b.z();
        }
        // Reject points clustered along one line or in one tiny patch.
        double smallEigen=(xx+zz-Math.sqrt((xx-zz)*(xx-zz)+4*xz*xz))/(2*n);
        if(smallEigen<.010||denom<.15)return null;
        double scale=numer/denom;
        if(scale<.70||scale>1.30)return null;
        Vec2 translation=oldMean.minus(newMean.times(scale));
        double err=0;
        for(Pair p:inliers)err+=p.oldPoint().distance(translation.plus(p.newPoint().times(scale)));
        err/=n;
        if(err>.027)return null;
        // Don't dead-zone real centimetre-scale translation; reject only the
        // small numerical residual in an essentially exact unchanged frame.
        if(translation.length()<.0015)translation=ZERO;
        if(Math.abs(scale-1)<.0015)scale=1;
        return new Fit(translation,scale,n,pairs.size(),err);
    }
    private static double dot(Vec2 a,Vec2 b){return a.x()*b.x()+a.z()*b.z();}
}
