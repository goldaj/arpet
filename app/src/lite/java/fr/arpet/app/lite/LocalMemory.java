package fr.arpet.app.lite;

import java.util.ArrayList;

/** Volatile session memory of measured local views. Not part of the world
 * origin table. No image is learned from a failed fit or a predicted pose. */
final class LocalMemory {
    private static final int CAPACITY=4;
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
        if(keys.size()>=CAPACITY)keys.remove(1);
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
        for(int i=0;i<keys.size();i++){
            var key=keys.get(cursor%keys.size());
            cursor=(cursor+1)%keys.size();
            if(key==before.saved()||next.time()-key.reference().frame().time()<800_000_000L
                    ||key.pose().horizontal().distance(before.pose().horizontal())>.95||!similar(key,next,.96))continue;
            lastTry=next.time();
            return key;
        }
        return null;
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
