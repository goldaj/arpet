package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;

/** Session-local floor footprints of repeatedly triangulated upright edges.
 * The short-lived point detector remains independent. Only walking consults
 * this map. A stale footprint must never relocate an anchored companion. */
final class RoomMap implements Ground {
    private static final long MS=1_000_000L;
    private static final int CAPACITY=32;
    static final double RADIUS=PetTuning.DIAMETER*.65+.12;
    private final ObstacleMemory points;
    private final ArrayList<Post> posts=new ArrayList<>(CAPACITY);
    private long last=-1,seen=-1;
    private int added,contradicted,expired,checks;
    private static final class Post {
        Vec2 at,view,clearView;
        long last,clearAt;
        double height;
        int hits=1;
        Post(Vec2 p,Vec2 v,double h,long t){at=p;view=v;height=h;last=t;}
        boolean active(){return hits>=2;}
        long lifetime(){return (hits<2?1600:hits==2?14000:30000)*MS;}
    }

    RoomMap(ObstacleMemory points){this.points=points;}
    int confirmed(){int n=0;for(var p:posts)if(p.active())n++;return n;}
    int pending(){return posts.size()-confirmed();}
    int added(){return added;}
    int contradicted(){return contradicted;}
    int expired(){return expired;}
    int checks(){return checks;}
    void clear(){
        posts.clear();last=seen=-1;
        added=contradicted=expired=checks=0;
    }
    void expire(long time){
        // A long gap leaves old and new world positions incomparable.
        boolean lost=seen>0&&time-seen>2_000*MS;
        for(int i=posts.size()-1;i>=0;i--){
            Post p=posts.get(i);
            if(lost||time-p.last>p.lifetime()){
                if(p.active())expired++;
                posts.remove(i);
            }
        }
    }
    void observe(long time,AnchoredPose.Pose pose,List<SceneTracks.Line> lines){
        if(time<=last||pose==null)return;
        expire(time);last=seen=time;
        for(var l:lines){
            var v=l.xyz();
            if(v==null||v.length!=6||l.views()<4||!(l.parallaxDeg()>=4.5&&l.residualPx()<=.95))continue;
            double lo=Math.min(v[1],v[4]),hi=Math.max(v[1],v[4]);
            // Require a visible upright span overlapping the body. A floating
            // shelf, a horizontal seam or a single pixel cannot imply a wall.
            if(!(lo>=-.12&&lo<=.32&&hi>=.27&&hi-lo>=.18&&hi<=2.6))continue;
            if(!(Math.hypot(v[0]-v[3],v[2]-v[5])<=.25*(hi-lo)))continue;
            double f=(.20-v[1])/(v[4]-v[1]);
            Vec2 point=new Vec2(v[0]+f*(v[3]-v[0]),v[2]+f*(v[5]-v[2]));
            double range=point.distance(pose.horizontal());
            if(range>=.20&&range<=3)remember(point,pose.horizontal(),hi,time);
        }
        // Positive contradictory evidence only. A floor seam passing through
        // the footprint must be seen from two new viewpoints. Absence of
        // detections or an off-screen post tells us nothing about clearance.
        for(int i=posts.size()-1;i>=0;i--){
            var p=posts.get(i);
            if(!p.active()||time-p.last<700*MS)continue;
            for(var l:lines){
                if(!crossesFloor(l,p.at))continue;
                if(p.clearView==null||time-p.clearAt>1200*MS){
                    p.clearView=pose.horizontal();p.clearAt=time;
                }else if(time-p.clearAt>=120*MS&&p.clearView.distance(pose.horizontal())>=.12){
                    posts.remove(i);contradicted++;
                }
                break;
            }
        }
    }
    private static boolean crossesFloor(SceneTracks.Line line,Vec2 p){
        double[] a=line.xyz();
        if(a==null||a.length!=6||line.views()<4||!(line.parallaxDeg()>=5&&line.residualPx()<=.8)
                ||Math.abs(a[1])>.045||Math.abs(a[4])>.045)return false;
        double dx=a[3]-a[0],dz=a[5]-a[2],len=Math.hypot(dx,dz);
        if(len<.32)return false;
        double x=p.x()-a[0],z=p.z()-a[2],along=(x*dx+z*dz)/len;
        return along>.12&&along<len-.12&&Math.abs(x*dz-z*dx)<.055*len;
    }
    private void remember(Vec2 point,Vec2 view,double height,long time){
        Post match=null;
        double min=.135;
        for(var p:posts){
            double d=point.distance(p.at);
            if(d<min){match=p;min=d;}
        }
        if(match==null){
            if(posts.size()>=CAPACITY){
                Post evict=null;
                for(var p:posts)if(!p.active()&&(evict==null||p.last<evict.last))evict=p;
                if(evict==null)return;
                posts.remove(evict);
            }
            posts.add(new Post(point,view,height,time));return;
        }
        match.clearView=null;
        if(time-match.last<90*MS||view.distance(match.view)<.065)return;
        match.at=match.at.times(.75).plus(point.times(.25));
        match.height=.75*match.height+.25*height;
        if(!match.active())added++;
        match.hits=Math.min(8,match.hits+1);match.last=time;match.view=view;
    }
    /** Packed x, z, observed top, independent sightings, age in seconds. */
    float[] measurements(long now){
        float[] data=new float[posts.size()*5];int n=0;
        for(var p:posts){
            data[n++]=(float)p.at.x();data[n++]=(float)p.at.z();data[n++]=(float)p.height;
            data[n++]=p.hits;data[n++]=(now-p.last)*1e-9f;
        }
        return data;
    }
    @Override public boolean supports(Vec2 p){return points.supports(p);}
    @Override public boolean canOccupy(Vec2 p){
        if(!points.canOccupy(p))return false;
        for(var post:posts)if(post.active()&&post.at.distance(p)<RADIUS){
            checks++;return false;
        }
        return true;
    }
}
