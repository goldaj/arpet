package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Local metric registration against a camera keyframe of the assumed floor.
 * For each matched floor point: old ray intersection = translation + scale * new ray intersection.
 * Scale models camera height changes. Sensor orientation still supplies the rotation.
 * No global map, persistent images, or absolute position. */
final class LocalGroundAnchor {
    private static final Vec2 ZERO=new Vec2(0,0);
    private static final int GRID_X=5,GRID_Y=7,SEARCH=8;
    static final int GRID_SIZE=GRID_X*GRID_Y;
    record Feature(int x,int y,Vec2 ground){}
    record Reference(GroundFlow.Frame frame,List<Feature> features,boolean enhanced,boolean band){
        Reference(GroundFlow.Frame frame,List<Feature> features,boolean enhanced){
            this(frame,features,enhanced,false);
        }
    }
    record Pair(Vec2 oldPoint,Vec2 newPoint,double cost,int oldX,int oldY){
        Pair(Vec2 oldPoint,Vec2 newPoint){this(oldPoint,newPoint,0,-1,-1);}
    }
    record Fit(Vec2 translation,double heightRatio,int inliers,int matches,double residual,List<Pair> pairs){
        Fit(Vec2 translation,double heightRatio,int inliers,int matches,double residual){
            this(translation,heightRatio,inliers,matches,residual,java.util.Collections.emptyList());
        }
    }
    private LocalGroundAnchor(){}

    static Reference reference(GroundFlow.Frame frame){
        if(!GroundFlow.validCrop(frame.crop())||Thread.currentThread().isInterrupted())
            return new Reference(frame,java.util.Collections.emptyList(),false);
        MatchTrace.Recorder trace=MatchTrace.active();
        boolean periodic=FloorContrast.periodic(frame);
        if(periodic&&trace==null)return new Reference(frame,java.util.Collections.emptyList(),false);
        Reference raw=select(frame,false,trace);
        if(periodic)raw=new Reference(frame,java.util.Collections.emptyList(),false);
        if(trace!=null)trace.selection(raw);
        // A key needs eight surviving reciprocal matches, not just eight initial
        // corners. Only try to improve sparse, spatially coherent views.
        if(periodic||raw.features().size()>=20||Thread.currentThread().isInterrupted()||!FloorContrast.useful(frame))return raw;
        Reference filtered=select(FloorContrast.enhance(frame),true,trace);
        if(filtered.features().size()<=raw.features().size())return raw;
        if(trace!=null)trace.selection(filtered);
        return filtered;
    }

    private static Reference select(GroundFlow.Frame frame,boolean enhanced,MatchTrace.Recorder trace){
        if(trace!=null)trace.beginSelection();
        List<Feature> features=new ArrayList<>();
        for(int gy=0;gy<GRID_Y;gy++)for(int gx=0;gx<GRID_X;gx++){
            if(Thread.currentThread().isInterrupted())return new Reference(frame,java.util.Collections.emptyList(),false);
            int left=5+gx*(frame.width()-10)/GRID_X,right=5+(gx+1)*(frame.width()-10)/GRID_X;
            int bottom=5+gy*(frame.height()-10)/GRID_Y,top=5+(gy+1)*(frame.height()-10)/GRID_Y;
            double best=0;int px=0,py=0;Vec2 selected=null;
            for(int y=bottom;y<top;y+=3)for(int x=left;x<right;x+=3){
                Vec2 p=GroundFlow.ground(frame,x,y);
                if(p==null)continue;
                double score=GroundFlow.texture(frame,x,y);
                if(score>best){best=score;px=x;py=y;selected=p;}
            }
            if(trace!=null&&selected!=null)trace.candidate(px,py);
            // Low contrast is acceptable if the patch is unique and the full
            // correspondence test below still finds good, well-spread matches.
            if(best>=12&&selected!=null&&GroundFlow.distinct(frame,px,py))
                features.add(new Feature(px,py,selected));
        }
        return new Reference(frame,java.util.Collections.unmodifiableList(features),enhanced);
    }

