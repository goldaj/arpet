package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.app.lite.RoomRegistration.Rigid;
import fr.arpet.core.Vec2;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/** Sparse per-room evidence in a verified coordinate system. Never written
 * back into stereo, the tracker, collision geometry or the depth texture. */
final class RoomMemory {
    enum Kind { STRUCTURE, FURNITURE, MOVABLE, SURFACE }
    record Dot(V point,int label,Kind kind,double probability,double weight,int directions,
               int revision,long seen,boolean disputed,long entity){
        // Negative dates only exist on a detached drawing. They carry
        // neither a camera timestamp nor a confidence vote.
        boolean reconstructed(){return seen==-1;}
        boolean detail(){return seen==-2;}
        boolean replayed(){return seen==-3;}
        boolean later(){return seen==-4;}
    }
    record Summary(int cells,int stable,int angles,int disputed,int revised,int sectors){}
    record Preview(long time,List<Dot> dots,Summary stats,int thisVisit){
        Preview(long time,List<Dot> dots,Summary stats){this(time,dots,stats,0);}
    }
    static final class Cell {
        V p;
        int label,positiveSectors,negativeSectors,directions,revision,changes,positiveStreak,misses;
        long visit,seen,firstVisit,entity;
        int alternative,alternativeCount;
        double yes,no;
        Cell(V p){this.p=p;}
        Kind kind(){
            if(Math.abs(p.y())<.074||p.y()>2.12&&label==0)return Kind.STRUCTURE;
            if(label==SceneObjects.CHAIR||label==SceneObjects.PLANT||label==5)return Kind.MOVABLE;
            if(SceneObjects.fixed(label))return Kind.FURNITURE;
            // Anonymous geometry becomes structural only after diverse
            // observations. It can still be disputed, retired and replaced.
            return yes>=6&&Integer.bitCount(directions)>=3&&changes==0?Kind.STRUCTURE:Kind.SURFACE;
        }
        boolean unstable(){
            return misses!=0||alternativeCount>0||kind()==Kind.MOVABLE||changes>0&&positiveStreak<4;
        }
        double probability(){return (1+yes)/(2+yes+no);}
        double strength(){
            if(misses>0||positiveStreak<2||yes<1.38)return 0;
            double prior=switch(kind()){case STRUCTURE->1;case FURNITURE->.88;case MOVABLE->.58;case SURFACE->.68;};
            return prior*probability()*Math.min(1,yes/3)/(1+.32*changes);
        }
        boolean vote(long id,int dir,boolean occupied){
            if(visit!=id){visit=id;positiveSectors=negativeSectors=0;}
            int mask=occupied?positiveSectors:negativeSectors;
            if((mask&dir)!=0)return false;
            if(occupied)positiveSectors|=dir;else negativeSectors|=dir;
            return true;
        }
        boolean confirm(MetricView.Sample s,long id,int dir,long wallTime){
            if(!vote(id,dir,true))return false;
            if(firstVisit==0)firstVisit=id;
            double q=s.quality();
            if(misses>0){
                if(misses>=2){changes++;revision++;yes*=.36;no*=.36;}
                misses=0;positiveStreak=0;negativeSectors=0;
            }
            if(s.label()>0){
                if(label==0||label==s.label()){label=s.label();alternative=alternativeCount=0;}
                else{
                    // A single changed label may be an accessory or an
                    // uncertain boundary. Revise this cell only, not its neighbours.
                    if(alternative!=s.label()){alternative=s.label();alternativeCount=0;}
                    if(++alternativeCount>=3){
                        label=alternative;alternative=alternativeCount=0;
                        entity=0;changes++;revision++;yes*=.5;
                    }
                }
            }
            double a=1/Math.min(8,1+yes);
            p=p.times(1-a).plus(s.p().times(a));
            yes=Math.min(12,yes+q);no*=.93;
            directions|=dir;positiveStreak++;seen=wallTime;
            return true;
        }
        boolean refute(long id,int dir){
            if(!vote(id,dir,false))return false;
            int votes=kind()==Kind.STRUCTURE?4:kind()==Kind.MOVABLE?2:3;
            no=Math.min(12,no+1);misses++;
            if(misses==votes){revision++;changes++;yes*=.38;positiveStreak=0;positiveSectors=0;}
            return true;
        }
        byte[] encode(){
            var b=ByteBuffer.allocate(100);
            b.putFloat((float)p.x()).putFloat((float)p.y()).putFloat((float)p.z());
            b.putInt(label).putInt(positiveSectors).putInt(negativeSectors).putInt(directions);
            b.putInt(revision).putInt(changes).putInt(positiveStreak).putInt(misses);
            b.putLong(firstVisit).putLong(visit).putLong(seen).putDouble(yes).putDouble(no);
            b.putLong(entity).putInt(alternative).putInt(alternativeCount);
            return b.array();
        }
        static Cell read(byte[] bytes){
            if(bytes.length!=84&&bytes.length!=100)throw new IllegalArgumentException("surface");
            var b=ByteBuffer.wrap(bytes);
            var cell=new Cell(new V(b.getFloat(),b.getFloat(),b.getFloat()));
            cell.label=b.getInt();cell.positiveSectors=b.getInt();cell.negativeSectors=b.getInt();cell.directions=b.getInt();
            cell.revision=b.getInt();cell.changes=b.getInt();cell.positiveStreak=b.getInt();cell.misses=b.getInt();
            cell.firstVisit=b.getLong();cell.visit=b.getLong();cell.seen=b.getLong();cell.yes=b.getDouble();cell.no=b.getDouble();
            if(b.hasRemaining()){cell.entity=b.getLong();cell.alternative=b.getInt();cell.alternativeCount=b.getInt();}
            if(!Double.isFinite(cell.p.x()+cell.p.y()+cell.p.z())||cell.label<0||cell.label>=SceneObjects.CLASSES||
                !(cell.yes>=0&&cell.yes<=12&&cell.no>=0&&cell.no<=12))throw new IllegalArgumentException("evidence");
            return cell;
        }
    }
    final HashMap<Long,Cell> cells=new HashMap<>();
    final HashSet<Long> changed=new HashSet<>();
    private static long key(double x,double y,double z){
        return (Math.round(x/.14)&0xffffffL)<<40|(Math.round(z/.14)&0xffffffL)<<16|(Math.round(y/.105)&65535);
    }
    static long key(V p){return key(p.x(),p.y(),p.z());}
    private static int direction(V eye,V p){
        double dx=eye.x()-p.x(),dz=eye.z()-p.z();
        int sector=(int)Math.floor(8*(Math.atan2(dx,dz)/Math.PI+1))&15;
        if(Math.abs(eye.y()-p.y())>Math.hypot(dx,dz))sector+=16;
        return 1<<sector;
    }
    /** A burst from one angle counts once per visit. A nearer occluder stops
     * the ray. Do not iterate over old surfaces outside the camera frustum. */
    boolean add(MetricView frame,Rigid toRoom,long visit,long wallTime){
        changed.clear();
        if(!frame.reliable())return false;
        V eye=toRoom.apply(frame.camera().centre());
        HashMap<Long,MetricView.Sample> hits=new HashMap<>();
        HashSet<Long> through=new HashSet<>();
        int confirmed=0;
        for(var sample:frame.samples()){
            if(SceneObjects.moving(sample.label())||sample.label()==SceneObjects.SCREEN||sample.quality()<.84)continue;
            V p=toRoom.apply(sample.p());long k=key(p);
            var hit=hits.get(k);
            if(hit==null&&cells.containsKey(k))confirmed++;
            if(hit==null||sample.quality()>hit.quality()&&sample.label()==hit.label()||hit.label()==0&&sample.label()!=0)
                hits.put(k,new MetricView.Sample(p,sample.label(),sample.quality(),sample.instance()));
            double dx=p.x()-eye.x(),dy=p.y()-eye.y(),dz=p.z()-eye.z(),d2=dx*dx+dy*dy+dz*dz;
            double distance=Math.sqrt(d2);
            if(distance<.5||distance>6||cells.isEmpty()||sample.quality()<.89)continue;
            for(double u=.18;u<distance-.27;u+=.085){
                double t=u/distance;
                long block=key(eye.x()+dx*t,eye.y()+dy*t,eye.z()+dz*t);
                Cell old=cells.get(block);if(old==null||through.contains(block))continue;
                double x=old.p.x()-eye.x(),y=old.p.y()-eye.y(),z=old.p.z()-eye.z();
                double v=x*dx+y*dy+z*dz;
                if(x*x+y*y+z*z-v*v/d2<.0036)through.add(block);
            }
        }
        through.removeAll(hits.keySet());
        // Many simultaneous disagreements are more likely a tracking break
        // than many pieces of furniture moving together. Keep the raw view.
        if(through.size()>=8&&through.size()>2*confirmed)return false;
        for(var e:hits.entrySet()){
            var p=e.getValue();var c=cells.computeIfAbsent(e.getKey(),j->new Cell(p.p()));
            if(c.confirm(p,visit,direction(eye,c.p),wallTime))changed.add(e.getKey());
        }
        RoomParts.assign(this,hits);
        for(long k:through){
            var c=cells.get(k);
            if(c.refute(visit,direction(eye,c.p)))changed.add(k);
        }
        return true;
    }
    Preview preview(long t,Rigid toLive,V eye,double radius,long wallTime){
        return preview(t,toLive,eye,radius,wallTime,0);
    }
    Preview preview(long t,Rigid toLive,V eye,double radius,long wallTime,long currentVisit){
        return preview(t,toLive,eye,radius,wallTime,currentVisit,Collections.emptySet());
    }
    // A verified return can use already mature cells from an earlier
    // part of this visit. Keep those distinct from older visits. A stale
    // coordinate, a new observation or an unstable object cannot seed it.
    java.util.Set<Long> beforeReturn(long visit,long wallTime){
        var prior=new HashSet<Long>();
        for(var e:cells.entrySet()){
            var c=e.getValue();
            if(c.firstVisit==visit&&c.seen>0&&wallTime-c.seen>=8_000L&&!c.unstable()&&
                c.strength()>=.2&&Integer.bitCount(c.directions)>=2)prior.add(e.getKey());
        }
        return prior;
    }
    Preview preview(long t,Rigid toLive,V eye,double radius,long wallTime,long currentVisit,java.util.Set<Long> before){
        var result=new ArrayList<Dot>();
        int same=0;
        int stable=0,angles=0,disputed=0,revised=0,sectors=0;
        for(var e:cells.entrySet()){
            var c=e.getValue();
            double weight=c.strength();
            int views=Integer.bitCount(c.directions);
            angles+=views;sectors|=c.directions;
            if(c.misses>0)disputed++;
            if(c.revision>0)revised++;
            if(weight>0)stable++;
            boolean returning=currentVisit!=0&&c.firstVisit==currentVisit;
            if(returning&&(!before.contains(e.getKey())||c.unstable()))continue;
            V p=toLive.apply(c.p);
            if(eye!=null&&(weight==0||p.minus(eye).norm()>radius))continue;
            double days=Math.max(0,wallTime-c.seen)/86400000.;
            double decay=switch(c.kind()){case STRUCTURE->120;case FURNITURE->25;case MOVABLE->2;case SURFACE->6;};
            weight/=1+days/decay;
            if(eye!=null&&weight<.2)continue;
            if(returning)same++;
            result.add(new Dot(p,c.label,c.kind(),c.probability(),weight,views,c.revision,c.seen,c.misses>0,c.entity));
        }
        int sectors2D=Integer.bitCount((sectors&65535)|(sectors>>>16));
        return new Preview(t,Collections.unmodifiableList(result),new Summary(cells.size(),stable,angles,disputed,revised,sectors2D),same);
    }
    /** Only the planner may use these hints. Keep the effect bounded and
     * give currently measured ground and obstacles precedence. */
    static double preference(Preview preview,Vec2 from,Vec2 to){
        if(preview==null)return 0;
        double floor=0,body=0;
        double left=Math.min(from.x(),to.x())-.35,right=Math.max(from.x(),to.x())+.35;
        double back=Math.min(from.z(),to.z())-.35,front=Math.max(from.z(),to.z())+.35;
        for(var s:preview.dots()){
            V p=s.point();
            if(s.disputed()||s.weight()<.2||p.y()>.55||p.x()<left||p.x()>right||p.z()<back||p.z()>front)continue;
            if(Math.abs(p.y())<.074){
                double x=to.x()-p.x(),z=to.z()-p.z();
                floor=Math.max(floor,s.weight()*Math.max(0,1-(x*x+z*z)/.1225));
            }else if(p.y()>.10&&ObstacleMemory.squared(from,to,p.x(),p.z())<.31*.31){
                body=Math.max(body,s.weight());
            }
        }
        return .21*floor-.43*body;
    }
}
