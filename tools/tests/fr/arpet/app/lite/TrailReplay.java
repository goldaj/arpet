package fr.arpet.app.lite;

import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Fixed camera, recorded footfalls and walking centre, clear ground. Every
 * contiguous segment starts from its own original position. Visibility is
 * scored with the same projection on both the recorded and replayed poses. */
public final class TrailReplay {
    // Keep this harness compilable against the exact RC6 sources. The
    // current entry point in WalkReplay also feeds the recent view history.
    @FunctionalInterface interface Observe {
        void frame(RoomMap room,float[] view,LiteGeometry.Crop crop,long stamp);
    }
    private static Vec2 point(double[] r,int n){return new Vec2(r[n],r[n+1]);}
    private static final double R=PetTuning.DIAMETER*.5;
    private static boolean inside(float[] view,double tx,double ty,Vec2 point,double margin){
        double x=point.x(),z=point.z();
        double depth=-(x*view[2]+R*view[6]+z*view[10]+view[14]);
        double u=x*view[0]+R*view[4]+z*view[8]+view[12];
        double v=x*view[1]+R*view[5]+z*view[9]+view[13];
        return depth>.04+margin&&Math.abs(u)+margin*Math.hypot(tx,1)<=depth*tx
            &&Math.abs(v)+margin*Math.hypot(ty,1)<=depth*ty;
    }
    private static final class Score {
        int proposals,starts;
        double time,centre,full,observed,recorded,far,close,paused,overlap,newOverlap,travel,longest,maxSpeed;
        void add(Score v){
            time+=v.time;centre+=v.centre;full+=v.full;observed+=v.observed;recorded+=v.recorded;
            far+=v.far;close+=v.close;travel+=v.travel;starts+=v.starts;proposals+=v.proposals;
            paused+=v.paused;overlap+=v.overlap;newOverlap+=v.newOverlap;
            maxSpeed=Math.max(maxSpeed,v.maxSpeed);
        }
        void show(String name,int runs){
            System.out.printf(Locale.ROOT,
                "%s time=%.3fs recordedCentre=%.2f%% recordedFull=%.2f%% replayCentre=%.2f%% replayFull=%.2f%% absentLongest=%.3fs far=%.3fs near=%.3fs pausedNear=%.3fs overlap=%.3fs newOverlap=%.3fs distance=%.2fm speed=%.3f starts=%.2f guided=%.2f%n",
                name,time/runs,100*observed/time,100*recorded/time,100*centre/time,100*full/time,
                longest/runs,far/runs,close/runs,paused/runs,overlap/runs,newOverlap/runs,travel/runs,maxSpeed,
                starts/(double)runs,proposals/(double)runs);
        }
    }

    private static Score replay(List<double[]> rows,int seed,Observe observer){
        var world=new LiteWorld(new Random(seed));
        var map=new RoomMap(new ObstacleMemory());
        world.setMovementEnabled(false);
        double[] first=rows.get(0);
        if(!world.placeFixed(point(first,29),point(first,5),map))throw new AssertionError("initial");
        world.setMovementEnabled(true);
        var score=new Score();
        float[] view=new float[16];
        double away=0;
        boolean atEntry=point(first,29).distance(point(first,5))<PetTuning.OVERLAP_RADIUS;
        for(var r:rows){
            for(int j=0;j<view.length;j++)view[j]=(float)r[13+j];
            Vec2 owner=point(r,5),camera=point(r,7),from=world.snapshot().position();
            if(r[31]!=world.radius())world.radius(r[31]);
            var crop=new LiteGeometry.Crop(1,1,r[11],r[12],90);
            map.flank.observe(owner,(int)r[4],(long)r[1],true,view);
            observer.frame(map,view,crop,(long)r[3]);
            world.encounter.update(from,owner,camera,r[9],r[10],view,crop,(long)r[3]);
            double dt=r[2];
            var s=world.step(dt,owner,null,true,map);
            Vec2 to=s.position();
            double step=from.distance(to);
            if(step>dt*PetTuning.FAST_SPEED+1e-7||
                    ObstacleMemory.crosses(from,to,owner,Math.min(PetTuning.PERSONAL_SPACE,owner.distance(from))-1e-7))
                throw new AssertionError("segment crossed personal space or exceeded speed limit");
            score.time+=dt;
            score.travel+=step;
            if(dt>0)score.maxSpeed=Math.max(score.maxSpeed,step/dt);
            if(inside(view,r[11],r[12],point(r,29),0))score.observed+=dt;
            if(inside(view,r[11],r[12],point(r,29),R))score.recorded+=dt;
            if(s.visible()&&inside(view,r[11],r[12],to,0)){score.centre+=dt;away=0;}
            else{away+=dt;score.longest=Math.max(score.longest,away);}
            if(s.visible()&&inside(view,r[11],r[12],to,R))score.full+=dt;
            if(to.distance(owner)>world.radius()+1e-8)score.far+=dt;
            if(to.distance(owner)<PetTuning.PERSONAL_SPACE-1e-8){
                score.close+=dt;
                if(world.encounter.pausing()&&!s.moving())score.paused+=dt;
            }
            if(s.proximityHidden()){
                score.overlap+=dt;
                if(!atEntry)score.newOverlap+=dt;
            }else atEntry=false;
        }
        score.starts=map.flank.starts();score.proposals=map.flank.proposals();
        return score;
    }
    public static void main(String[] args) throws Exception {
        if(args.length!=1||!"--rc6".equals(args[0]))throw new IllegalArgumentException("Expected --rc6");
        run((room,view,crop,stamp)->{});
    }
    static void run(Observe observer) throws Exception {
        var in=new BufferedReader(new InputStreamReader(System.in));
        List<List<double[]>> groups=new ArrayList<>();
        long group=-1;
        for(String line;(line=in.readLine())!=null;){
            String[] fields=line.trim().split(" +");
            if(fields.length!=32)throw new IllegalArgumentException("Expected 32 fields");
            double[] data=new double[fields.length];
            for(int i=0;i<fields.length;i++)data[i]=Double.parseDouble(fields[i]);
            if(group!=(long)data[0]){groups.add(new ArrayList<>());group=(long)data[0];}
            groups.get(groups.size()-1).add(data);
        }
        var total=new Score();
        final int count=32;
        var worst=new double[count];
        for(var rows:groups){
            if(rows.stream().mapToDouble(r->r[2]).sum()<2)continue;
            var score=new Score();
            for(int i=0;i<count;i++){
                var run=replay(rows,301+i,observer);
                worst[i]=Math.max(worst[i],run.longest);
                score.add(run);
                score.longest+=run.longest;
            }
            score.show("Segment "+(int)rows.get(0)[0],count);
            total.add(score);
        }
        if(total.time==0)throw new IllegalArgumentException("No continuous free walk");
        for(double v:worst)total.longest+=v;
        total.show("Total",count);
    }
}