    /** A direct solve only supplies a centre. Retain all the reverse checks. */
    static Fit near(Reference reference,GroundFlow.Frame frame,Vec2 prior,double scale){
        if(reference.band()&&(frame.blurred()||FloorContrast.periodic(frame)))return null;
        return search(reference,reference.enhanced()?FloorContrast.enhance(frame):frame,prior,scale,3);
    }
    static Fit bandPair(Reference reference,GroundFlow.Frame frame,Fit original,BooleanSupplier spareTime){
        if(!reference.band())throw new IllegalArgumentException("Expected a floor band");
        if(!FloorBand.permits(spareTime))return null;
        return search(reference,reference.enhanced()?FloorContrast.enhance(frame):frame,ZERO,1,3,original,spareTime);
    }
    static Fit estimate(Reference reference,GroundFlow.Frame frame,Vec2 prior,double scalePrior){
        if(reference==null||frame==null)return null;
        GroundFlow.Frame old=reference.frame();
        if(reference.features().size()<8||!GroundFlow.compatible(old,frame)){
            MatchTrace.Recorder trace=MatchTrace.active();
            if(trace!=null)trace.unavailable(reference,frame);
            return null;
        }
        if(reference.band())return near(reference,frame,prior,scalePrior);
        if(reference.enhanced())frame=FloorContrast.enhance(frame);
        // Aiming at the same floor point during an orbit is a useful proposal.
        // It cannot authorize a pose by itself. Independent textured patches must agree.
        Vec2 a=GroundFlow.ground(old,(old.width()-1)*.5,(old.height()-1)*.5);
        Vec2 b=GroundFlow.ground(frame,(frame.width()-1)*.5,(frame.height()-1)*.5);
        if(a!=null&&b!=null){
            Vec2 centre=a.minus(b.times(scalePrior));
            if(centre.length()<=.65&&centre.distance(prior)>.055&&GroundFlow.dotAxis(old.view(),frame.view(),0)<.999){
                Fit fit=search(reference,frame,centre,scalePrior,5);
                if(fit!=null)return fit;
            }
        }
        Fit small=search(reference,frame,prior,scalePrior,SEARCH);
        // Looking down, a zoom can push the outer features outside the first
        // window. A noisy fit of only the remaining centre underestimates the
        // height change. Recheck such a fit only if independent samples agree.
        if(small!=null&&(small.residual()<=.011||frame.view()[6]<.82))return small;
        // A sparse metric search is cheaper than enlarging every warped patch.
        // Use the peak only to centre a second, fine pass with reverse checks.
        var guess=ScaleSearch.propose(reference,frame,prior,scalePrior,a,b);
        if(guess==null||small!=null&&guess.support()<.22)return small;
        // A well supported, nearly vertical projection is already accurate
        // within a few pixels. A wider window can pick the wrong scale here.
        int radius=guess.support()>.40&&frame.view()[6]>.90?3:4;
        var refined=search(reference,frame,guess.translation(),guess.scale(),radius,small);
        return refined!=null?refined:small;
    }

