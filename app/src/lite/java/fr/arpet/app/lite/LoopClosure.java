package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** A previously aligned submap may veto slow local drift. It cannot provide
 * a pose, a height, a stride, or a new anchor. Spend each return at most once
 * on a recent, independent local measurement. */
final class LoopClosure {
    record Return(long stamp,Vec2 offset,double angle,int inliers,int measured,double rms){}
    private long consumed;
    private Return pending;
    Vec2 applied;
    void clear(){pending=null;applied=null;consumed=0;}
    void offer(Return result){
        if(result==null){pending=null;return;}
        if(result.stamp()<=consumed)return;
        if(result.offset()==null||result.inliers()<8||result.measured()<4||
            !(result.rms()<.049&&result.angle()<.037&&result.offset().length()>.012&&result.offset().length()<.225))return;
        if(pending==null||result.stamp()>pending.stamp())pending=result;
    }
    AnchoredPose.Pose correct(AnchoredPose.Pose pose,long time,boolean eligible){
        applied=null;
        if(pending==null||time<=pending.stamp())return pose;
        var q=pending;consumed=q.stamp();pending=null;
        if(!eligible||time-q.stamp()>720_000_000L)return pose;
        var shift=q.offset();
        applied=shift.times(Math.min(.27,.018/shift.length()));
        return new AnchoredPose.Pose(pose.horizontal().plus(applied),pose.height());
    }
}
