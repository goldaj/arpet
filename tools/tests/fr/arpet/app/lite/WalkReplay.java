package fr.arpet.app.lite;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import fr.arpet.core.PetController;
import fr.arpet.core.Vec2;

/** The camera and walker from a recording are held fixed across trials.
 * A new path cannot tell us whether the owner would still have looked at it. */
public final class WalkReplay {
    private static Vec2 point(double[] r,int n){return new Vec2(r[n],r[n+1]);}
    static boolean facing(Vec2 from,double yaw,Vec2 camera){
        Vec2 f=Vec2.polar(yaw,1),v=camera.minus(from);
        return f.x()*v.x()+f.z()*v.z()>=.8660254037844386*v.length();
    }
    public static void main(String[] args) throws Exception {
        if(args.length==1&&"--segments".equals(args[0])){
            TrailReplay.run((map,view,crop,time)->map.seenFloor.observe(view,crop,time,true));
            return;
        }
        List<double[]> track=new ArrayList<>();
        int original=0,idle=0,wander=0;
        var in=new BufferedReader(new InputStreamReader(System.in));
        for(String line;(line=in.readLine())!=null;){
            String[] fields=line.trim().split(" +");
            if(fields.length!=31)throw new IllegalArgumentException("Expected 31 fields");
            double[] data=new double[31];
            for(int i=0;i<31;i++)data[i]=Double.parseDouble(fields[i]);
            if(data[30]==0){idle++;if(facing(point(data,26),data[28],point(data,4)))original++;}
            if(data[29]!=0)wander++;
            track.add(data);
        }
        if(track.isEmpty())throw new IllegalArgumentException("No free walk");
        System.out.printf(Locale.ROOT,"Recorded %d frames, %d wandering, facing while still %d/%d (%.1f%%)%n",
            track.size(),wander,original,idle,100.*original/Math.max(1,idle));
        int runs=32,looks=0,stops=0,roams=0,min=Integer.MAX_VALUE,actions=0;
        double total=0,maxSpeed=0;
        for(int i=0;i<runs;i++){
            var world=new LiteWorld(new Random(301+i));
            var map=new RoomMap(new ObstacleMemory());
            world.setMovementEnabled(false);
            world.placeFixed(point(track.get(0),26),point(track.get(0),2),map);
            world.setMovementEnabled(true);
            float[] view=new float[16];
            int walks=0;
            boolean wandering=false;
            for(var row:track){
                Vec2 feet=point(row,2),camera=point(row,4);
                Vec2 before=world.snapshot().position();
                for(int k=0;k<16;k++)view[k]=(float)row[10+k];
                var crop=new LiteGeometry.Crop(1,1,row[8],row[9],90);
                map.seenFloor.observe(view,crop,(long)row[1],true);
                world.encounter.update(before,feet,camera,row[6],row[7],view,crop,(long)row[1]);
                var frame=world.step(row[0],feet,null,true,map);
                double step=before.distance(frame.position());
                if(row[0]>0)maxSpeed=Math.max(maxSpeed,step/row[0]);
                total+=step;
                if(!frame.moving()){
                    stops++;
                    if(facing(frame.position(),frame.heading(),camera))looks++;
                }
                boolean roaming=frame.state()==PetController.State.WANDER;
                if(roaming){roams++;if(!wandering)walks++;}
                wandering=roaming;
            }
            actions+=walks;min=Math.min(min,walks);
        }
        System.out.printf(Locale.ROOT,
            "%d clear-ground replays, %.1f wandering frames, %.2f walks (min %d), facing while still %.1f%%, mean path %.2f m, peak %.3f m/s%n",
            runs,roams/(double)runs,actions/(double)runs,min,100.*looks/Math.max(1,stops),total/runs,maxSpeed);
    }
}
