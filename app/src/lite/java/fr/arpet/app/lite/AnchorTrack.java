package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;

/** Session-scoped floor references. The initial or explicitly pinned image is
 * retained; other references may only be added from successfully registered poses.
 * Loss never automatically establishes a new world. */
final class AnchorTrack {
    record Observation(long referenceId,boolean seed,LocalGroundAnchor.Fit fit,boolean renew){}
    private static final int MAX_REFERENCES=4;
    private static final class Key {
        final long id;final LocalGroundAnchor.Reference reference;
        Vec2 translation=new Vec2(0,0);double scale=1;
        Key(long id,LocalGroundAnchor.Reference reference){this.id=id;this.reference=reference;}
    }
    private final List<Key> keys=new ArrayList<>();
    private Key active,root;
    private long nextId,lastRootAttempt=-1;
    Observation observe(GroundFlow.Frame frame){
        if(active==null){
            Key key=make(frame);if(key==null)return null;
            keys.add(key);active=root=key;
            return new Observation(key.id,true,null,false);
        }
        // Try the protected reference periodically to reduce drift on a return.
        if(root!=active&&(lastRootAttempt<0||frame.time()-lastRootAttempt>700_000_000L)){
            lastRootAttempt=frame.time();
            Observation rootFit=tryFit(root,frame);
            if(rootFit!=null)return rootFit;
        }
        Key first=active;
        Observation match=tryFit(first,frame);
        if(match!=null)return match;
        for(int i=keys.size()-1;i>=0;i--){
            Key other=keys.get(i);if(other==first||other==root)continue;
            match=tryFit(other,frame);if(match!=null)return match;
            break; // bounded fallback work per image
        }
        return new Observation(first.id,false,null,false);
    }
    private Observation tryFit(Key k,GroundFlow.Frame frame){
        LocalGroundAnchor.Fit fit=LocalGroundAnchor.estimate(k.reference,frame,k.translation,k.scale);
        if(fit==null)return null;
        k.translation=fit.translation();k.scale=fit.heightRatio();active=k;
        boolean renew=fit.translation().length()>.23||Math.abs(fit.heightRatio()-1)>.11
            ||GroundFlow.dotAxis(k.reference.frame().view(),frame.view(),0)<.97
            ||GroundFlow.dotAxis(k.reference.frame().view(),frame.view(),2)<.97;
        return new Observation(k.id,false,fit,renew);
    }
    private Key make(GroundFlow.Frame frame){
        var candidate=LocalGroundAnchor.reference(frame);
        List<LocalGroundAnchor.Pair> geometry=new ArrayList<>();
        for(var feature:candidate.features())geometry.add(new LocalGroundAnchor.Pair(feature.ground(),feature.ground()));
        return LocalGroundAnchor.fit(geometry)==null?null:new Key(++nextId,candidate);
    }
    List<Long> ids(){List<Long> ids=new ArrayList<>();for(Key key:keys)ids.add(key.id);return ids;}
    long renew(GroundFlow.Frame frame){return add(frame,false);}
    long pin(GroundFlow.Frame frame){return add(frame,true);}
    private long add(GroundFlow.Frame frame,boolean protect){
        Key candidate=make(frame);if(candidate==null)return -1;
        keys.add(candidate);active=candidate;
        if(protect||root==null)root=candidate;
        while(keys.size()>MAX_REFERENCES){
            for(int i=0;i<keys.size();i++)if(keys.get(i)!=root&&keys.get(i)!=active){keys.remove(i);break;}
        }
        return candidate.id;
    }
}
