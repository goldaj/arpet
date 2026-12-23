package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** A stationary tabletop has the same projective motion as a floor
 * nearer to the lens. Only geometry acquired BEFORE the reference may
 * qualify. Measured distances apply to this reference's rays alone. */
final class SupportPlane {
    private static final long MS=1_000_000L;
    private static final int PATCH_LIMIT=6,POINT_LIMIT=64;
    private SupportPlane(){}

    private record Patch(SurfaceAtlas.Patch area,double[] points){
        boolean near(double x,double z){
            for(int i=0;i<points.length;i+=2){
                double a=x-points[i],b=z-points[i+1];
                if(a*a+b*b<=.15*.15)return true;
            }
            return false;
        }
    }
    record Snapshot(long stamp,int epoch,List<Patch> patches){}
    record Evidence(double height,int inside,int verified,int count,int points,long age){
        double ratio(double lensHeight){return 1-height/lensHeight;}
    }

    /** Keep a bounded, sparse description of actual neighbouring samples.
     * A semantic label or a bounding rectangle cannot qualify a plane. */
    static Snapshot snapshot(SurfaceAtlas.Model model,long time,int epoch){
        if(model==null||model.shelves().isEmpty()||time<=model.time()||time-model.time()>1500*MS)return null;
        var list=new ArrayList<Patch>();
        for(var area:model.shelves()){
            if(SceneObjects.moving(area.label())||area.points()<9||area.span()<.32||area.depth()<.21||area.height()<.26||
                    area.height()>1.4||area.seen()>model.time()||time-area.seen()>1500*MS)continue;
            double[] points=new double[2*POINT_LIMIT];
            int n=0;
            for(var cell:model.cloud()){
                var p=cell.point();
                if(cell.floor()||cell.hits()<2||cell.seen()>model.time()||time-cell.seen()>3500*MS||
                        Math.abs(p.y()-area.height())>.075||SceneObjects.moving(cell.label()))continue;
                double x=p.x()-area.centre().x(),z=p.z()-area.centre().z();
                if(Math.abs(x*area.axis().x()+z*area.axis().z())>area.span()*.5||
                        Math.abs(z*area.axis().x()-x*area.axis().z())>area.depth()*.5)continue;
                points[n++]=p.x();points[n++]=p.z();
                if(n==points.length)break;
            }
            if(n>=12)list.add(new Patch(area,Arrays.copyOf(points,n)));
            if(list.size()==PATCH_LIMIT)break;
        }
        return list.isEmpty()?null:new Snapshot(model.time(),epoch,Collections.unmodifiableList(list));
    }

    static Evidence select(LocalWindow.Key key,LocalGroundAnchor.Fit fit,int epoch){
        if(key==null)return null;
        var source=key.reference().frame();
        if(source.blurred())return null;
        return select(source.surfaces(),epoch,source.time(),key.pose(),source.heightMetres(),fit);
    }

    static Evidence select(Snapshot prior,int epoch,long reference,AnchoredPose.Pose pose,
                           double nominal,LocalGroundAnchor.Fit fit){
        if(prior==null||epoch!=prior.epoch()||reference<=prior.stamp()||reference-prior.stamp()>1500*MS||
                pose==null||!Double.isFinite(pose.height()+nominal)||nominal<=0||fit==null||fit.inliers()<9||
                fit.inliers()<.70*fit.matches()||fit.residual()>.016)return null;
        Evidence best=null;
        for(var patch:prior.patches()){
            var area=patch.area();
            double clearance=pose.height()-area.height();
            if(clearance<.30||clearance<pose.height()*.24||reference-area.seen()>1500*MS)continue;
            double factor=clearance/nominal;
            int n=0,supported=0,verified=0;
            double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
            double bottom=lo,top=hi;
            for(var pair:fit.pairs()){
                Vec2 a=pair.oldPoint(),b=pair.newPoint();
                double dx=a.x()-fit.translation().x()-b.x()*fit.heightRatio();
                double dz=a.z()-fit.translation().z()-b.z()*fit.heightRatio();
                if(dx*dx+dz*dz>.043*.043)continue;
                n++;
                double x=pose.horizontal().x()+a.x()*factor,z=pose.horizontal().z()+a.z()*factor;
                double u=x-area.centre().x(),v=z-area.centre().z();
                double along=u*area.axis().x()+v*area.axis().z();
                double across=v*area.axis().x()-u*area.axis().z();
                if(Math.abs(along)>area.span()*.5+.04||Math.abs(across)>area.depth()*.5+.04)continue;
                supported++;
                if(!patch.near(x,z))continue;
                verified++;
                lo=Math.min(lo,along);hi=Math.max(hi,along);
                bottom=Math.min(bottom,across);top=Math.max(top,across);
            }
            if(n<9||supported<7||supported<.55*n||verified<4||verified<.32*n||Math.max(hi-lo,top-bottom)<.18)continue;
            if(best!=null&&Math.abs(best.height()-area.height())>.10)return null;
            if(best==null||verified>best.verified())
                best=new Evidence(area.height(),supported,verified,n,patch.points().length/2,reference-area.seen());
        }
        return best;
    }
}
