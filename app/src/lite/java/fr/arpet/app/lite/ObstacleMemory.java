package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;

/** Short-lived local evidence, not a reconstruction of the room.
 * Requires repeated observations from separate camera pairs; unknown is not proven free.
 * All coordinates are relative to the current ephemeral AR Lite world.
 */
final class ObstacleMemory implements Ground {
    private static final long CANDIDATE_TTL=2_000_000_000L,CONFIRMED_TTL=9_000_000_000L;
    private static final double MERGE=.14;
    // 48 cm diameter + squash envelope, plus obstacle point uncertainty and clearance margin.
    private static final double CLEARANCE=PetTuning.DIAMETER*.65+.20+.06;
    private static final int CAPACITY=64;
    private static final class Track {
        Vec2 point;double height;long lastSeen,lastPair;int hits;
        Track(Vec2 p,double h,long time){point=p;height=h;lastSeen=lastPair=time;hits=1;}
        boolean confirmed(){return hits>=2;}
    }
    private final List<Track> tracks=new ArrayList<>();
    void clear(){tracks.clear();}
    void expire(long now){
        tracks.removeIf(t->now-t.lastSeen>(t.confirmed()?CONFIRMED_TTL:CANDIDATE_TTL));
    }
    void observe(Vec2 cameraPosition,List<ObstacleInference.Observation> evidence,long timestamp){
        expire(timestamp);
        for(ObstacleInference.Observation observation:evidence){
            Vec2 point=cameraPosition.plus(observation.relativeFootprint());
            Track best=null;double nearest=MERGE;
            for(Track t:tracks){
                double d=t.point.distance(point);
                if(d<nearest&&Math.abs(t.height-observation.heightMetres())<.12){nearest=d;best=t;}
            }
            if(best==null){
                if(tracks.size()>=CAPACITY){
                    Track oldest=tracks.get(0);
                    for(Track t:tracks)if(t.lastSeen<oldest.lastSeen)oldest=t;
                    tracks.remove(oldest);
                }
                tracks.add(new Track(point,observation.heightMetres(),timestamp));
            }else if(timestamp-best.lastPair>=40_000_000L){
                // One confirmation per independent pair, not per pixel.
                best.point=best.point.times(.70).plus(point.times(.30));
                best.height=.70*best.height+.30*observation.heightMetres();
                best.hits=Math.min(8,best.hits+1);best.lastSeen=best.lastPair=timestamp;
            }
        }
    }
    /** Snapshot of ephemeral local hypotheses, packed x, z, height, hits, age in seconds. */
    float[] measurements(long now){
        float[] data=new float[tracks.size()*5];int n=0;
        for(var t:tracks){
            data[n++]=(float)t.point.x();data[n++]=(float)t.point.z();data[n++]=(float)t.height;
            data[n++]=t.hits;data[n++]=(now-t.lastSeen)*1e-9f;
        }
        return data;
    }
    static double clearance(){return CLEARANCE;}
    /** Exact disk test for short map moves, including a grazing contact
     * between two ordinary floor samples. */
    static boolean crosses(Vec2 a,Vec2 b,Vec2 p,double radius){
        return squared(a,b,p)<radius*radius;
    }
    static double distance(Vec2 a,Vec2 b,Vec2 p){return Math.sqrt(squared(a,b,p));}
    private static double squared(Vec2 a,Vec2 b,Vec2 p){
        return squared(a,b,p.x(),p.z());
    }
    static double squared(Vec2 a,Vec2 b,double pointX,double pointZ){
        double x=b.x()-a.x(),z=b.z()-a.z(),px=pointX-a.x(),pz=pointZ-a.z();
        double squared=x*x+z*z;
        double t=squared==0?0:Math.min(1,Math.max(0,(px*x+pz*z)/squared));
        px-=x*t;pz-=z*t;
        return px*px+pz*pz;
    }
    double room(Vec2 from,Vec2 to){
        double gap=Double.POSITIVE_INFINITY;
        for(var t:tracks)if(t.confirmed())
            gap=Math.min(gap,distance(from,to,t.point)-CLEARANCE);
        return gap;
    }
    boolean clearSegment(Vec2 from,Vec2 to){
        for(var t:tracks)if(t.confirmed()&&crosses(from,to,t.point,CLEARANCE))return false;
        return true;
    }
    int confirmed(){int n=0;for(Track t:tracks)if(t.confirmed())n++;return n;}
    int pending(){return tracks.size()-confirmed();}
    @Override public boolean supports(Vec2 p){return true;} // assumed floor, no semantic detection
    @Override public boolean canOccupy(Vec2 p){
        for(Track t:tracks)if(t.confirmed()&&p.distance(t.point)<CLEARANCE)return false;
        return true;
    }
}
