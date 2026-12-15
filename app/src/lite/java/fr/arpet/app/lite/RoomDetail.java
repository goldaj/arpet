package fr.arpet.app.lite;

import fr.arpet.app.lite.RoomMemory.Dot;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;

/** Fine, read-only points inside the coarser navigation map. A real sample
 * has to win in its own bin. No interpolation, time renewal or new vote. */
final class RoomDetail {
    private static final double STEP=.060;
    private static long key(int x,int y,int z){
        return ((long)x&0xffffff)<<40|((long)z&0xffffff)<<16|(y&0xffffL);
    }
    private static int bin(double d){return (int)Math.round(d/STEP);}
    private static long key(V p){return key(bin(p.x()),bin(p.y()),bin(p.z()));}

    static final class Fine {
        private final LinkedHashMap<Long,Dot> dots=new LinkedHashMap<>();
        void add(V p,int label,double score,int views,long origin){
            long k=key(p);var old=dots.get(k);
            if(old!=null&&(old.detail()&&origin!=-2||old.later()&&origin==-3||
                old.seen()==origin&&old.probability()>=score))return;
            dots.put(k,new Dot(p,label,RoomMemory.Kind.SURFACE,score,0,views,0,origin,false,0));
        }
        // Keep every original consolidated point, including disagreements.
        // Screen out fine points on the same spot after each change of axes.
        void appendTo(ArrayList<Dot> base){
            if(dots.isEmpty())return;
            var real=new HashSet<Long>();var hidden=new HashSet<Long>();
            for(var p:base){
                real.add(key(p.point()));
                if(p.disputed())hidden.add(RoomMemory.key(p.point()));
            }
            for(var e:dots.entrySet()){
                var d=e.getValue();
                if(!real.contains(e.getKey())&&!hidden.contains(RoomMemory.key(d.point())))base.add(d);
            }
        }
    }

    private final Fine fine=new Fine();
    void samples(MetricView frame,Rigid t,Set<Long> present,Set<Long> excluded){
        for(var sample:frame.samples()){
            if(sample.quality()<.89||SceneObjects.moving(sample.label())||sample.label()==SceneObjects.SCREEN)continue;
            var p=t.apply(sample.p());long k=RoomMemory.key(p);
            if(p.y()<-.075||p.y()>3.3||!present.contains(k)||excluded.contains(k))continue;
            fine.add(p,sample.label(),sample.quality(),1,-2);
        }
    }
    void later(V point,int label,double score){fine.add(point,label,score,3,-4);}
    void track(V point){fine.add(point,0,.5,3,-3);}
    boolean empty(){return fine.dots.isEmpty();}
    void appendTo(ArrayList<Dot> base){fine.appendTo(base);}
}
