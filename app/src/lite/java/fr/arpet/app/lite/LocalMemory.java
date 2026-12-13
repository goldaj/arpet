package fr.arpet.app.lite;

import java.util.ArrayList;

/** Volatile session memory of measured local views. Not part of the world
 * origin table. No image is learned from a failed fit or a predicted pose. */
final class LocalMemory {
    private static final int CAPACITY=10;
    private static final long RETRY=500_000_000L;
    private final ArrayList<LocalWindow.Key> keys=new ArrayList<>(CAPACITY);
    private int cursor;
    private long lastTry=-1;
    private Probe pending;
    private AnchoredPose.Pose pendingPose;
    private long pendingAt;

    record Probe(LocalWindow.Key key,LocalGroundAnchor.Fit fit,MatchTrace trace){}

    int size(){return keys.size();}
    void clear(){interrupt();keys.clear();cursor=0;}
    void interrupt(){pending=null;pendingPose=null;lastTry=-1;}

    /** Save only after the two accepted endpoints that established this key
     * and a further strong registration against it. Preserve the first view. */
    void remember(LocalWindow.Match match){
        if(!match.fromSaved()||!LocalWindow.strong(match.fit()))return;
        var key=match.key();
        if(key.reference().frame().blurred()||key.reference().features().size()<14)return;
        for(var prior:keys){
            if(prior==key)return;
            if(prior.pose().horizontal().distance(key.pose().horizontal())<.24
                    &&similar(prior,key.reference().frame(),.975))return;
        }
        if(keys.size()>=CAPACITY){
            // Protect the origin. Retire a redundant view in a dense
            // cluster before the only view from the far side of the room.
            int remove=1;
            double best=Double.POSITIVE_INFINITY;
            for(int i=1;i<keys.size();i++){
                var p=keys.get(i);
                for(int j=0;j<keys.size();j++)if(i!=j){
                    var q=keys.get(j);
                    double gap=p.pose().horizontal().distance(q.pose().horizontal())
                        +.6*Math.abs(p.pose().height()-q.pose().height())
                        +1-GroundFlow.dotAxis(p.reference().frame().view(),q.reference().frame().view(),2);
                    if(gap<best){best=gap;remove=i;}
                }
            }
            keys.remove(remove);
        }
        keys.add(key);
    }

    private static boolean similar(LocalWindow.Key key,GroundFlow.Frame frame,double minDot){
        float[] old=key.reference().frame().view();
        return GroundFlow.dotAxis(old,frame.view(),0)>=minDot&&GroundFlow.dotAxis(old,frame.view(),2)>=minDot;
    }

    /** One candidate at most. A second observation must immediately follow
     * the first, with no pause, rejected solution or intervening loss. */
    LocalWindow.Key suggest(GroundFlow.Frame next,LocalWindow before){
        if(before==null||!before.trusted()||keys.isEmpty())return null;
        if(pending!=null&&before.image().time()==pendingAt&&next.time()-pendingAt<=350_000_000L
                &&similar(pending.key(),next,.96))return pending.key();
        if(lastTry>=0&&next.time()-lastTry<RETRY)return null;
        double best=Double.POSITIVE_INFINITY;
        LocalWindow.Key picked=null;
        for(int i=0;i<keys.size();i++){
            var key=keys.get(cursor%keys.size());
            cursor=(cursor+1)%keys.size();
            if(key==before.saved()||next.time()-key.reference().frame().time()<800_000_000L
                    ||key.pose().horizontal().distance(before.pose().horizontal())>.95||!similar(key,next,.96))continue;
            var old=key.reference().frame();
            if(old.width()!=next.width()||old.height()!=next.height())continue;
            double score=.36*key.pose().horizontal().distance(before.pose().horizontal())+
                .46*Math.abs(key.pose().height()-before.pose().height())+
                2.4*(1-GroundFlow.dotAxis(old.view(),next.view(),2))+appearance(old,next);
            if(score<best){best=score;picked=key;}
        }
        if(picked!=null){lastTry=next.time();cursor=(cursor+1)%keys.size();}
        return picked;
    }

    // This cheap census ranks searches only. Acceptance still requires
    // two independent fits and the same measured camera displacement.
    private static double appearance(GroundFlow.Frame a,GroundFlow.Frame b){
        int cost=0,n=0;
        for(int y=8;y<a.height()-8;y+=15)for(int x=8;x<a.width()-8;x+=14){
            int left=a.at(x-5,y)-a.at(x+5,y),right=b.at(x-5,y)-b.at(x+5,y);
            int low=a.at(x,y-5)-a.at(x,y+5),high=b.at(x,y-5)-b.at(x,y+5);
            if(Math.abs(left)>8&&Math.abs(right)>8){if(left*right<0)cost++;n++;}
            if(Math.abs(low)>8&&Math.abs(high)>8){if(low*high<0)cost++;n++;}
        }
        return (cost+5.)/(n+10);
    }

    /** Require the same displacement on the returning camera trajectory and
     * the normal local trajectory, not merely two similar images. */
    boolean confirms(Probe probe,AnchoredPose.Pose target,AnchoredPose.Pose local,LocalWindow before,long time){
        if(pending==null||pending.key()!=probe.key()||before.image().time()!=pendingAt)return false;
        long dt=time-pendingAt;
        if(dt<40_000_000L||dt>350_000_000L)return false;
        var measured=target.horizontal().minus(pendingPose.horizontal());
        var observed=local.horizontal().minus(before.pose().horizontal());
        double heightDelta=target.height()-pendingPose.height()-local.height()+before.pose().height();
        return measured.distance(observed)<.055&&Math.abs(heightDelta)<.04;
    }

    void update(Probe probe,AnchoredPose.Pose target,long time){
        pending=probe;pendingPose=target;pendingAt=time;
    }
}
