package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/** Session-scoped floor references. The original image is
 * retained; other references may only be added from successfully registered poses.
 * Loss never automatically establishes a new world. */
final class AnchorTrack {
    record Observation(long referenceId,boolean seed,LocalGroundAnchor.Fit fit,boolean renew){}
    private static final int MAX_REFERENCES=4;
    private static final long EXTRA_BUDGET_NS=60_000_000L;
    private static final class Key {
        final long id;final LocalGroundAnchor.Reference reference;
        LocalWindow.Key placed;
        Vec2 translation=new Vec2(0,0);double scale=1;
        Key(long id,LocalGroundAnchor.Reference reference){this.id=id;this.reference=reference;}
    }
    private final List<Key> keys=new ArrayList<>();
    private Key active,root;
    private long nextId,lastRootAttempt=-1,firstSmear=-1;
    private int cursor;
    private boolean retryAlternative,deferred;

    boolean deferred(){return deferred;}

    /** A task owns all mutable matching state. The retained images are read-only. */
    AnchorTrack copy(){
        AnchorTrack result=new AnchorTrack();
        result.nextId=nextId;
        result.adoptSearchProgress(this);
        for(Key k:keys){
            Key other=new Key(k.id,k.reference);
            other.placed=k.placed;
            other.translation=k.translation;
            other.scale=k.scale;
            result.keys.add(other);
            if(k==active)result.active=other;
            if(k==root)result.root=other;
        }
        return result;
    }
    /** An unsuccessful search can advance the retry order but never replace a reference. */
    void adoptSearchProgress(AnchorTrack attempt){
        firstSmear=attempt.firstSmear;
        cursor=attempt.cursor;
        retryAlternative=attempt.retryAlternative;
        lastRootAttempt=attempt.lastRootAttempt;
    }
    Observation observe(GroundFlow.Frame frame){
        return observe(frame,null,()->0);
    }
    Observation observe(GroundFlow.Frame frame,LocalWindow nearby,LongSupplier elapsedNs){
        return observe(frame,nearby,elapsedNs,null);
    }
    void place(long id,AnchoredPose.Pose pose){
        // Only an accepted seed or renewal receives its original pose.
        // Never move it when the search prior changes on later frames.
        for(Key key:keys)if(key.id==id&&key.placed==null)key.placed=new LocalWindow.Key(key.reference,pose);
    }
    LocalWindow.Key placed(long id){
        for(Key key:keys)if(key.id==id)return key.placed;
        return null;
    }
    Observation observe(GroundFlow.Frame frame,LocalWindow nearby,LongSupplier elapsedNs,LivePoseFusion.Pose guide){
        deferred=false;
        if(active==null){
            // Prefer a clearer first view, without blocking acquisition
            // during a continuous pan. The rapid tracker still sees every Y.
            if(frame.blurred()){
                if(firstSmear<0)firstSmear=frame.time();
                if(frame.time()-firstSmear<300_000_000L)return null;
            }
            Key key=make(frame);if(key==null)return null;
            keys.add(key);active=root=key;
            return new Observation(key.id,true,null,false);
        }
        // Try the protected reference periodically to reduce drift on a return.
        boolean triedRoot=root!=active&&(lastRootAttempt<0||frame.time()-lastRootAttempt>700_000_000L);
        if(triedRoot){
            lastRootAttempt=frame.time();
            Observation rootFit=tryFit(root,frame,guide);
            if(rootFit!=null)return rootFit;
        }
        Key first=active;
        Observation match=tryFit(first,frame,guide);
        if(match!=null)return match;
        // One alternative per frame, cycling through all compatible retained views.
        // The root can also be found between periodic attempts after an active miss.
        for(int i=0;i<keys.size();i++){
            int index=cursor%keys.size();
            Key other=keys.get(index);
            cursor=(index+1)%keys.size();
            if(other==first||other==root&&triedRoot)continue;
            if(!GroundFlow.compatible(other.reference.frame(),frame))continue;
            // Only defer a non-root alternative. Keep its turn and force the
            // next compatible alternative even if every image runs over budget.
            if(other!=root){
                if(!retryAlternative&&nearby!=null&&nearby.canUseImage(frame)&&elapsedNs.getAsLong()>=EXTRA_BUDGET_NS){
                    cursor=index;
                    deferred=retryAlternative=true;
                    break;
                }
                retryAlternative=false;
            }
            match=tryFit(other,frame,guide);if(match!=null)return match;
            break; // bounded fallback work per image
        }
        return new Observation(first.id,false,null,false);
    }
    private Observation tryFit(Key k,GroundFlow.Frame frame,LivePoseFusion.Pose guide){
        // Short-baseline tracking supplies a starting point only. The
        // narrow search still requires strong reciprocal patch matches.
        var fit=k.placed==null?null:LocalWindow.guided(k.placed,frame,guide);
        if(fit==null)fit=LocalGroundAnchor.estimate(k.reference,frame,k.translation,k.scale);
        if(fit==null)return null;
        k.translation=fit.translation();k.scale=fit.heightRatio();active=k;
        boolean renew=fit.translation().length()>.23||Math.abs(fit.heightRatio()-1)>.11
            ||GroundFlow.dotAxis(k.reference.frame().view(),frame.view(),0)<.97
            ||GroundFlow.dotAxis(k.reference.frame().view(),frame.view(),2)<.97;
        boolean clearer=k.reference.frame().blurred()&&frame.smear()<15&&LocalWindow.strong(fit);
        return new Observation(k.id,false,fit,clearer||renew&&!frame.blurred());
    }
    private Key make(GroundFlow.Frame frame){
        var candidate=LocalGroundAnchor.reference(frame);
        List<LocalGroundAnchor.Pair> geometry=new ArrayList<>();
        for(var feature:candidate.features())geometry.add(new LocalGroundAnchor.Pair(feature.ground(),feature.ground()));
        return LocalGroundAnchor.fit(geometry)==null?null:new Key(++nextId,candidate);
    }
    int features(){return active==null?0:active.reference.features().size();}
    boolean enhanced(){return active!=null&&active.reference.enhanced();}
    long activeTime(){return active==null?-1:active.reference.frame().time();}
    float[] activeView(){return active==null?null:active.reference.frame().view();}
    List<Long> ids(){List<Long> ids=new ArrayList<>();for(Key key:keys)ids.add(key.id);return ids;}
    long renew(GroundFlow.Frame frame){
        Key candidate=make(frame);if(candidate==null)return -1;
        keys.add(candidate);active=candidate;
        if(root==null)root=candidate;
        if(keys.size()>MAX_REFERENCES)removeRedundantView();
        return candidate.id;
    }

    private void removeRedundantView(){
        // Drop the oldest of nearly duplicate orientations first. During a pure
        // translation all views have equal orientation, so the oldest still goes.
        Key discard=null;
        double closest=-Double.MAX_VALUE;
        for(Key k:keys){
            if(k==active||k==root)continue;
            float[] a=k.reference.frame().view();
            for(Key other:keys){
                if(k==other)continue;
                float[] b=other.reference.frame().view();
                double similarity=GroundFlow.dotAxis(a,b,0)+GroundFlow.dotAxis(a,b,2);
                if(similarity>closest+1e-5){closest=similarity;discard=k;}
            }
        }
        if(discard!=null)keys.remove(discard);
    }
}
