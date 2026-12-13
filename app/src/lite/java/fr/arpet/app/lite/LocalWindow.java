package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;

/** A short-lived relative reference in the current camera coordinate system.
 * The protected world and its references are never modified by this fallback.
 * All records are snapshots passed from the GL thread to the visual worker. */
record LocalWindow(GroundFlow.Frame image,AnchoredPose.Pose pose,Key saved,long lastSeen,
                   Match previous,boolean trusted,long continuousSince,GroundFlow.Frame backup,AnchoredPose.Pose backupPose) {
    private static final long MAX_GAP=500_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    record Key(LocalGroundAnchor.Reference reference,AnchoredPose.Pose pose){}
    record Match(Key key,LocalGroundAnchor.Fit fit,boolean fromSaved){}

    static boolean strong(LocalGroundAnchor.Fit fit){
        return fit!=null&&fit.inliers()>=12&&fit.inliers()>=.78*fit.matches()&&fit.residual()<=.015;
    }

    private boolean fresh(GroundFlow.Frame next){
        long gap=next.time()-image.time();
        return gap>=40_000_000L&&gap<=MAX_GAP;
    }
    boolean canUseImage(GroundFlow.Frame next){
        return fresh(next)&&GroundFlow.compatible(image,next);
    }

    /** A run of direct local displacements compounds height and translation
     * errors. Prefer measuring against one fixed, already solved pose. Use
     * the previous solution only to narrow the patch search around it. */
    Match search(GroundFlow.Frame next){return search(next,null);}
    Match search(GroundFlow.Frame next,LivePoseFusion.Pose guide){
        return search(next,guide,true,()->true);
    }
    Match search(GroundFlow.Frame next,LivePoseFusion.Pose guide,boolean hasOrigin,
                 java.util.function.BooleanSupplier spareTime){
        if(!fresh(next)||Thread.currentThread().isInterrupted())return null;
        if(saved!=null&&(hasOrigin||saved.reference().band())&&next.time()-lastSeen<=MAX_GAP){
            var origin=saved.pose();
            Vec2 prior=pose.horizontal().minus(origin.horizontal()).times(next.heightMetres()/origin.height());
            var fit=guided(saved,next,guide);
            if(fit==null)fit=LocalGroundAnchor.estimate(saved.reference(),next,prior,pose.height()/origin.height());
            if(fit!=null)return new Match(saved,fit,true);
        }
        if(hasOrigin&&backup!=null&&next.time()-backup.time()<=370_000_000L
                &&(saved==null||backup.time()!=saved.reference().frame().time())
                &&GroundFlow.compatible(backup,next)){
            var ref=LocalGroundAnchor.reference(backup);
            var fit=LocalGroundAnchor.estimate(ref,next,ZERO,1);
            if(strong(fit))return new Match(new Key(ref,backupPose),fit,true);
        }
        if(!GroundFlow.compatible(image,next)||Thread.currentThread().isInterrupted())return null;
        if(!hasOrigin&&(!FloorBand.possible(image)||next.blurred()||!spareTime.getAsBoolean()))return null;
        var ref=LocalGroundAnchor.reference(image);
        var key=new Key(ref,pose);
        var fit=hasOrigin?guided(key,next,guide):null;
        if(hasOrigin&&fit==null)fit=LocalGroundAnchor.estimate(ref,next,ZERO,1);
        if(!strong(fit)&&ref.features().size()<14&&spareTime.getAsBoolean()){
            var band=FloorBand.select(ref,next);
            if(band!=null){
                var checked=LocalGroundAnchor.bandPair(band,next,fit);
                if(checked!=null)return new Match(new Key(band,pose),checked,false);
            }
        }
        return fit==null?null:new Match(key,fit,false);
    }

    static LocalGroundAnchor.Fit guided(Key key,GroundFlow.Frame frame,LivePoseFusion.Pose guide){
        if(guide==null)return null;
        var origin=key.pose();
        Vec2 guess=guide.horizontal().minus(origin.horizontal()).times(frame.heightMetres()/origin.height());
        double ratio=guide.height()/origin.height();
        if(guess.length()>.98||ratio<.58||ratio>1.65)return null;
        var ref=key.reference();
        if(!GroundFlow.compatible(ref.frame(),frame)||ref.features().size()<8)return null;
        var candidate=LocalGroundAnchor.near(ref,frame,guess,ratio);
        return strong(candidate)?candidate:null;
    }

    /** Called only after fusion. A failed view may be used for a subsequent
     * two-image displacement but can never be promoted to a local key. Both
     * endpoints of the promoting pair must have independently accepted fits. */
    static LocalWindow advance(GroundFlow.Frame image,AnchoredPose.Pose pose,LocalWindow before,
                               Match accepted){
        boolean trusted=accepted!=null&&strong(accepted.fit());
        Key key=null;
        long lastSeen=-1;
        if(before!=null){
            if(trusted&&(accepted.fromSaved()||before.trusted())){
                key=accepted.key();
                lastSeen=image.time();
            }else if(image.time()-before.lastSeen()<=MAX_GAP){
                key=before.saved();
                lastSeen=before.lastSeen();
            }
        }
        long start=trusted&&before!=null&&before.trusted()?before.continuousSince():image.time();
        return new LocalWindow(image,pose,key,lastSeen,trusted?accepted:null,trusted,start,null,null);
    }

    LocalWindow withBackup(LocalWindow last){
        return new LocalWindow(image,pose,saved,lastSeen,previous,trusted,continuousSince,last.image(),last.pose());
    }

    /** A slow hand rarely covers 7.5 cm in one exposure interval. An older
     * endpoint is usable only inside a continuously strong, short sequence.
     * Metric baseline and height are checked again after fusion. */
    boolean useKeyRays(Match current,long nextTime){
        if(!trusted||!current.fromSaved()||previous==null||previous.key()!=current.key())return false;
        var old=current.key().reference().frame();
        if(old.time()<continuousSince||nextTime-old.time()>550_000_000L)return false;
        var origin=current.key().pose();
        Vec2 baseline=current.fit().translation().times(origin.height()/old.heightMetres());
        return baseline.length()>=.075&&origin.horizontal().plus(baseline).distance(pose.horizontal())<.075;
    }

    /** Reuse reciprocal patches, including outliers. When two poses used the
     * same local reference, join them by feature identity to obtain rays from
     * consecutive acquisitions. No additional optical search or stale ray. */
    GroundFlow.Result flow(Match current,boolean fromKey){
        if(!trusted||current==null||!strong(current.fit()))return GroundFlow.Result.none(0);
        var fit=current.fit();
        Vec2 delta=fit.translation();
        double scale=fit.heightRatio();
        if(current.fromSaved()&&!fromKey){
            if(previous==null||previous.key()!=current.key())return GroundFlow.Result.none(0);
            delta=delta.minus(previous.fit().translation()).times(1/previous.fit().heightRatio());
            scale/=previous.fit().heightRatio();
        }
        var rays=new ArrayList<GroundFlow.Candidate>(fit.matches());
        int floor=0;
        double error=0;
        for(var pair:fit.pairs()){
            Vec2 a=pair.oldPoint(),b=pair.newPoint();
            double cost=pair.cost();
            int x=pair.oldX(),y=pair.oldY();
            if(current.fromSaved()&&!fromKey){
                LocalGroundAnchor.Pair last=null;
                for(var p:previous.fit().pairs())if(p.oldPoint()==pair.oldPoint()){last=p;break;}
                if(last==null)continue;
                a=last.newPoint();
                cost=Math.max(cost,last.cost());
                var pixel=GroundFlow.project(image,a);
                if(pixel==null)continue;
                x=(int)Math.round(pixel.x());y=(int)Math.round(pixel.y());
            }
            double e=a.distance(delta.plus(b.times(scale)));
            if(e<=.043){floor++;error+=e;}
            rays.add(new GroundFlow.Candidate(a.minus(b),x,y,b,cost));
        }
        if(floor<8||floor<rays.size()*.68)return GroundFlow.Result.none(rays.size());
        return new GroundFlow.Result(delta,rays.size(),floor,error/floor,Collections.emptyList(),
            Collections.unmodifiableList(rays));
    }
}