    /** A revisit is deliberately narrower than normal tracking. Check one
     * small neighbourhood around the original camera, without a coarse sweep.
     * Additional samples away from the fitted corners must also agree. */
    static Fit revisit(Reference reference,GroundFlow.Frame frame){
        GroundFlow.Frame old=reference.frame();
        if(!GroundFlow.compatible(old,frame)||(reference.band()&&frame.blurred())||FloorContrast.periodic(frame))return null;
        if(reference.enhanced())frame=FloorContrast.enhance(frame);
        Fit fit=search(reference,frame,ZERO,1,5);
        if(fit==null||fit.inliers()<14||fit.inliers()<.84*fit.matches()||fit.residual()>.012
                ||fit.translation().length()>.16||Math.abs(1-fit.heightRatio())>.15)return null;
        // A change of viewing angle can put old features outside the current
        // crop. Require agreement over the reprojectable part, plus a minimum
        // absolute count and support across both image axes. A small repeated
        // patch must not validate the rest of the room.
        int visible=0;
        for(var f:reference.features()){
            var p=reproject(fit,frame,f.ground());
            if(p!=null)visible++;
        }
        if(fit.inliers()<.58*visible)return null;
        int x0=old.width(),x1=0,y0=old.height(),y1=0;
        for(var pair:fit.pairs()){
            if(pair.oldPoint().distance(fit.translation().plus(pair.newPoint().times(fit.heightRatio())))>.043)continue;
            x0=Math.min(x0,pair.oldX());x1=Math.max(x1,pair.oldX());
            y0=Math.min(y0,pair.oldY());y1=Math.max(y1,pair.oldY());
        }
        boolean narrow=reference.band()&&y1-y0<.24*old.height();
        if(narrow){
            if(!FloorBand.wideReturn(old,fit,x1-x0,y1-y0))return null;
        }else if(x1-x0<.45*old.width()||y1-y0<.24*old.height())return null;
        int checked=0,consistent=0,left=0,right=0,first=-1,rows=0;
        int strideX=narrow?10:21,strideY=narrow?9:24;
        for(int y=narrow?7:12;y<old.height()-5;y+=strideY)for(int x=narrow?7:11;x<old.width()-5;x+=strideX){
            if(Thread.currentThread().isInterrupted())return null;
            if(narrow&&FloorBand.sampled(reference,x,y))continue;
            Vec2 point=GroundFlow.ground(old,x,y);
            if(point==null||GroundFlow.texture(old,x,y)<12||GroundFlow.cost(old,x,y,old,x,y)>.01)continue;
            GroundFlow.Pixel p=reproject(fit,frame,point);
            if(p==null)continue;
            checked++;
            double best=2;
            int cx=(int)Math.round(p.x()),cy=(int)Math.round(p.y());
            for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++)
                best=Math.min(best,GroundFlow.cost(old,x,y,frame,cx+i,cy+j));
            if(best<.27){
                consistent++;
                if(x<old.width()/2)left++;else right++;
                if(first!=y){rows++;first=y;}
            }
        }
        if(narrow)return consistent>=14&&consistent>=checked*.68&&left>=4&&right>=4&&rows>=3?fit:null;
        return consistent>=8&&consistent>=checked*.60?fit:null;
    }

    private static GroundFlow.Pixel reproject(Fit fit,GroundFlow.Frame frame,Vec2 point){
        GroundFlow.Pixel p=GroundFlow.project(frame,point.minus(fit.translation()).times(1/fit.heightRatio()));
        return p==null||p.x()<3||p.x()>=frame.width()-4||p.y()<3||p.y()>=frame.height()-4
            ||GroundFlow.ground(frame,p.x(),p.y())==null?null:p;
    }

    private static Fit search(Reference reference,GroundFlow.Frame frame,Vec2 prior,double scalePrior,int radius){
        return search(reference,frame,prior,scalePrior,radius,null);
    }

    private static Fit search(Reference reference,GroundFlow.Frame frame,Vec2 prior,double scalePrior,int radius,
                              Fit previous){
        return search(reference,frame,prior,scalePrior,radius,previous,null);
    }

    private static Fit search(Reference reference,GroundFlow.Frame frame,Vec2 prior,double scalePrior,int radius,
                              Fit previous,BooleanSupplier spareTime){
        GroundFlow.Frame old=reference.frame();
        List<Pair> pairs=new ArrayList<>();
        MatchTrace.Recorder trace=MatchTrace.active();
        if(trace!=null)trace.beginSearch();
        int examined=0;
        for(Feature f:reference.features()){
            if(Thread.currentThread().isInterrupted())return null;
            if(spareTime!=null&&(examined++&3)==0&&!FloorBand.permits(spareTime))return null;
            PlanarPatchMatcher.Hit warped=PlanarPatchMatcher.match(old,f,frame,prior,scalePrior,radius);
            double x,y,cost;
            if(warped!=null){x=warped.x();y=warped.y();cost=warped.cost();}
            else{
                if(radius<SEARCH)continue;
                // Keep a second window around the rotation-only prediction to
                // recognize an exact return even after a larger translation.
                GroundFlow.Pixel predicted=GroundFlow.project(frame,f.ground().minus(prior).times(1/scalePrior));
                GroundFlow.Pixel stationary=GroundFlow.project(frame,f.ground());
                GroundFlow.Match m=GroundFlow.search(old,f.x(),f.y(),frame,predicted,stationary,radius);
                if(m==null)continue;
                GroundFlow.Match reverse=GroundFlow.search(frame,m.x(),m.y(),old,new GroundFlow.Pixel(f.x(),f.y()),null,5);
                if(reverse==null||Math.hypot(reverse.x()-f.x(),reverse.y()-f.y())>2.25){
                    if(trace!=null)trace.hit(f,m.x(),m.y(),-1);
                    continue;
                }
                GroundFlow.Pixel precise=GroundFlow.subpixel(old,f.x(),f.y(),frame,m);
                x=precise.x();y=precise.y();cost=m.cost();
            }
            Vec2 next=GroundFlow.ground(frame,x,y);
            if(trace!=null)trace.hit(f,x,y,next==null?-1:pairs.size());
            if(next!=null)pairs.add(new Pair(f.ground(),next,cost,f.x(),f.y()));
        }
        if(spareTime!=null&&!FloorBand.permits(spareTime))return null;
        Fit fit=fit(pairs,trace);
        if(fit!=null&&fit.translation().length()>.65)fit=null;
        if(reference.band()){
            if(!FloorBand.consistent(fit,previous,old.heightMetres())||
                (radius==3&&!FloorBand.bounded(fit,prior,scalePrior,old.heightMetres())))fit=null;
        }else if(fit!=null&&previous!=null&&(fit.residual()>.72*previous.residual()
                ||fit.inliers()<.75*previous.inliers()))fit=null;
        if(trace!=null)trace.endSearch(reference,frame,prior,scalePrior,pairs.size(),fit);
        return fit;
    }

    /** Robust scale + translation fit. Deterministic two-point proposals, followed
     * by least squares over the winning inliers. Requires spatial spread. */
    static Fit fit(List<Pair> pairs){
        return fit(pairs,null);
    }

    private static Fit fit(List<Pair> pairs,MatchTrace.Recorder trace){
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
                double dx=p.oldPoint().x()-t.x()-p.newPoint().x()*scale;
                double dz=p.oldPoint().z()-t.z()-p.newPoint().z()*scale;
                double e=dx*dx+dz*dz;
                if(e<=.043*.043){count++;error+=e;}
            }
            if(count>bestCount||(count==bestCount&&error<bestError)){
                bestCount=count;bestError=error;bestS=scale;bestT=t;
            }
        }
        if(bestCount<8||bestCount<pairs.size()*.68)return null;
        List<Pair> inliers=new ArrayList<>();
        Vec2 oldMean=ZERO,newMean=ZERO;
        for(int i=0;i<pairs.size();i++){
            Pair p=pairs.get(i);
            if(p.oldPoint().distance(bestT.plus(p.newPoint().times(bestS)))<=.043){
                if(trace!=null)trace.inlier(i);
                inliers.add(p);oldMean=oldMean.plus(p.oldPoint());newMean=newMean.plus(p.newPoint());
            }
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
        return new Fit(translation,scale,n,pairs.size(),err,java.util.Collections.unmodifiableList(pairs));
    }
    private static double dot(Vec2 a,Vec2 b){return a.x()*b.x()+a.z()*b.z();}
}
