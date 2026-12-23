package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Check an older protected view against the moving local camera. A local
 * success can occur between two weak return matches. Count only independent
 * observations of the same view that imply the same correction. */
final class ProtectedReturn {
    private static final long MS=1_000_000L;
    private long reference=-1,last=-1,first=-1;
    private Vec2 shift;
    private double rise;
    private int count,support;
    int count(){return count;}
    void clear(){count=support=0;last=first=reference=-1;shift=null;}
    boolean agrees(long key,long time,Vec2 delta,double height,LocalGroundAnchor.Fit fit){
        if(key<0||time-key<800*MS||fit==null||fit.inliers()<8||fit.inliers()<.72*fit.matches()
                ||!Double.isFinite(fit.residual())||fit.residual()>.019||Math.abs(height)>.30
                ||delta.length()<.09||delta.length()>.62){
            clear();return false;
        }
        if(key!=reference||time-last>430*MS||time-first>950*MS||
                shift.distance(delta)>.065||Math.abs(rise-height)>.055){
            clear();reference=key;first=time;shift=delta;rise=height;
        }else if(time-last<55*MS)return false;
        last=time;count++;support+=fit.inliers();
        return count>=3&&support>=28&&time-first>=180*MS;
    }
}
